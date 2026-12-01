package app.einkweather.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.einkweather.MainActivity
import app.einkweather.data.Prefs
import app.einkweather.data.WxIcons
import app.einkweather.data.nowJst
import app.einkweather.data.roundHalfUp
import app.einkweather.data.vpfdKind
import app.einkweather.model.DayForecast
import app.einkweather.model.LocalWeather
import app.einkweather.model.Region
import app.einkweather.model.WeekDay
import app.einkweather.model.WxKind
import app.einkweather.ui.IconSpec
import app.einkweather.ui.MAP_H
import app.einkweather.ui.MAP_W
import app.einkweather.ui.Palette
import app.einkweather.ui.SLOT_SP
import app.einkweather.ui.UiSpecs
import app.einkweather.ui.dayColorOf
import app.einkweather.ui.palette
import app.einkweather.ui.toBitmap
import app.einkweather.ui.weatherSpec
import app.einkweather.ui.weekdayLabel
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * ホーム画面のウィジェット。アプリと同じ画面（地点の天気／全国の地図／地方のカード）と下端のボタンを出す。
 * 設定ボタンだけはアプリを開く
 */
class WeatherWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetModel.init(context)
        WidgetModel.ensureLoaded()
        provideContent { WidgetContent() }
    }
}

/**
 * 横4マス・縦5マスのウィジェット。
 * アプリを入れ直すと、ホーム画面のアプリがウィジェットを読み込み中の表示に戻すことがあり、
 * Glance は状態が変わらないと描き直しを送らないので、入れ直しの5秒後に状態の番号を進めて描き直させる
 */
class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                delay(5000)
                WidgetModel.init(context)
                WidgetModel.touch()
                WeatherWidget().updateAll(context)
            } finally {
                pending.finish()
            }
        }
    }
}

/** 縦長（縦6マス）。中身は WeatherWidget と同じ */
class WeatherWidgetTallReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

/** さらに縦長（縦7マス）。中身は WeatherWidget と同じ */
class WeatherWidgetTallerReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

// ---------- 操作 ----------

private val PREF_KEY = ActionParameters.Key<String>("pref")
private val C10_KEY = ActionParameters.Key<String>("c10")

/** 状態を変えたらすぐ描き直し、要る天気を取得してからもう一度描き直す */
private suspend fun afterChange(context: Context) {
    WeatherWidget().updateAll(context)
    WidgetModel.ensureLoaded()
    WeatherWidget().updateAll(context)
}

class PrevAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetModel.init(context); WidgetModel.step(-1); afterChange(context)
    }
}

class NextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetModel.init(context); WidgetModel.step(1); afterChange(context)
    }
}

class ToggleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetModel.init(context); WidgetModel.toggle(); afterChange(context)
    }
}

class OpenRegionAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetModel.init(context)
        parameters[PREF_KEY]?.let { WidgetModel.openRegionOf(it) }
        WeatherWidget().updateAll(context)
    }
}

class BackToMapAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetModel.init(context); WidgetModel.backToMap(); WeatherWidget().updateAll(context)
    }
}

class CityAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetModel.init(context)
        parameters[C10_KEY]?.let { WidgetModel.cityTapped(it) }
        afterChange(context)
    }
}

/** 更新ボタン：現在地か今日の全国の地図に戻して取り直し、アプリと同じ「何時何分に取得しました（何時発表）」を出す */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetModel.init(context)
        WidgetModel.resetForRefresh()
        WeatherWidget().updateAll(context)
        val ok = WidgetModel.ensureLoaded(force = true)
        WidgetModel.touch()
        WeatherWidget().updateAll(context)
        val t = nowJst()
        val msg = if (ok) "%d:%02d に取得しました".format(t.hour, t.minute) + (WidgetModel.reportLabel?.let { "（$it）" } ?: "")
        else WidgetModel.error ?: return
        // アプリの通知が許可されていないと、ホーム画面にいる間のトーストは出ないので、見出しにも4秒だけ出す
        Handler(Looper.getMainLooper()).post { Toast.makeText(context.applicationContext, msg, Toast.LENGTH_SHORT).show() }
        WidgetModel.notice = msg
        WidgetModel.touch()
        WeatherWidget().updateAll(context)
        delay(4000)
        if (WidgetModel.notice == msg) {
            WidgetModel.notice = null
            WidgetModel.touch()
            WeatherWidget().updateAll(context)
        }
    }
}

