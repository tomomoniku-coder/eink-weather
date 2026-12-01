package app.einkweather.data

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 3時間ごとの予報の保存。気象庁の地域時系列予報は次の発表で過ぎた時刻の分が消えるので、
 * 取得するたびに時刻ごとの天気・予想気温・降水確率を地域ごとに保存し、
 * 過ぎた時刻の欄に日付が変わるまで表示する
 */
class SlotCache(context: Context) {
    private val sp = context.getSharedPreferences("slots", Context.MODE_PRIVATE)

    data class Entry(val weather: String?, val temp: Int?, val pop: String?)

    fun load(c10: String): Map<LocalDateTime, Entry> {
        val raw = sp.getString(c10, null) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            o.keys().asSequence().associate { k ->
                val e = o.getJSONObject(k)
                LocalDateTime.parse(k) to Entry(
                    e.optString("w").ifBlank { null },
                    if (e.has("t")) e.getInt("t") else null,
                    e.optString("p").ifBlank { null },
                )
            }
        }.getOrDefault(emptyMap())
    }

    /** 新しい値で上書きし、昨日より前の分を消す */
    fun save(c10: String, fresh: Map<LocalDateTime, Entry>, today: LocalDate) {
        val merged = load(c10).toMutableMap()
        fresh.forEach { (t, e) ->
            val old = merged[t]
            merged[t] = Entry(e.weather ?: old?.weather, e.temp ?: old?.temp, e.pop ?: old?.pop)
        }
        val o = JSONObject()
        merged.filterKeys { !it.toLocalDate().isBefore(today) }.forEach { (t, e) ->
            val j = JSONObject()
            e.weather?.let { j.put("w", it) }
            e.temp?.let { j.put("t", it) }
            e.pop?.let { j.put("p", it) }
            o.put(t.toString(), j)
        }
        sp.edit().putString(c10, o.toString()).apply()
    }
}
