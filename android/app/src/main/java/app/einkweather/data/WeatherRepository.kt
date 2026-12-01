package app.einkweather.data

import android.content.Context
import app.einkweather.model.AreaDays
import app.einkweather.model.DayForecast
import app.einkweather.model.Loc
import app.einkweather.model.LocalWeather
import app.einkweather.model.NationalWeather
import app.einkweather.model.Slot
import app.einkweather.model.WeekDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.floor

val JST: ZoneId = ZoneId.of("Asia/Tokyo")

fun nowJst(): LocalDateTime = LocalDateTime.now(JST)

/** 四捨五入（負の数は絶対値で四捨五入する。-2.5 → -3） */
fun roundHalfUp(x: Double): Int = (if (x < 0) -1 else 1) * floor(abs(x) + 0.5).toInt()

/**
 * 気象庁ホームページ（https://www.jma.go.jp/bosai/）のJSONから天気を組み立てる。
 * 使うのは府県予報・週間予報（forecast）、地域時系列予報（VPFD）、アメダス（amedas）
 */
class WeatherRepository(context: Context, private val catalog: AreaCatalog) {
    private val cache = SlotCache(context)
    private val base = "https://www.jma.go.jp/bosai/"

    private fun get(path: String): String {
        val con = URL(base + path).openConnection() as HttpURLConnection
        con.connectTimeout = 15_000
        con.readTimeout = 20_000
        con.setRequestProperty("User-Agent", "EinkWeather/0.1 (Android)")
        try {
            if (con.responseCode != 200) throw IllegalStateException("HTTP ${con.responseCode}: $path")
            return con.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            con.disconnect()
        }
    }

    private fun parseTime(s: String): LocalDateTime = OffsetDateTime.parse(s).atZoneSameInstant(JST).toLocalDateTime()

    // ---------- 府県予報の読み取り ----------

    /** 府県予報（配列の1つめ）と週間予報（2つめ）から、1つの地域に関係する値だけを取り出したもの */
    private class Forecast(
        val report: LocalDateTime?,
        val codes: Map<LocalDate, Int>,
        val pops6h: List<Pair<LocalDateTime, String>>,
        val temps: List<Pair<LocalDateTime, Int>>,
        val weekDates: List<LocalDate>,
        val weekCodes: List<Int?>,
        val weekPops: List<String>,
        val weekHi: List<String>,
        val weekLo: List<String>,
    ) {
        fun hiLo(d: LocalDate, today: LocalDate): Pair<Int?, Int?> {
            var hi: Int? = null
            var lo: Int? = null
            temps.filter { it.first.toLocalDate() == d }.forEach { (t, v) ->
                if (t.hour == 9) hi = v
                // 今日発表された予報の「今日0時」の値は最低気温ではない（11時・17時の発表では最高気温の繰り返し）ので使わない。
                // 前日17時の発表の「今日0時」は今日の最低気温なので使う
                if (t.hour == 0 && !(d == today && report?.toLocalDate() == today)) lo = v
            }
            val i = weekDates.indexOf(d)
            if (hi == null && i >= 0) hi = weekHi[i].toIntOrNull()
            if (lo == null && i >= 0) lo = weekLo[i].toIntOrNull()
            return hi to lo
        }

        fun dayPop(d: LocalDate): String? {
            val ps = pops6h.filter { it.first.toLocalDate() == d }.mapNotNull { it.second.toIntOrNull() }
            if (ps.isNotEmpty()) return ps.max().toString()
            val i = weekDates.indexOf(d)
            return if (i >= 0) weekPops[i].ifBlank { null } else null
        }

        /** 府県予報の天気（3日分）。ない日は週間予報の天気 */
        fun codeFor(d: LocalDate): Int? = codes[d] ?: weekDates.indexOf(d).takeIf { it >= 0 }?.let { weekCodes.getOrNull(it) }

        fun popAt(t: LocalDateTime): String? =
            pops6h.lastOrNull { !t.isBefore(it.first) && t.isBefore(it.first.plusHours(6)) }?.second?.ifBlank { null }
    }

