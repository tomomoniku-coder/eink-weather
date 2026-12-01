package app.einkweather.data

import android.content.Context
import app.einkweather.model.Area
import app.einkweather.model.Pref
import app.einkweather.model.Region
import app.einkweather.model.RegionCard
import app.einkweather.model.WxKind
import org.json.JSONArray
import org.json.JSONObject

/**
 * アプリに組み込んだ地域の一覧（assets/areas.json）と、天気コードの表（assets/telops.json）。
 * areas.json は気象庁の area.json・地域時系列予報の代表地点・地域境界データから作り、
 * 府県画面のカードの位置（gx, gy）も入れてある
 */
class AreaCatalog(context: Context) {
    val prefs: List<Pref>
    val areaByCode: Map<String, Area>
    val prefByArea: Map<String, Pref>
    val regions: List<Region>
    /** 府県名から、その府県が入る地方 */
    val regionByPref: Map<String, Region>
    private val telops: Map<Int, String>

    init {
        val root = JSONObject(context.assets.open("areas.json").bufferedReader().use { it.readText() })
        val ps = root.getJSONArray("prefs")
        prefs = (0 until ps.length()).map { i ->
            val p = ps.getJSONObject(i)
            val areas = p.getJSONArray("areas")
            Pref(
                name = p.getString("name"),
                full = p.getString("full"),
                offices = p.getJSONArray("offices").strings(),
                areas = (0 until areas.length()).map { j ->
                    val a = areas.getJSONObject(j)
                    Area(
                        c10 = a.getString("c10"),
                        shortName = a.getString("name"),
                        areaName = a.getString("area"),
                        city = a.getString("city"),
                        office = a.getString("office"),
                        sid = a.getString("sid"),
                    )
                },
            )
        }
        areaByCode = prefs.flatMap { it.areas }.associateBy { it.c10 }
        prefByArea = prefs.flatMap { p -> p.areas.map { it.c10 to p } }.toMap()
        val rs = root.getJSONArray("regions")
        regions = (0 until rs.length()).map { i ->
            val r = rs.getJSONObject(i)
            val pos = r.getJSONObject("pos")
            Region(
                name = r.getString("name"),
                full = r.getString("full"),
                prefNames = r.getJSONArray("prefs").strings(),
                cols = r.getInt("C"),
                rows = r.getInt("R"),
                cards = pos.keys().asSequence().map { c10 ->
                    val xy = pos.getJSONArray(c10)
                    RegionCard(areaByCode.getValue(c10), xy.getInt(0), xy.getInt(1))
                }.toList(),
            )
        }
        regionByPref = regions.flatMap { r -> r.prefNames.map { it to r } }.toMap()
        val t = JSONObject(context.assets.open("telops.json").bufferedReader().use { it.readText() })
        telops = t.keys().asSequence().associate { it.toInt() to t.getString(it) }
    }

    val offices: List<String> get() = prefs.flatMap { it.offices }.distinct()

    fun telopName(code: Int?): String = code?.let { telops[it] } ?: ""

    /**
     * 天気コードを、アイコン1つか、2つのアイコンとつなぎ（後＝矢印、時々・一時＝斜線）に分ける。
     * 天気名（晴後曇など）の中の「晴・曇・雨・雪」を前から順に拾う
     */
    fun icons(code: Int?): WxIcons {
        val name = telopName(code)
        val seq = mutableListOf<WxKind>()
        val pos = mutableListOf<Int>()
        name.forEachIndexed { i, ch ->
            val k = when (ch) {
                '晴' -> WxKind.SUN
                '曇' -> WxKind.CLOUD
                '雨' -> WxKind.RAIN
                '雪' -> WxKind.SNOW
                else -> null
            }
            if (k != null && k !in seq) {
                seq += k
                pos += i
            }
        }
        if (seq.isEmpty()) return WxIcons(WxKind.CLOUD, null, false)
        if (seq.size == 1) return WxIcons(severe(name, seq[0]), null, false)
        val mid = name.substring(pos[0] + 1, pos[1])
        val later = mid.contains('後') || mid.contains("から") || mid.contains('は')
        return WxIcons(severe(name, seq[0]), severe(name, seq[1]), later)
    }

    /**
     * 天気名に「雷」「大」「強く降る」「暴風」「風雪」があるとき、雨と雪を荒天のアイコンに置き換える。
     * 雷は雨だけを置き換え、「雪で雷を伴う」のような雪の天気は雪のままにする
     */
    private fun severe(name: String, kind: WxKind): WxKind = when (kind) {
        WxKind.RAIN -> when {
            name.contains('雷') && !name.contains('雪') -> WxKind.THUNDER
            name.contains("暴風") -> WxKind.STORM_RAIN
            name.contains("大雨") || name.contains("強く降る") -> WxKind.HEAVY_RAIN
            else -> kind
        }
        WxKind.SNOW -> when {
            name.contains("暴風雪") || name.contains("風雪強い") -> WxKind.BLIZZARD
            name.contains("大雪") || name.contains("強く降る") -> WxKind.HEAVY_SNOW
            else -> kind
        }
        else -> kind
    }
}

/** 天気アイコンの組。second がないときは first だけを描く。later は「後」（矢印でつなぐ） */
data class WxIcons(val first: WxKind, val second: WxKind?, val later: Boolean)

/** 地域時系列予報の天気（晴れ・くもり・雨・雪 など）をアイコンの種類にする */
fun vpfdKind(s: String?): WxKind? = when {
    s.isNullOrBlank() -> null
    s.contains("雪") -> WxKind.SNOW
    s.contains("雨") -> WxKind.RAIN
    s.contains("くもり") -> WxKind.CLOUD
    else -> WxKind.SUN
}

internal fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
