package app.einkweather

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.einkweather.data.AreaCatalog
import app.einkweather.data.GpsLocator
import app.einkweather.data.Prefs
import app.einkweather.data.WeatherRepository
import app.einkweather.data.nowJst
import app.einkweather.model.AppStyle
import app.einkweather.model.AppTheme
import app.einkweather.model.Area
import app.einkweather.model.Loc
import app.einkweather.model.LocalWeather
import app.einkweather.model.NationalWeather
import app.einkweather.model.Pref
import app.einkweather.model.Region
import androidx.glance.appwidget.updateAll
import app.einkweather.widget.WeatherWidget
import app.einkweather.widget.WidgetModel
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate

class WeatherViewModel(app: Application) : AndroidViewModel(app) {
    val catalog = AreaCatalog(app)
    private val repo = WeatherRepository(app, catalog)
    private val gpsLocator = GpsLocator(app)

    var theme by mutableStateOf(Prefs.theme(app)); private set
    var style by mutableStateOf(Prefs.style(app)); private set
    var registered by mutableStateOf(Prefs.registered(app)); private set
    /** GPSで決めた現在地の地域。位置が取れないときは前回の値 */
    var gps by mutableStateOf(Prefs.lastGps(app)); private set
    var gpsAllowed by mutableStateOf(gpsLocator.hasPermission()); private set

    /** 全国の天気を表示しているとき true */
    var nationalMode by mutableStateOf(false); private set
    /** 設定の「地点を追加」から全国の天気で地点を選んでいるとき true */
    var select by mutableStateOf(false); private set
    var settingsOpen by mutableStateOf(false); private set
    var idx by mutableIntStateOf(0); private set
    /** 全国の天気で代表都市を押して開いた、登録していない地点 */
    var temp by mutableStateOf<Loc?>(null); private set
    /** 全国の天気で開いている地方。null のときは全国の地図 */
    var region by mutableStateOf<Region?>(null); private set
    var mapDay by mutableIntStateOf(0); private set

    var weather by mutableStateOf<Map<String, LocalWeather>>(emptyMap()); private set
    var national by mutableStateOf<NationalWeather?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var toast by mutableStateOf<String?>(null)

    /** 表示する地点の並び：現在地を先頭にし、同じ地域の登録地点は並べない */
    val locList: List<Loc> get() = listOfNotNull(gps) + registered.filter { it.c10 != gps?.c10 }
    val currentLoc: Loc? get() = temp ?: locList.getOrNull(idx)
    val isGpsShown: Boolean get() = temp == null && gps != null && idx == 0
    val showingNational: Boolean get() = nationalMode || select
    val nationalDates: List<LocalDate> get() = national?.dates ?: (0..6).map { nowJst().toLocalDate().plusDays(it.toLong()) }
    val reportLabel: String?
        get() = (currentLoc?.let { weather[it.c10]?.reportTime } ?: national?.reportTime)?.let { "${it.monthValue}/${it.dayOfMonth} ${it.hour}時発表" }

    private var lastGpsCheck = 0L

    // アプリを開いたら、ホーム画面のウィジェットも描き直す
    init { notifyWidget() }

    fun onResume() {
        gpsAllowed = gpsLocator.hasPermission()
        if (gpsAllowed && System.currentTimeMillis() - lastGpsCheck > 10 * 60_000) updateGps()
        currentLoc?.let { load(it, force = false) }
        if (showingNational) loadNational(force = false)
    }

    fun onLocationPermissionResult() {
        gpsAllowed = gpsLocator.hasPermission()
        if (gpsAllowed) updateGps()
    }

    private fun updateGps() {
        lastGpsCheck = System.currentTimeMillis()
        viewModelScope.launch {
            val code = runCatching { gpsLocator.currentAreaCode() }.getOrNull() ?: return@launch
            val area = catalog.areaByCode[code] ?: return@launch
            val loc = Loc(area.c10, area.city)
            if (loc != gps) {
                gps = loc
                Prefs.setLastGps(getApplication(), loc)
                if (temp == null) idx = 0
                notifyWidget()
            }
            load(loc, force = false)
        }
    }

    /** 取得から10分たったか、日付が変わったら取り直す */
    private fun stale(w: LocalWeather?): Boolean {
        if (w == null) return true
        val now = nowJst()
        return Duration.between(w.fetchedAt, now).toMinutes() >= 10 || w.fetchedAt.toLocalDate() != now.toLocalDate()
    }

    private fun load(loc: Loc, force: Boolean, onDone: (() -> Unit)? = null) {
        if (!force && !stale(weather[loc.c10])) return
        viewModelScope.launch {
            runCatching { repo.local(loc) }
                .onSuccess { weather = weather + (loc.c10 to it); error = null; onDone?.invoke() }
                .onFailure { error = "天気を取得できませんでした。通信できる状態で更新ボタンを押してください。" }
        }
    }

