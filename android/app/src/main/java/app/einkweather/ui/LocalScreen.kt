package app.einkweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.einkweather.WeatherViewModel
import app.einkweather.data.roundHalfUp
import app.einkweather.data.vpfdKind
import app.einkweather.model.DayForecast
import app.einkweather.model.LocalWeather
import app.einkweather.model.WeekDay

/** 3時間ごとの欄の気温と降水確率の文字の大きさ（ウィジェットも同じ） */
internal val SLOT_SP = 11.sp

/** 登録地点の天気（B案）：今日・明日・明後日のカードと、一番下に週間天気 */
@Composable
fun LocalScreen(vm: WeatherViewModel, modifier: Modifier) {
    val p = LocalPalette.current
    val loc = vm.currentLoc
    Column(modifier.fillMaxSize().background(p.bg)) {
        LocalHeader(vm)
        Column(Modifier.weight(1f).fillMaxWidth().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val w = loc?.let { vm.weather[it.c10] }
            when {
                loc == null -> Message(
                    if (vm.gpsAllowed) "現在地を調べています。設定の「地点を追加」から地点を登録することもできます。"
                    else "設定の「地点を追加」から地点を登録するか、設定で現在地の利用を許可してください。",
                )
                w == null -> Message(vm.error ?: "天気を取得しています")
                else -> {
                    w.days.forEachIndexed { i, d -> DayCard(vm, d, i == 0, w) }
                    WeekStrip(vm, w.week)
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    val p = LocalPalette.current
    Text(text, color = p.sub, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.padding(16.dp))
}

/** 上の帯：左に代表都市名と府県・地域名を横に並べ、右に何番目の地点か */
@Composable
private fun LocalHeader(vm: WeatherViewModel) {
    val p = LocalPalette.current
    val loc = vm.currentLoc
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(p.card).height(56.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loc != null) {
                if (vm.isGpsShown) {
                    UiIcon(UiIcons.Pin, 18.dp, p.text)
                    Spacer(Modifier.width(4.dp))
                }
                Text(loc.name, color = p.text, fontSize = 20.sp, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                val area = vm.catalog.areaByCode[loc.c10]
                val pref = vm.catalog.prefByArea[loc.c10]
                Text(
                    "${pref?.full ?: ""} ${area?.areaName ?: ""}",
                    color = p.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(top = 4.dp),
                )
                if (vm.temp == null) Text("${vm.idx + 1} / ${vm.locList.size}", color = p.sub, fontSize = 12.sp)
            } else {
                Text("地点が未登録です", color = p.text, fontSize = 20.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
    }
}

/**
 * 1日分のカード。左上に日付、中央に天気アイコン・大きな気温・気温の幅と降水確率、
 * 下に0時〜21時の3時間ごとの天気・気温・降水確率を並べる（時刻は今日だけ）。
 * 大きな気温は、今日は現在の気温（アメダス）、明日・明後日は最高気温
 */
@Composable
private fun DayCard(vm: WeatherViewModel, d: DayForecast, today: Boolean, w: LocalWeather) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(p.cardRadius)
    val big = if (today && w.current != null) roundHalfUp(w.current) else d.hi
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.card)
            .border(1.dp, p.border, shape)
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
    ) {
        // 日付は大きく、曜日は小さく
        Text(
            buildAnnotatedString {
                append("${d.date.monthValue}/${d.date.dayOfMonth} ")
                withStyle(SpanStyle(fontSize = if (p.simple) 14.sp else 13.sp)) { append(weekdayLabel(d.date, p.simple)) }
            },
            color = dayColor(d.date), fontSize = if (p.simple) 21.sp else 19.sp,
            fontFamily = p.font, modifier = Modifier.padding(start = 2.dp),
        )
        // アイコン・大きな気温・気温の幅と降水確率は、幅を決めた枠に入れ、アイコンの種類で位置が変わらないようにする。
        // 高さは74dp（64dpのアイコンが入り、3日分のカードの下に週間天気まで画面に収まる高さ）
        Row(
            Modifier.fillMaxWidth().height(74.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(112.dp), contentAlignment = Alignment.Center) { WxIcon(vm.catalog.icons(d.code), 64.dp) }
            Box(Modifier.width(88.dp), contentAlignment = Alignment.Center) {
                Text("${big ?: "－"}°", color = p.text, fontSize = 38.sp, fontFamily = p.fontLight, maxLines = 1)
            }
            Column(Modifier.width(96.dp).padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UiIcon(UiIcons.Thermo, 14.dp, p.text)
                    Spacer(Modifier.width(4.dp))
                    Text("${d.lo ?: "－"}°~${d.hi ?: "－"}°", color = p.text, fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UiIcon(UiIcons.Drop, 14.dp, p.text)
                    Spacer(Modifier.width(4.dp))
                    Text(d.pop?.let { "$it%" } ?: "－", color = p.text, fontSize = 13.sp)
                }
            }
        }
        Divider()
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            d.slots.forEach { s ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    // 何時の天気か（今日のカードだけ）。hourLabel の 24（その日の0時）は「0時」と書く。
                    // 明日・明後日は時刻を出さず、その分の高さで一番下の週間天気が画面に収まるようにする
                    if (today) Text("${s.hourLabel % 24}時", color = p.sub, fontSize = 10.sp, maxLines = 1)
                    Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                        val k = vpfdKind(s.weather)
                        if (k != null) WxKindIcon(k, 18.dp) else Text("－", color = p.mid, fontSize = 11.sp)
                    }
                    // 気温と降水確率は同じ大きさ（11sp。2行の高さが前の13spと9spの合計とほぼ同じで、週間天気まで画面に収まる）
                    Text(s.temp?.let { "$it°" } ?: "－", color = if (s.estimated) p.mid else p.text, fontSize = SLOT_SP)
                    Text(s.pop?.let { "$it%" } ?: "－", color = p.sub, fontSize = SLOT_SP)
                }
            }
        }
    }
}

/** 週間天気を横1行で。1日ごとに日付（シンプルは曜日だけ）、アイコン、最高/最低、降水確率を縦に並べる */
@Composable
private fun WeekStrip(vm: WeatherViewModel, week: List<WeekDay>) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(p.cardRadius)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(shape).background(p.card).border(1.dp, p.border, shape)) {
        week.take(7).forEachIndexed { i, x ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(p.rule))
            Column(
                Modifier.weight(1f).padding(top = 6.dp, bottom = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (p.simple) {
                    WeekdayBox(x.date, 12.sp)
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${x.date.dayOfMonth}", color = dayColor(x.date), fontSize = 13.sp)
                        WeekdayBox(x.date, 9.sp)
                    }
                }
                Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) { WxIcon(vm.catalog.icons(x.code), 22.dp) }
                HiLoText(x.hi, x.lo, 12.sp)
                Text(x.pop.ifBlank { "－" }.let { if (it == "－") it else "$it%" }, color = p.sub, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