// ---------- アイコンの画像 ----------

/**
 * ウィジェットは Compose の ImageVector を出せないので、IconSpec から Bitmap を作って出す。
 * 同じアイコンは同じ Bitmap を使い回し、ウィジェットに送るデータを小さくする。
 * 送れるデータの大きさに上限があるため、画素数は2倍の画面密度までにする
 */
private object Bitmaps {
    private val cache = object : LinkedHashMap<String, Bitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > 150
    }

    private fun px(context: Context, dp: Dp) = (dp.value * min(context.resources.displayMetrics.density, 2f)).roundToInt()

    @Synchronized
    fun weather(context: Context, kind: WxKind, p: Palette, dp: Dp): Bitmap {
        val px = px(context, dp)
        return cache.getOrPut("w:$kind:${p.hashCode()}:$px") { weatherSpec(kind, p).toBitmap(px) }
    }

    @Synchronized
    fun ui(context: Context, name: String, spec: IconSpec, tint: Color, dp: Dp): Bitmap {
        val px = px(context, dp)
        return cache.getOrPut("u:$name:${tint.value}:$px") { spec.toBitmap(px, tint) }
    }
}

@Composable
private fun WxKindImage(kind: WxKind, p: Palette, size: Dp) {
    Image(ImageProvider(Bitmaps.weather(LocalContext.current, kind, p, size)), contentDescription = null, modifier = GlanceModifier.size(size))
}

@Composable
private fun UiImage(name: String, spec: IconSpec, tint: Color, size: Dp) {
    Image(ImageProvider(Bitmaps.ui(LocalContext.current, name, spec, tint, size)), contentDescription = null, modifier = GlanceModifier.size(size))
}

/** 天気コードのアイコン。2つの天気は、矢印（のち）か斜線（時々・一時）でつなぐ（アプリの WxIcon と同じ比率） */
@Composable
private fun WxImage(icons: WxIcons, p: Palette, size: Dp) {
    val second = icons.second
    if (second == null) {
        WxKindImage(icons.first, p, size)
        return
    }
    val small = size * 0.7f
    Row(verticalAlignment = Alignment.CenterVertically) {
        WxKindImage(icons.first, p, small)
        Spacer(GlanceModifier.width(1.dp))
        if (icons.later) UiImage("later", UiSpecs.Later, p.text, (size.value * 0.22f).coerceAtLeast(8f).dp)
        else UiImage("sometimes", UiSpecs.Sometimes, p.text, (size.value * 0.22f).coerceAtLeast(8f).dp)
        Spacer(GlanceModifier.width(1.dp))
        WxKindImage(second, p, small)
    }
}

// ---------- 文字 ----------

private fun Palette.fontName(light: Boolean = false): FontFamily = FontFamily(
    when {
        simple && light -> "sans-serif-condensed-light"
        simple -> "sans-serif-condensed"
        light -> "sans-serif-light"
        else -> "sans-serif"
    },
)

@Composable
private fun T(
    text: String, p: Palette, size: TextUnit, color: Color = p.text, light: Boolean = false,
    modifier: GlanceModifier = GlanceModifier, align: TextAlign = TextAlign.Start,
) {
    Text(
        text, modifier = modifier, maxLines = 1,
        style = TextStyle(color = ColorProvider(color), fontSize = size, fontFamily = p.fontName(light), textAlign = align),
    )
}

/** 「最高/最低」を色分けして並べる */
@Composable
private fun HiLo(hi: String?, lo: String?, p: Palette, size: TextUnit) {
    Row {
        T(hi?.ifBlank { null } ?: "－", p, size, p.hi)
        T("/", p, size, p.sub)
        T(lo?.ifBlank { null } ?: "－", p, size, p.lo)
    }
}

