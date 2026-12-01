package app.einkweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.einkweather.model.WxKind
import java.time.DayOfWeek
import java.time.LocalDate

/** 丸いアイコンだけのボタン（E-inkカレンダーの RoundIconButton と同じ） */
@Composable
fun RoundIconButton(icon: ImageVector, description: String, size: Dp = 44.dp, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(p.tonal)
            .then(if (p.buttonLine > 0.dp) Modifier.border(p.buttonLine, p.text, CircleShape) else Modifier)
            .clickable(enabled = enabled, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        UiIcon(icon, size * 0.5f)
    }
}

/** 横長の文字のボタン */
@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(p.tonal)
            .then(if (p.buttonLine > 0.dp) Modifier.border(p.buttonLine, p.text, shape) else Modifier)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        if (icon != null) {
            UiIcon(icon, 18.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = p.onTonal, fontSize = 14.sp)
    }
}

/** 画面の下に固定するボタンの帯 */
@Composable
fun BottomBar(content: @Composable RowScope.() -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
        Row(
            Modifier.fillMaxWidth().background(p.card).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
fun RowScope.Gap(width: Dp = 8.dp) = Spacer(Modifier.width(width))

/** 角の丸い入れ物（設定の選択肢・登録地点の一覧） */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(p.panelRadius)
    Column(modifier.fillMaxWidth().clip(shape).background(p.card).border(1.dp, p.border, shape), content = content)
}

@Composable
fun Divider() {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.rule))
}

// ---------- 日付・気温の文字 ----------

private val WD_JA = mapOf(
    DayOfWeek.MONDAY to "月", DayOfWeek.TUESDAY to "火", DayOfWeek.WEDNESDAY to "水", DayOfWeek.THURSDAY to "木",
    DayOfWeek.FRIDAY to "金", DayOfWeek.SATURDAY to "土", DayOfWeek.SUNDAY to "日",
)
private val WD_EN = mapOf(
    DayOfWeek.MONDAY to "MON", DayOfWeek.TUESDAY to "TUE", DayOfWeek.WEDNESDAY to "WED", DayOfWeek.THURSDAY to "THU",
    DayOfWeek.FRIDAY to "FRI", DayOfWeek.SATURDAY to "SAT", DayOfWeek.SUNDAY to "SUN",
)

/** 曜日。シンプルのときは英字（SAT など） */
fun weekdayLabel(d: LocalDate, simple: Boolean): String = if (simple) WD_EN.getValue(d.dayOfWeek) else WD_JA.getValue(d.dayOfWeek)

/** 「11/28 SAT」（標準では「11/28 土」） */
fun shortDate(d: LocalDate, simple: Boolean): String = "${d.monthValue}/${d.dayOfMonth} ${weekdayLabel(d, simple)}"

/** 土曜は青、日曜は赤（E-ink・シンプルでは文字の色のまま） */
@Composable
fun dayColor(d: LocalDate): Color = dayColorOf(d, LocalPalette.current)

fun dayColorOf(d: LocalDate, p: Palette): Color = when (d.dayOfWeek) {
    DayOfWeek.SATURDAY -> p.saturday
    DayOfWeek.SUNDAY -> p.sunday
    else -> p.text
}

/** 「最高/最低」を色分けして並べる */
@Composable
fun HiLoText(hi: String?, lo: String?, fontSize: TextUnit, lineHeight: TextUnit = TextUnit.Unspecified) {
    val p = LocalPalette.current
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = p.hi)) { append(hi?.ifBlank { null } ?: "－") }
            withStyle(SpanStyle(color = p.sub)) { append("/") }
            withStyle(SpanStyle(color = p.lo)) { append(lo?.ifBlank { null } ?: "－") }
        },
        fontSize = fontSize,
        lineHeight = lineHeight,
        maxLines = 1,
        softWrap = false,
    )
}

fun tileColor(kind: WxKind, p: Palette): Color = when (kind) {
    WxKind.SUN -> p.tileSun
    WxKind.CLOUD -> p.tileCloud
    WxKind.RAIN, WxKind.HEAVY_RAIN, WxKind.STORM_RAIN, WxKind.THUNDER -> p.tileRain
    WxKind.SNOW, WxKind.HEAVY_SNOW, WxKind.BLIZZARD -> p.tileSnow
}

/** E-ink版の曜日：日曜は黒地に白抜き、土曜は枠で囲む（カレンダーと同じ） */
@Composable
fun WeekdayBox(d: LocalDate, fontSize: TextUnit) {
    val p = LocalPalette.current
    val label = weekdayLabel(d, p.simple)
    val box = RoundedCornerShape(2.dp)
    val sun = d.dayOfWeek == DayOfWeek.SUNDAY
    val sat = d.dayOfWeek == DayOfWeek.SATURDAY
    when {
        p.eink && sun -> Text(label, color = p.card, fontSize = fontSize, modifier = Modifier.clip(box).background(p.text).padding(horizontal = 2.dp))
        p.eink && sat -> Text(label, color = p.text, fontSize = fontSize, modifier = Modifier.border(1.dp, p.text, box).padding(horizontal = 2.dp))
        else -> Text(label, color = if (sun || sat) dayColor(d) else p.sub, fontSize = fontSize)
    }
}