    private fun loadNational(force: Boolean, onDone: (() -> Unit)? = null) {
        val n = national
        if (!force && n != null && Duration.between(n.fetchedAt, nowJst()).toMinutes() < 10 && n.fetchedAt.toLocalDate() == nowJst().toLocalDate()) return
        viewModelScope.launch {
            runCatching { repo.national() }
                .onSuccess { national = it; error = null; onDone?.invoke() }
                .onFailure { error = "全国の天気を取得できませんでした。通信できる状態で更新ボタンを押してください。" }
        }
    }

    /**
     * 更新ボタン：最新の天気を取り直し、最初の画面に戻す。
     * 地点の天気を表示中は現在地（GPS。現在地がなければ1番目の登録地点）に、
     * 全国の天気を表示中は今日の全国の地図に戻す（地方を開いていたら閉じる）
     */
    fun refresh() {
        val done = {
            val t = nowJst()
            toast = "%d:%02d に取得しました".format(t.hour, t.minute) + (reportLabel?.let { "（$it）" } ?: "")
        }
        if (showingNational) {
            mapDay = 0
            region = null
        } else {
            temp = null
            idx = 0
        }
        if (gpsAllowed) updateGps()
        if (showingNational) loadNational(force = true, onDone = done) else currentLoc?.let { load(it, force = true, onDone = done) }
    }

    // ---------- ボタン ----------

    val canPrev: Boolean get() = if (showingNational) mapDay > 0 else temp == null && idx > 0
    val canNext: Boolean get() = if (showingNational) mapDay < nationalDates.size - 1 else temp == null && idx < locList.size - 1

    fun prev() = step(-1)
    fun next() = step(1)

    private fun step(d: Int) {
        if (showingNational) {
            mapDay = (mapDay + d).coerceIn(0, nationalDates.size - 1)
        } else {
            idx = (idx + d).coerceIn(0, (locList.size - 1).coerceAtLeast(0))
            currentLoc?.let { load(it, force = false) }
        }
    }

    /**
     * 左下の切り替えボタン：地点の天気と全国の天気を切り替えるだけ。
     * 全国に切り替えたときはいつも全国の地図を出し、地点に切り替えたときは登録地点（現在地）の並びに戻す
     */
    fun toggle() {
        if (select) return
        if (showingNational) {
            nationalMode = false
            region = null
        } else {
            nationalMode = true
            temp = null
            region = null
            loadNational(force = false)
        }
    }

    /** 端末の戻る操作。処理したら true */
    fun back(): Boolean = when {
        settingsOpen -> { settingsOpen = false; true }
        showingNational && region != null -> { region = null; true }
        select -> { select = false; settingsOpen = true; true }
        temp != null -> { temp = null; nationalMode = true; true }
        nationalMode -> { nationalMode = false; true }
        else -> false
    }

    /** 全国の地図でタップした府県の地方を開く */
    fun openRegionOf(pref: Pref) { region = catalog.regionByPref[pref.name] }

    fun cityTapped(a: Area) {
        val loc = Loc(a.c10, a.city)
        if (select) {
            if (registered.none { it.c10 == a.c10 }) saveRegistered(registered + loc)
            select = false
            region = null
            settingsOpen = true
        } else {
            temp = loc
            nationalMode = false
            load(loc, force = false)
        }
    }

    // ---------- 設定 ----------

    fun openSettings() {
        select = false
        settingsOpen = true
    }

    fun closeSettings() { settingsOpen = false }

    fun startSelect() {
        settingsOpen = false
        select = true
        region = null
        loadNational(force = false)
    }

    fun removeRegistered(loc: Loc) {
        saveRegistered(registered.filter { it != loc })
        if (idx >= locList.size) idx = (locList.size - 1).coerceAtLeast(0)
    }

    private fun saveRegistered(list: List<Loc>) {
        registered = list
        Prefs.setRegistered(getApplication(), list)
        notifyWidget()
    }

    fun changeTheme(t: AppTheme) { theme = t; Prefs.setTheme(getApplication(), t); notifyWidget() }

    fun changeStyle(s: AppStyle) { style = s; Prefs.setStyle(getApplication(), s); notifyWidget() }

    /** 配色・登録地点・現在地が変わったら、ホーム画面のウィジェットも描き直す */
    private fun notifyWidget() {
        viewModelScope.launch {
            runCatching {
                WidgetModel.init(getApplication())
                WidgetModel.touch()
                WeatherWidget().updateAll(getApplication())
            }
        }
    }
}