    private fun parseForecast(json: String, c10: String, city: String, sid: String, office: String): Forecast {
        val root = JSONArray(json)
        val srfObj = root.getJSONObject(0)
        val srf = srfObj.getJSONArray("timeSeries")
        val report = srfObj.optString("reportDatetime").takeIf { it.isNotBlank() }?.let { parseTime(it) }

        val codes = mutableMapOf<LocalDate, Int>()
        srf.getJSONObject(0).let { ts ->
            val tds = ts.getJSONArray("timeDefines").strings().map { parseTime(it).toLocalDate() }
            ts.areaFor(c10)?.optJSONArray("weatherCodes")?.strings()?.forEachIndexed { i, c ->
                c.toIntOrNull()?.let { codes[tds[i]] = it }
            }
        }
        val pops = mutableListOf<Pair<LocalDateTime, String>>()
        if (srf.length() > 1) srf.getJSONObject(1).let { ts ->
            val tds = ts.getJSONArray("timeDefines").strings().map { parseTime(it) }
            ts.areaFor(c10)?.optJSONArray("pops")?.strings()?.forEachIndexed { i, p -> pops += tds[i] to p }
        }
        val temps = mutableListOf<Pair<LocalDateTime, Int>>()
        if (srf.length() > 2) srf.getJSONObject(2).let { ts ->
            val tds = ts.getJSONArray("timeDefines").strings().map { parseTime(it) }
            val areas = ts.getJSONArray("areas")
            val a = (0 until areas.length()).map { areas.getJSONObject(it) }
                .firstOrNull { val ar = it.getJSONObject("area"); ar.getString("code") == sid || ar.getString("name") == city }
            a?.optJSONArray("temps")?.strings()?.forEachIndexed { i, v -> v.toIntOrNull()?.let { temps += tds[i] to it } }
        }

        var wd = emptyList<LocalDate>()
        var wc = emptyList<Int?>()
        var wp = emptyList<String>()
        var wh = emptyList<String>()
        var wl = emptyList<String>()
        if (root.length() > 1) {
            val wk = root.getJSONObject(1).getJSONArray("timeSeries")
            wk.getJSONObject(0).let { ts ->
                wd = ts.getJSONArray("timeDefines").strings().map { parseTime(it).toLocalDate() }
                // 週間予報の地域は、東京都のように地域ごとのときと、神奈川県のように府県で1つのときがある
                val a = ts.areaFor(c10) ?: ts.areaFor(office) ?: ts.getJSONArray("areas").getJSONObject(0)
                wc = a.optJSONArray("weatherCodes")?.strings()?.map { it.toIntOrNull() } ?: emptyList()
                wp = a.optJSONArray("pops")?.strings() ?: emptyList()
            }
            if (wk.length() > 1) wk.getJSONObject(1).let { ts ->
                val areas = ts.getJSONArray("areas")
                val a = ts.areaFor(sid)
                    ?: (0 until areas.length()).map { areas.getJSONObject(it) }.firstOrNull { it.getJSONObject("area").getString("name") == city }
                    ?: areas.getJSONObject(0)
                wh = a.optJSONArray("tempsMax")?.strings() ?: emptyList()
                wl = a.optJSONArray("tempsMin")?.strings() ?: emptyList()
            }
        }
        return Forecast(report, codes, pops, temps, wd, wc, wp, wh.padTo(wd.size), wl.padTo(wd.size))
    }

    // ---------- アメダス ----------

    private fun latestObsTime(): LocalDateTime = parseTime(get("amedas/data/latest_time.txt").trim())