/** 枠線つきの角の丸い入れ物。Glance には枠線がないので、枠の色の上に1つ内側の面を重ねる */
@Composable
private fun Framed(
    p: Palette, bg: Color, radius: Dp, modifier: GlanceModifier = GlanceModifier, line: Dp = 1.dp,
    content: @Composable () -> Unit,
) {
    Box(modifier.background(p.border).cornerRadius(radius).padding(line)) {
        Box(GlanceModifier.fillMaxSize().background(bg).cornerRadius(radius - line)) { content() }
    }
}

// ---------- 画面全体 ----------

/**
 * 見出しと下端のボタンの帯は、E-inkカレンダーのウィジェットと同じ寸法にする。
 * 見出し：14spの文字、上8dp・下6dpの余白（約33dp）。ボタン：直径34dp・アイコン20dp、帯は上6dp・下8dpの余白（約49dp）
 */
private val HEADER_H = 33.dp
private val BAR_H = 49.dp
private val BUTTON = 34.dp
private val BUTTON_ICON = 20.dp

@Composable
private fun WidgetContent() {
    WidgetModel.version // 状態が変わったら全体を描き直す
    val ctx = LocalContext.current
    val p = palette(Prefs.theme(ctx), Prefs.style(ctx))
    val size = LocalSize.current
    Column(GlanceModifier.fillMaxSize().background(p.card).cornerRadius(16.dp)) {
        Box(GlanceModifier.defaultWeight().fillMaxWidth().background(p.bg)) {
            if (WidgetModel.nationalMode) NationalPart(p, size.width, size.height - BAR_H)
            else LocalPart(p, size.width, size.height - BAR_H)
        }
        BottomBar(p)
    }
}

@Composable
private fun Divider(color: Color) = Box(GlanceModifier.fillMaxWidth().height(1.dp).background(color)) {}

@Composable
private fun Message(text: String, p: Palette) {
    Text(
        text, modifier = GlanceModifier.padding(16.dp),
        style = TextStyle(color = ColorProvider(p.sub), fontSize = 14.sp, fontFamily = p.fontName()),
    )
}

// ---------- 地点の天気 ----------

/*
 * ウィジェットの地点の天気は、今日と明日のカードと週間天気を出す（明後日のカードは出さない）。
 * 高さが足りないときは、明日の3時間ごとの欄を「時刻と天気」だけに、週間天気を「日付と天気」だけにし、
 * 入る分だけ 明日の気温 → 週間天気の気温 → 明日の降水確率 の順に足す。週間天気の降水確率は出さない
 */

/** カードの3時間ごとの欄より上の高さ：上の余白6・日付27・アイコンと気温の段74・線1・欄の上の余白8・下の余白8 */
private val CARD_BASE = 124.dp
private val SLOT_TIME_H = 16.dp
private val SLOT_ICON_H = 22.dp
private val SLOT_TEMP_H = 19.dp
private val SLOT_POP_H = 19.dp
/** 週間天気の日付と天気だけの高さ：上の余白6・日付18・間3・天気24・下の余白7（と少しのゆとり） */
private val WEEK_BASE = 60.dp
private val WEEK_TEMP_H = 19.dp
private val GAP = 6.dp

private fun cardHeight(temp: Boolean, pop: Boolean) =
    CARD_BASE + SLOT_TIME_H + SLOT_ICON_H + (if (temp) SLOT_TEMP_H else 0.dp) + (if (pop) SLOT_POP_H else 0.dp)

