package app.einkweather.widget

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.einkweather.data.AreaCatalog
import app.einkweather.data.Prefs
import app.einkweather.data.WeatherRepository
import app.einkweather.data.nowJst
import app.einkweather.model.Loc
import app.einkweather.model.LocalWeather
import app.einkweather.model.NationalWeather
import app.einkweather.model.Region
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.LocalDate

/**
 * ウィジェットの表示の状態と天気のデータ。動きはアプリの WeatherViewModel と同じにしてある。
 * 登録地点・現在地・配色はアプリの設定（Prefs）をそのまま使い、
 * どの地点・どの画面を出しているかはウィジェット用の設定（"widget"）に保存して、プロセスが終わっても戻せるようにする。
 * 置いたウィジェットが複数あっても、表示の状態は1つを共有する
 */
object WidgetModel {
    private lateinit var app: Context
    lateinit var catalog: AreaCatalog; private set
    private lateinit var repo: WeatherRepository
    private val fetchLock = Mutex()

    /** 状態を変えたあと、ウィジェットの画面全体を描き直させるための番号 */
    var version by mutableIntStateOf(0); private set
    var nationalMode by mutableStateOf(false); private set
    var idx by mutableIntStateOf(0); private set
    /** 全国の天気で代表都市を押して開いた、登録していない地点 */
    var temp by mutableStateOf<Loc?>(null); private set
    var region by mutableStateOf<Region?>(null); private set
    var mapDay by mutableIntStateOf(0); private set

    var weather by mutableStateOf<Map<String, LocalWeather>>(emptyMap()); private set
    var national by mutableStateOf<NationalWeather?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    /** 更新ボタンのあと少しの間だけ見出しに出す「何時何分に取得しました」 */
    var notice by mutableStateOf<String?>(null)

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        catalog = AreaCatalog(app)
        repo = WeatherRepository(app, catalog)
        val sp = sp()
        nationalMode = sp.getBoolean("national", false)
        idx = sp.getInt("idx", 0)
        temp = sp.getString("temp_c10", null)?.let { c10 -> catalog.areaByCode[c10]?.let { Loc(it.c10, it.city) } }
        region = sp.getString("region", null)?.let { n -> catalog.regions.firstOrNull { it.name == n } }
        mapDay = sp.getInt("map_day", 0)
    }

    private fun sp() = app.getSharedPreferences("widget", Context.MODE_PRIVATE)

    private fun save() {
        sp().edit()
            .putBoolean("national", nationalMode)
            .putInt("idx", idx)
            .putString("temp_c10", temp?.c10)
            .putString("region", region?.name)
            .putInt("map_day", mapDay)
            .apply()
        version++
    }

    /** アプリで配色・登録地点・現在地が変わったときに、ウィジェットを描き直させる */
    fun touch() { version++ }

    // ---------- アプリの設定から決まる値（WeatherViewModel と同じ） ----------

    val gps: Loc? get() = Prefs.lastGps(app)
    /** 表示する地点の並び：現在地を先頭にし、同じ地域の登録地点は並べない */
    val locList: List<Loc> get() = gps.let { g -> listOfNotNull(g) + Prefs.registered(app).filter { it.c10 != g?.c10 } }
    val currentLoc: Loc? get() = temp ?: locList.let { it.getOrNull(idx.coerceAtMost((it.size - 1).coerceAtLeast(0))) }
    val shownIdx: Int get() = idx.coerceAtMost((locList.size - 1).coerceAtLeast(0))
    val isGpsShown: Boolean get() = temp == null && gps != null && shownIdx == 0
    val nationalDates: List<LocalDate> get() = national?.dates ?: (0..6).map { nowJst().toLocalDate().plusDays(it.toLong()) }

    val canPrev: Boolean get() = if (nationalMode) mapDay > 0 else temp == null && shownIdx > 0
    val canNext: Boolean get() = if (nationalMode) mapDay < nationalDates.size - 1 else temp == null && shownIdx < locList.size - 1

    // ---------- 取得 ----------

    /** 取得から10分たったか、日付が変わったら取り直す */
    private fun stale(fetchedAt: java.time.LocalDateTime?): Boolean {
        if (fetchedAt == null) return true
        val now = nowJst()
        return Duration.between(fetchedAt, now).toMinutes() >= 10 || fetchedAt.toLocalDate() != now.toLocalDate()
    }

    /** 今の画面に要る天気を取得する。取得できたら true */
    suspend fun ensureLoaded(force: Boolean = false): Boolean = fetchLock.withLock {
        runCatching {
            if (nationalMode) {
                if (force || stale(national?.fetchedAt)) national = repo.national()
            } else {
                val loc = currentLoc ?: return@runCatching
                if (force || stale(weather[loc.c10]?.fetchedAt)) weather = weather + (loc.c10 to repo.local(loc))
            }
        }.onSuccess { error = null }.onFailure {
            error = if (nationalMode) "全国の天気を取得できませんでした。通信できる状態で更新ボタンを押してください。"
            else "天気を取得できませんでした。通信できる状態で更新ボタンを押してください。"
        }.isSuccess
    }

    val reportLabel: String?
        get() = (if (nationalMode) national?.reportTime else currentLoc?.let { weather[it.c10]?.reportTime })
            ?.let { "${it.monthValue}/${it.dayOfMonth} ${it.hour}時発表" }

    // ---------- ボタン（WeatherViewModel と同じ動き） ----------

    fun step(d: Int) {
        if (nationalMode) {
            mapDay = (mapDay + d).coerceIn(0, nationalDates.size - 1)
        } else if (temp == null) {
            idx = (shownIdx + d).coerceIn(0, (locList.size - 1).coerceAtLeast(0))
        }
        save()
    }

    /**
     * 更新ボタンで最初の画面に戻す（アプリと同じ）。地点の天気を表示中は現在地（なければ1番目の登録地点）に、
     * 全国の天気を表示中は今日の全国の地図に戻す。現在地はアプリが最後に調べたもの
     */
    fun resetForRefresh() {
        if (nationalMode) {
            mapDay = 0
            region = null
        } else {
            temp = null
            idx = 0
        }
        save()
    }

    /** 地点の天気と全国の天気を切り替える。全国はいつも全国の地図から、地点は登録地点（現在地）の並びに戻す */
    fun toggle() {
        nationalMode = !nationalMode
        temp = null
        region = null
        save()
    }

    /** 全国の地図でタップした府県の地方を開く */
    fun openRegionOf(prefName: String) {
        region = catalog.regionByPref[prefName]
        save()
    }

    /** 地方の画面から全国の地図に戻る（アプリでは端末の戻る操作） */
    fun backToMap() {
        region = null
        save()
    }

    /** 地方の画面で代表都市のカードを押したとき：その地点の天気を出す */
    fun cityTapped(c10: String) {
        val a = catalog.areaByCode[c10] ?: return
        temp = Loc(a.c10, a.city)
        nationalMode = false
        save()
    }
}