    /** 今日0時からの10分ごとの気温（地点番号を指定） */
    private fun obsToday(sid: String, latest: LocalDateTime): Map<LocalDateTime, Double> {
        if (sid.isBlank()) return emptyMap()
        val day = latest.toLocalDate()
        val ymd = day.format(DateTimeFormatter.BASIC_ISO_DATE)
        val out = mutableMapOf<LocalDateTime, Double>()
        for (hh in 0..latest.hour step 3) {
            val json = runCatching { get("amedas/data/point/$sid/${ymd}_%02d.json".format(hh)) }.getOrNull() ?: continue
            val o = JSONObject(json)
            o.keys().forEach { k ->
                val t = LocalDateTime.parse(k, DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                val temp = o.getJSONObject(k).optJSONArray("temp")
                if (temp != null && !temp.isNull(0)) out[t] = temp.getDouble(0)
            }
        }
        return out
    }

    // ---------- 1地点の天気 ----------

    suspend fun local(loc: Loc): LocalWeather = withContext(Dispatchers.IO) {
        val area = catalog.areaByCode.getValue(loc.c10)
        val now = nowJst()
        val today = now.toLocalDate()
        val f = parseForecast(get("forecast/data/forecast/${area.office}.json"), area.c10, area.city, area.sid, area.office)

        // 地域時系列予報（3時間ごとの天気と予想気温）
        val vTemp = mutableMapOf<LocalDateTime, Int>()
        val vWx = mutableMapOf<LocalDateTime, String>()
        runCatching { JSONObject(get("jmatile/data/wdist/VPFD/${area.c10}.json")) }.getOrNull()?.let { v ->
            v.optJSONObject("areaTimeSeries")?.let { a ->
                val tds = a.getJSONArray("timeDefines")
                val wx = a.getJSONArray("weather")
                for (i in 0 until tds.length()) vWx[parseTime(tds.getJSONObject(i).getString("dateTime"))] = wx.getString(i)
            }
            v.optJSONObject("pointTimeSeries")?.let { p ->
                val tds = p.getJSONArray("timeDefines")
                val tt = p.getJSONArray("temperature")
                for (i in 0 until tds.length()) {
                    val x = tt.opt(i)
                    if (x is Number) vTemp[parseTime(tds.getJSONObject(i).getString("dateTime"))] = x.toInt()
                }
            }
        }

        val latest = runCatching { latestObsTime() }.getOrNull()
        val obs = if (latest != null && latest.toLocalDate() == today) runCatching { obsToday(area.sid, latest) }.getOrDefault(emptyMap()) else emptyMap()
        val current = obs.maxByOrNull { it.key }?.value

        // これからの時刻の値を保存してから、保存分（前回までの発表）と合わせて使う
        val dates = (0..2).map { today.plusDays(it.toLong()) }
        val fresh = mutableMapOf<LocalDateTime, SlotCache.Entry>()
        dates.forEach { d ->
            SLOT_HOURS.forEach { h ->
                val t = d.atTime(h, 0)
                val e = SlotCache.Entry(vWx[t], vTemp[t], f.popAt(t))
                if (e.weather != null || e.temp != null || e.pop != null) fresh[t] = e
            }
        }
        cache.save(area.c10, fresh, today)
        val saved = cache.load(area.c10)

        val days = dates.mapIndexed { i, d ->
            var (hi, lo) = f.hiLo(d, today)
            if (i == 0 && obs.isNotEmpty()) {
                if (lo == null) lo = roundHalfUp(obs.values.min())
                if (hi == null) hi = roundHalfUp(obs.values.max())
            }
            val dayPop = f.dayPop(d)
            val slots = SLOT_HOURS.map { h ->
                val t = d.atTime(h, 0)
                val label = if (h == 0) 24 else h
                if (!t.isAfter(now)) {
                    val s = saved[t]
                    Slot(t, label, s?.weather, obs[t]?.let { roundHalfUp(it) } ?: s?.temp, s?.pop, false)
                } else {
                    val vt = vTemp[t]
                    val est = vt == null && hi != null && lo != null
                    val temp = vt ?: if (est) roundHalfUp((hi!! + lo!!) / 2.0) else null
                    val pop = f.popAt(t) ?: if (f.pops6h.none { it.first.toLocalDate() == d }) dayPop else null
                    Slot(t, label, vWx[t], temp, pop, est)
                }
            }
            DayForecast(d, f.codes[d], hi, lo, dayPop, slots)
        }

        // 週間天気は明日から。日付が変わった直後は、前日の週間予報の今日の分を外す
        val week = f.weekDates.mapIndexed { i, d -> i to d }.filter { it.second.isAfter(today) }.map { (i, d) ->
            var hi = f.weekHi.getOrElse(i) { "" }
            var lo = f.weekLo.getOrElse(i) { "" }
            var pop = f.weekPops.getOrElse(i) { "" }
            // 週間予報の明日の分は空なので、府県予報の値で埋める
            days.firstOrNull { it.date == d }?.let { day ->
                if (hi.isBlank()) hi = day.hi?.toString() ?: ""
                if (lo.isBlank()) lo = day.lo?.toString() ?: ""
                if (pop.isBlank()) pop = day.pop ?: ""
            }
            WeekDay(d, f.weekCodes.getOrNull(i), hi, lo, pop)
        }
        LocalWeather(loc, days, week, current, f.report, now)
    }

    // ---------- 全国 ----------

    suspend fun national(): NationalWeather = coroutineScope {
        val now = nowJst()
        val today = now.toLocalDate()
        // 全国は、府県予報の3日分に週間予報を足して7日分
        val dates = (0..6).map { today.plusDays(it.toLong()) }
        val gate = Semaphore(6)
        val texts = catalog.offices.map { o ->
            async(Dispatchers.IO) { gate.withPermit { o to runCatching { get("forecast/data/forecast/$o.json") }.getOrNull() } }
        }.awaitAll().toMap()

        // 今日の最高・最低が発表に含まれないとき（17時の発表など）は、アメダスの3時間ごとの全国の観測値から求める
        val obsMin = mutableMapOf<String, Double>()
        val obsMax = mutableMapOf<String, Double>()
        runCatching {
            val latest = withContext(Dispatchers.IO) { latestObsTime() }
            if (latest.toLocalDate() == today) {
                val times = (0..latest.hour step 3).map { today.atTime(it, 0) } + latest
                times.distinct().map { t ->
                    async(Dispatchers.IO) {
                        gate.withPermit { runCatching { get("amedas/data/map/${t.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))}.json") }.getOrNull() }
                    }
                }.awaitAll().filterNotNull().forEach { json ->
                    val o = JSONObject(json)
                    o.keys().forEach { sid ->
                        val temp = o.getJSONObject(sid).optJSONArray("temp")
                        if (temp != null && !temp.isNull(0)) {
                            val v = temp.getDouble(0)
                            obsMin[sid] = minOf(obsMin[sid] ?: v, v)
                            obsMax[sid] = maxOf(obsMax[sid] ?: v, v)
                        }
                    }
                }
            }
        }

        var report: LocalDateTime? = null
        val byArea = mutableMapOf<String, AreaDays>()
        catalog.prefs.flatMap { it.areas }.forEach { a ->
            val json = texts[a.office] ?: return@forEach
            val f = runCatching { parseForecast(json, a.c10, a.city, a.sid, a.office) }.getOrNull() ?: return@forEach
            if (report == null) report = f.report
            val his = mutableListOf<Int?>()
            val los = mutableListOf<Int?>()
            dates.forEachIndexed { i, d ->
                var (hi, lo) = f.hiLo(d, today)
                if (i == 0) {
                    if (hi == null) hi = obsMax[a.sid]?.let { roundHalfUp(it) }
                    if (lo == null) lo = obsMin[a.sid]?.let { roundHalfUp(it) }
                }
                his += hi
                los += lo
            }
            byArea[a.c10] = AreaDays(dates.map { f.codeFor(it) }, his, los, dates.map { f.dayPop(it) })
        }
        NationalWeather(byArea, dates, report, now)
    }

    companion object {
        /** 3時間ごとの枠（0時は「24時」と表示する） */
        val SLOT_HOURS = listOf(0, 3, 6, 9, 12, 15, 18, 21)
    }
}

private fun JSONObject.areaFor(code: String): JSONObject? {
    val areas = optJSONArray("areas") ?: return null
    return (0 until areas.length()).map { areas.getJSONObject(it) }.firstOrNull { it.getJSONObject("area").getString("code") == code }
}

private fun List<String>.padTo(n: Int): List<String> = if (size >= n) this else this + List(n - size) { "" }