@Composable
private fun LocalPart(p: Palette, width: Dp, height: Dp) {
    val loc = WidgetModel.currentLoc
    Column(GlanceModifier.fillMaxSize()) {
        LocalHeader(p)
        val w = loc?.let { WidgetModel.weather[it.c10] }
        Column(GlanceModifier.fillMaxSize().padding(6.dp)) {
            when {
                loc == null -> Message("アプリの設定から地点を登録するか、アプリで現在地の利用を許可してください。", p)
                w == null -> Message(WidgetModel.error ?: "天気を取得しています", p)
                else -> {
                    val room = height - HEADER_H - 1.dp - 12.dp
                    val today = cardHeight(temp = true, pop = true)
                    var showTomorrow = w.days.size > 1
                    var showWeek = true
                    var tomorrowTemp = false
                    var weekTemp = false
                    var tomorrowPop = false
                    fun used() = today +
                        (if (showTomorrow) GAP + cardHeight(tomorrowTemp, tomorrowPop) else 0.dp) +
                        (if (showWeek) GAP + WEEK_BASE + (if (weekTemp) WEEK_TEMP_H else 0.dp) else 0.dp)
                    // 一番小さい形でも入らなければ、明日を外し、それでも入らなければ週間天気も外す
                    if (used() > room) showTomorrow = false
                    if (used() > room) showWeek = false
                    // 入る分だけ足す
                    if (showTomorrow) { tomorrowTemp = true; if (used() > room) tomorrowTemp = false }
                    if (showWeek) { weekTemp = true; if (used() > room) weekTemp = false }
                    if (showTomorrow && tomorrowTemp) { tomorrowPop = true; if (used() > room) tomorrowPop = false }

                    DayCard(p, w.days[0], true, w, width - 12.dp, temp = true, pop = true)
                    if (showTomorrow) {
                        Spacer(GlanceModifier.height(GAP))
                        DayCard(p, w.days[1], false, w, width - 12.dp, temp = tomorrowTemp, pop = tomorrowPop)
                    }
                    if (showWeek) {
                        Spacer(GlanceModifier.height(GAP))
                        WeekStrip(p, w.week, weekTemp)
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalHeader(p: Palette) {
    val loc = WidgetModel.currentLoc
    Column(GlanceModifier.fillMaxWidth()) {
        Row(
            GlanceModifier.fillMaxWidth().height(HEADER_H).background(p.card).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loc != null) {
                if (WidgetModel.isGpsShown) {
                    UiImage("pin", UiSpecs.Pin, p.text, 14.dp)
                    Spacer(GlanceModifier.width(3.dp))
                }
                T(loc.name, p, 14.sp)
                Spacer(GlanceModifier.width(6.dp))
                val area = WidgetModel.catalog.areaByCode[loc.c10]
                val pref = WidgetModel.catalog.prefByArea[loc.c10]
                val notice = WidgetModel.notice
                if (notice != null) {
                    T(notice, p, 11.sp, p.sub, modifier = GlanceModifier.defaultWeight().padding(top = 2.dp), align = TextAlign.End)
                } else {
                    T("${pref?.full ?: ""} ${area?.areaName ?: ""}", p, 11.sp, p.sub, modifier = GlanceModifier.defaultWeight().padding(top = 2.dp))
                    if (WidgetModel.temp == null) T("${WidgetModel.shownIdx + 1} / ${WidgetModel.locList.size}", p, 11.sp, p.sub)
                }
            } else {
                T("地点が未登録です", p, 14.sp)
            }
        }
        Divider(p.border)
    }
}

/**
 * 1日分のカード（アプリの DayCard と同じ並び）。幅が足りないときは、中央の3つの枠を同じ割合で狭くする。
 * temp・pop が false のときは、3時間ごとの欄の気温・降水確率を出さない（時刻と天気は必ず出す）
 */
@Composable
private fun DayCard(p: Palette, d: DayForecast, today: Boolean, w: LocalWeather, width: Dp, temp: Boolean, pop: Boolean) {
    val big = if (today && w.current != null) roundHalfUp(w.current) else d.hi
    val k = ((width.value - 18f) / 296f).coerceAtMost(1f)
    Framed(p, p.card, p.cardRadius, GlanceModifier.fillMaxWidth().height(cardHeight(temp, pop))) {
        Column(GlanceModifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)) {
            Row(GlanceModifier.padding(start = 2.dp), verticalAlignment = Alignment.Bottom) {
                T("${d.date.monthValue}/${d.date.dayOfMonth} ", p, if (p.simple) 21.sp else 19.sp, dayColorOf(d.date, p))
                T(weekdayLabel(d.date, p.simple), p, if (p.simple) 14.sp else 13.sp, dayColorOf(d.date, p), modifier = GlanceModifier.padding(bottom = 2.dp))
            }
            Row(GlanceModifier.fillMaxWidth().height(74.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.width((112 * k).dp), contentAlignment = Alignment.Center) {
                    WxImage(WidgetModel.catalog.icons(d.code), p, (64 * k).dp)
                }
                Box(GlanceModifier.width((88 * k).dp), contentAlignment = Alignment.Center) {
                    T("${big ?: "－"}°", p, (38 * k).sp, light = true)
                }
                Column(GlanceModifier.width((96 * k).dp).padding(start = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UiImage("thermo", UiSpecs.Thermo, p.text, 14.dp)
                        Spacer(GlanceModifier.width(4.dp))
                        T("${d.lo ?: "－"}°~${d.hi ?: "－"}°", p, 13.sp)
                    }
                    Spacer(GlanceModifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UiImage("drop", UiSpecs.Drop, p.text, 14.dp)
                        Spacer(GlanceModifier.width(4.dp))
                        T(d.pop?.let { "$it%" } ?: "－", p, 13.sp)
                    }
                }
            }
            Divider(p.rule)
            Row(GlanceModifier.fillMaxWidth().padding(top = 8.dp)) {
                d.slots.take(10).forEach { s ->
                    Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        // 何時の天気か。hourLabel の 24（その日の0時）は「0時」と書く
                        T("${s.hourLabel % 24}時", p, 10.sp, p.sub)
                        Spacer(GlanceModifier.height(3.dp))
                        Box(GlanceModifier.height(SLOT_ICON_H), contentAlignment = Alignment.Center) {
                            val kind = vpfdKind(s.weather)
                            if (kind != null) WxKindImage(kind, p, 18.dp) else T("－", p, 11.sp, p.mid)
                        }
                        // 気温と降水確率は同じ大きさ（アプリと同じ SLOT_SP）
                        if (temp) {
                            Spacer(GlanceModifier.height(3.dp))
                            T(s.temp?.let { "$it°" } ?: "－", p, SLOT_SP, if (s.estimated) p.mid else p.text)
                        }
                        if (pop) {
                            Spacer(GlanceModifier.height(3.dp))
                            T(s.pop?.let { "$it%" } ?: "－", p, SLOT_SP, p.sub)
                        }
                    }
                }
            }
        }
    }
}

/** 週間天気を横1行で。日付と天気、入るときは最高/最低気温も出す（降水確率は出さない） */
@Composable
private fun WeekStrip(p: Palette, week: List<WeekDay>, temp: Boolean) {
    Framed(p, p.card, p.cardRadius, GlanceModifier.fillMaxWidth().height(WEEK_BASE + (if (temp) WEEK_TEMP_H else 0.dp))) {
        Row(GlanceModifier.fillMaxSize()) {
            week.take(7).forEachIndexed { i, x ->
                Row(GlanceModifier.defaultWeight().fillMaxHeight()) {
                    if (i > 0) Box(GlanceModifier.width(1.dp).fillMaxHeight().background(p.rule)) {}
                    Column(
                        GlanceModifier.defaultWeight().fillMaxHeight().padding(top = 6.dp, bottom = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (p.simple) {
                            WeekdayBox(p, x.date, 12.sp)
                        } else {
                            Row(verticalAlignment = Alignment.Bottom) {
                                T("${x.date.dayOfMonth}", p, 13.sp, dayColorOf(x.date, p))
                                WeekdayBox(p, x.date, 9.sp)
                            }
                        }
                        Spacer(GlanceModifier.height(3.dp))
                        Box(GlanceModifier.height(24.dp), contentAlignment = Alignment.Center) {
                            WxImage(WidgetModel.catalog.icons(x.code), p, 22.dp)
                        }
                        if (temp) {
                            Spacer(GlanceModifier.height(3.dp))
                            HiLo(x.hi, x.lo, p, 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/** E-ink版の曜日：日曜は黒地に白抜き、土曜は枠で囲む（アプリの WeekdayBox と同じ） */
@Composable
private fun WeekdayBox(p: Palette, d: LocalDate, size: TextUnit) {
    val label = weekdayLabel(d, p.simple)
    val sun = d.dayOfWeek == DayOfWeek.SUNDAY
    val sat = d.dayOfWeek == DayOfWeek.SATURDAY
    when {
        p.eink && sun -> Box(GlanceModifier.background(p.text).cornerRadius(2.dp).padding(horizontal = 2.dp)) { T(label, p, size, p.card) }
        p.eink && sat -> Box(GlanceModifier.background(p.text).cornerRadius(2.dp).padding(1.dp)) {
            Box(GlanceModifier.background(p.card).cornerRadius(1.dp).padding(horizontal = 1.dp)) { T(label, p, size, p.text) }
        }
        else -> T(label, p, size, if (sun || sat) dayColorOf(d, p) else p.sub)
    }
}

// ---------- 全国の天気（アプリの NationalScreen と同じ） ----------

@Composable
private fun NationalPart(p: Palette, width: Dp, height: Dp) {
    val region = WidgetModel.region
    Column(GlanceModifier.fillMaxSize()) {
        val date = WidgetModel.nationalDates.getOrNull(WidgetModel.mapDay)
        // 見出しは左寄せで、地名の右に日付。地方の画面では、見出しを押すと全国の地図に戻る（アプリでは端末の戻る操作）
        Row(
            GlanceModifier.fillMaxWidth().height(HEADER_H).background(p.card).padding(horizontal = 12.dp)
                .let { if (region != null) it.clickable(actionRunCallback<BackToMapAction>()) else it },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T(region?.full ?: "全国の天気", p, 14.sp)
            Spacer(GlanceModifier.width(6.dp))
            val notice = WidgetModel.notice
            if (notice != null) {
                T(notice, p, 11.sp, p.sub, modifier = GlanceModifier.padding(top = 2.dp))
            } else if (date != null) {
                T(
                    if (p.simple) "${date.monthValue}/${date.dayOfMonth} ${weekdayLabel(date, true)}"
                    else "${date.monthValue}月${date.dayOfMonth}日(${weekdayLabel(date, false)})",
                    p, 11.sp, dayColorOf(date, p), modifier = GlanceModifier.padding(top = 2.dp),
                )
            }
        }
        Divider(p.border)
        Box(GlanceModifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.TopCenter) {
            val w = width - 12.dp
            val h = height - HEADER_H - 1.dp - 12.dp
            when {
                WidgetModel.national == null -> Message(WidgetModel.error ?: "全国の天気を取得しています", p)
                region == null -> JapanMap(p, w, h)
                else -> RegionMap(p, region, w, h)
            }
        }
    }
}

/**
 * 全国の地図：府県ごとに代表都市の天気と最高/最低気温。府県を押すとその地方を開く。
 * 地図は1枚の画像（MapImage）にし、その上に府県ごとの透明な押す枠を重ねる
 */
@Composable
private fun JapanMap(p: Palette, width: Dp, height: Dp) {
    val ctx = LocalContext.current
    val n = WidgetModel.national ?: return
    val (scale, cells) = MapImage.japanCells(WidgetModel.catalog.prefs.map { it.name }, width.value, height.value)
    val icon = MapImage.japan(ctx, p, width.value, height.value, WidgetModel.mapDay, n.byArea, n.fetchedAt)
    Box(GlanceModifier.size((MAP_W * scale).dp, (MAP_H * scale).dp)) {
        Image(ImageProvider(icon), contentDescription = "全国の天気", modifier = GlanceModifier.fillMaxSize())
        TapTargets(cells) { actionRunCallback<OpenRegionAction>(actionParametersOf(PREF_KEY to it)) }
    }
}

/** 地方を開いたとき：地方の中の全地域の代表都市のカードを、代表都市の位置に近いマスに並べる（画像と押す枠） */
@Composable
private fun RegionMap(p: Palette, region: Region, width: Dp, height: Dp) {
    val ctx = LocalContext.current
    val n = WidgetModel.national ?: return
    val (_, cells) = MapImage.regionCells(region, width.value, height.value)
    val icon = MapImage.region(ctx, p, region, width.value, height.value, WidgetModel.mapDay, n.byArea, n.fetchedAt)
    val h = cells.maxOfOrNull { it.y + it.h } ?: 0f
    Box(GlanceModifier.size(width, h.dp)) {
        Image(ImageProvider(icon), contentDescription = region.full, modifier = GlanceModifier.fillMaxSize())
        TapTargets(cells) { actionRunCallback<CityAction>(actionParametersOf(C10_KEY to it)) }
    }
}

/** 画像の上に重ねる透明な押す枠。Glance は1つの入れ物に10個までしか入らないので、10個ずつの入れ物に分ける */
@Composable
private fun TapTargets(cells: List<MapImage.Cell>, action: (String) -> Action) {
    Box(GlanceModifier.fillMaxSize()) {
        cells.chunked(10).forEach { chunk ->
            Box(GlanceModifier.fillMaxSize()) {
                chunk.forEach { cell ->
                    Box(GlanceModifier.padding(start = cell.x.dp, top = cell.y.dp)) {
                        Box(GlanceModifier.size(cell.w.dp, cell.h.dp).clickable(action(cell.key))) {}
                    }
                }
            }
        }
    }
}

// ---------- 下端のボタン（アプリの BottomBar と同じ） ----------

@Composable
private fun BottomBar(p: Palette) {
    Column(GlanceModifier.fillMaxWidth().height(BAR_H)) {
        Divider(p.border)
        Row(
            GlanceModifier.fillMaxSize().background(p.card).padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 設定ボタンはアプリを開く
            RoundButton(p, "settings", UiSpecs.Settings, actionStartActivity<MainActivity>())
            Spacer(GlanceModifier.width(6.dp))
            // 押したときに切り替わる先のアイコン：地点を表示中は北海道（全国へ）、全国を表示中はピン（地点へ）
            if (WidgetModel.nationalMode) RoundButton(p, "pin", UiSpecs.Pin, actionRunCallback<ToggleAction>())
            else RoundButton(p, "hokkaido", UiSpecs.Hokkaido, actionRunCallback<ToggleAction>())
            Spacer(GlanceModifier.defaultWeight())
            RoundButton(p, "prev", UiSpecs.Prev, actionRunCallback<PrevAction>(), WidgetModel.canPrev)
            Spacer(GlanceModifier.width(6.dp))
            RoundButton(p, "next", UiSpecs.Next, actionRunCallback<NextAction>(), WidgetModel.canNext)
            Spacer(GlanceModifier.width(20.dp))
            RoundButton(p, "refresh", UiSpecs.Refresh, actionRunCallback<RefreshAction>())
        }
    }
}

/** 丸いアイコンだけのボタン。押せないときはアイコンを薄くする */
@Composable
private fun RoundButton(p: Palette, name: String, spec: IconSpec, action: Action, enabled: Boolean = true) {
    val tint = if (enabled) p.onTonal else p.onTonal.copy(alpha = 0.35f)
    val line = if (p.buttonLine > 0.dp) p.buttonLine else 0.dp
    val outer = GlanceModifier.size(BUTTON).cornerRadius(BUTTON / 2)
        .background(if (line > 0.dp) (if (enabled) p.text else p.text.copy(alpha = 0.35f)) else p.tonal)
        .padding(line)
        .let { if (enabled) it.clickable(action) else it }
    Box(outer) {
        Box(GlanceModifier.fillMaxSize().cornerRadius(BUTTON / 2 - line).background(p.tonal), contentAlignment = Alignment.Center) {
            UiImage(name, spec, tint, BUTTON_ICON)
        }
    }
}
