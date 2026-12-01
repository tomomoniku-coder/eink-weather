package app.einkweather.data

import android.content.Context
import app.einkweather.model.AppStyle
import app.einkweather.model.AppTheme
import app.einkweather.model.Loc
import org.json.JSONArray
import org.json.JSONObject

/** アプリの設定（配色、アイコンと文字、登録した地点） */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun theme(c: Context): AppTheme =
        runCatching { AppTheme.valueOf(sp(c).getString("theme", null) ?: AppTheme.EINK.name) }.getOrDefault(AppTheme.EINK)

    fun setTheme(c: Context, t: AppTheme) = sp(c).edit().putString("theme", t.name).apply()

    fun style(c: Context): AppStyle =
        runCatching { AppStyle.valueOf(sp(c).getString("style", null) ?: AppStyle.SIMPLE.name) }.getOrDefault(AppStyle.SIMPLE)

    fun setStyle(c: Context, s: AppStyle) = sp(c).edit().putString("style", s.name).apply()

    /** 登録した地点。登録した順に並べる */
    fun registered(c: Context): List<Loc> {
        val raw = sp(c).getString("registered", null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Loc(o.getString("c10"), o.getString("name")) } }
        }.getOrDefault(emptyList())
    }

    fun setRegistered(c: Context, list: List<Loc>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("c10", it.c10).put("name", it.name)) }
        sp(c).edit().putString("registered", a.toString()).apply()
    }

    /** 最後に判定した現在地の地域。次に開いたとき、位置を取り直すまでの間に表示する */
    fun lastGps(c: Context): Loc? {
        val c10 = sp(c).getString("gps_c10", null) ?: return null
        return Loc(c10, sp(c).getString("gps_name", "") ?: "")
    }

    fun setLastGps(c: Context, loc: Loc) = sp(c).edit().putString("gps_c10", loc.c10).putString("gps_name", loc.name).apply()
}
