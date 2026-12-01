package app.einkweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.einkweather.WeatherViewModel
import app.einkweather.model.Region

/**
 * 全国の地図の府県マスの位置 [列, 行, 幅, 高さ]。北海道・本州・四国・九州・沖縄の間を少し空けるため、
 * 島ごとに位置をずらす（offsetOf）。ウィジェットの全国の地図も同じ位置を使う
 */
internal val LAYOUT: Map<String, IntArray> = mapOf(
    "北海道" to intArrayOf(8, 0, 2, 2), "青森" to intArrayOf(9, 2), "秋田" to intArrayOf(8, 3), "岩手" to intArrayOf(9, 3),
    "山形" to intArrayOf(8, 4), "宮城" to intArrayOf(9, 4), "石川" to intArrayOf(6, 5), "富山" to intArrayOf(7, 5),
    "新潟" to intArrayOf(8, 5), "福島" to intArrayOf(9, 5), "福井" to intArrayOf(5, 6), "岐阜" to intArrayOf(6, 6),
    "長野" to intArrayOf(7, 6), "群馬" to intArrayOf(8, 6), "栃木" to intArrayOf(9, 6), "島根" to intArrayOf(1, 7),
    "鳥取" to intArrayOf(2, 7), "兵庫" to intArrayOf(3, 7), "京都" to intArrayOf(4, 7), "滋賀" to intArrayOf(5, 7),
    "愛知" to intArrayOf(6, 7), "山梨" to intArrayOf(7, 7), "埼玉" to intArrayOf(8, 7), "茨城" to intArrayOf(9, 7),
    "山口" to intArrayOf(0, 8), "広島" to intArrayOf(1, 8), "岡山" to intArrayOf(2, 8), "大阪" to intArrayOf(3, 8),
    "奈良" to intArrayOf(4, 8), "三重" to intArrayOf(5, 8), "静岡" to intArrayOf(6, 8), "神奈川" to intArrayOf(7, 8),
    "東京" to intArrayOf(8, 8), "千葉" to intArrayOf(9, 8), "和歌山" to intArrayOf(4, 9), "愛媛" to intArrayOf(2, 9),
    "香川" to intArrayOf(3, 9), "高知" to intArrayOf(2, 10), "徳島" to intArrayOf(3, 10), "佐賀" to intArrayOf(0, 9),
    "福岡" to intArrayOf(1, 9), "長崎" to intArrayOf(0, 10), "大分" to intArrayOf(1, 10), "熊本" to intArrayOf(0, 11),
    "宮崎" to intArrayOf(1, 11), "鹿児島" to intArrayOf(0, 12), "沖縄" to intArrayOf(0, 13),
)
private val SHIKOKU = setOf("愛媛", "香川", "高知", "徳島")
private val KYUSHU = setOf("佐賀", "福岡", "長崎", "大分", "熊本", "宮崎", "鹿児島")
internal fun offsetOf(n: String): Pair<Float, Float> = when {
    n == "北海道" -> 8f to 0f
    n == "沖縄" -> 0f to 30f
    n in SHIKOKU -> 6f to 20f
    n in KYUSHU -> 0f to 20f
    else -> 8f to 10f
}
internal const val SX = 31f
internal const val SY = 40f
internal const val TW = 28f
internal const val TH = 38f
internal const val MAP_W = 315f
internal const val MAP_H = 13 * SY + 30 + TH
internal val SHORT = mapOf("神奈川" to "神奈", "和歌山" to "和歌", "鹿児島" to "鹿児")

@Composable
fun NationalScreen(vm: WeatherViewModel, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier.fillMaxSize().background(p.bg)) {
        val date = vm.nationalDates.getOrNull(vm.mapDay)
        val title = when {
            vm.select -> "追加する地点を選ぶ"
            vm.region != null -> vm.region!!.full
            else -> "全国の天気"
        }
        // 見出しは地点の天気と同じく左寄せで、地名の右に日付
        Row(
            Modifier.fillMaxWidth().background(p.card).height(56.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = p.text, fontSize = 20.sp, maxLines = 1)
            if (date != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    if (p.simple) shortDate(date, true) else "${date.monthValue}月${date.dayOfMonth}日(${weekdayLabel(date, false)})",
                    color = dayColor(date), fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
        Box(Modifier.weight(1f).fillMaxWidth().padding(6.dp)) {
            when {
                vm.national == null -> Text(vm.error ?: "全国の天気を取得しています", color = p.sub, fontSize = 14.sp, modifier = Modifier.padding(10.dp))
                vm.region == null -> JapanMap(vm)
                else -> RegionMap(vm, vm.region!!)
            }
        }
    }
}

/** 全国の地図：府県ごとに、代表都市の天気と最高/最低気温 */
@Composable
private fun JapanMap(vm: WeatherViewModel) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val scale = min(maxWidth / MAP_W, maxHeight / MAP_H).value
        Box(Modifier.size((MAP_W * scale).dp, (MAP_H * scale).dp)) {
            vm.catalog.prefs.forEach { pref ->
                val l = LAYOUT[pref.name] ?: return@forEach
                val (ox, oy) = offsetOf(pref.name)
                val w = if (l.size > 2) l[2] else 1
                val h = if (l.size > 3) l[3] else 1
                val area = pref.areas.first()
                val ad = vm.national?.byArea?.get(area.c10)
                val code = ad?.codes?.getOrNull(vm.mapDay)
                val kind = vm.catalog.icons(code).first
                val big = w > 1
                val shape = RoundedCornerShape(4.dp)
                Column(
                    Modifier
                        .offset(((l[0] * SX + ox) * scale).dp, ((l[1] * SY + oy) * scale).dp)
                        .size(((TW + (w - 1) * SX) * scale).dp, ((TH + (h - 1) * SY) * scale).dp)
                        .clip(shape)
                        .background(tileColor(kind, p))
                        .border(1.dp, p.border, shape)
                        .clickable { vm.openRegionOf(pref) }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    val fs = if (big) 12.sp else (8f * scale).coerceIn(7f, 10f).sp
                    Text(SHORT[pref.name] ?: pref.name, color = p.text, fontSize = fs, maxLines = 1, lineHeight = fs, softWrap = false)
                    if (code != null) WxKindIcon(kind, if (big) (30 * scale).dp else (15 * scale).dp) else Text("－", color = p.mid, fontSize = fs)
                    HiLoText(ad?.hi?.getOrNull(vm.mapDay)?.toString(), ad?.lo?.getOrNull(vm.mapDay)?.toString(), fs)
                }
            }
        }
    }
}

/**
 * 地方のカードの文字の大きさ（sp）・行の間隔とアイコンの大きさ（dp）。
 * マスの高さに収まるよう、まず行の間隔を3dpから1dpに狭め、それでも足りなければ文字を最小0.65倍まで小さくする。
 * 九州（縦7マス）のようにマスが低い地方で、地名・アイコン・気温・降水確率がカードからはみ出さないようにするため
 */
data class RegionCardSizes(val citySp: Float, val hiLoSp: Float, val popSp: Float, val gap: Float, val icon: Float)

/** 地方のカードの文字の行の高さ（文字の大きさに対する倍率）。アプリでは行の高さにこの値を指定する */
internal const val REGION_LINE = 1.2f

internal fun regionCardSizes(rowH: Float, cardW: Float): RegionCardSizes {
    val pad = 4f
    val texts = (12f + 13f + 11f) * REGION_LINE
    val maxIcon = kotlin.math.min(40f, (cardW - 16f) / 1.4f).coerceAtLeast(12f)
    var gap = 3f
    var k = 1f
    var icon = rowH - pad - texts - gap * 3
    if (icon < 20f) {
        gap = 1f
        icon = rowH - pad - texts - gap * 3
    }
    if (icon < 16f) {
        k = ((rowH - pad - gap * 3 - 16f) / texts).coerceIn(0.65f, 1f)
        icon = rowH - pad - texts * k - gap * 3
    }
    return RegionCardSizes(12f * k, 13f * k, 11f * k, gap, icon.coerceIn(12f, maxIcon))
}

/**
 * 地方を開いたとき：地方の中の全地域の代表都市のカードを、代表都市の緯度経度に近いマスに並べる。
 * 天気・最高/最低・降水確率
 */
@Composable
private fun RegionMap(vm: WeatherViewModel, region: Region) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 6.dp
        val cardW: Dp = (maxWidth - gap * (region.cols - 1)) / region.cols
        val rowH: Dp = min(112.dp, (maxHeight - gap * (region.rows - 1)) / region.rows)
        val z = regionCardSizes(rowH.value, cardW.value)
        region.cards.forEach { card ->
            val a = card.area
            val ad = vm.national?.byArea?.get(a.c10)
            val code = ad?.codes?.getOrNull(vm.mapDay)
            val icons = vm.catalog.icons(code)
            val shape = RoundedCornerShape(p.cardRadius)
            val registered = vm.select && vm.registered.any { it.c10 == a.c10 }
            Column(
                Modifier
                    .offset((cardW + gap) * card.x, (rowH + gap) * card.y)
                    .size(cardW, rowH)
                    .clip(shape)
                    .background(tileColor(icons.first, p))
                    .border(if (registered) 2.dp else 1.dp, if (registered) p.accent else p.border, shape)
                    .clickable { vm.cityTapped(a) }
                    .padding(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(z.gap.dp, Alignment.CenterVertically),
            ) {
                Text(a.city, color = p.text, fontSize = z.citySp.sp, lineHeight = (z.citySp * REGION_LINE).sp, maxLines = 1, softWrap = false)
                Box(Modifier.height(z.icon.dp), contentAlignment = Alignment.Center) {
                    if (code != null) WxIcon(icons, z.icon.dp) else Text("－", color = p.mid, fontSize = z.citySp.sp)
                }
                HiLoText(
                    ad?.hi?.getOrNull(vm.mapDay)?.toString(), ad?.lo?.getOrNull(vm.mapDay)?.toString(),
                    z.hiLoSp.sp, lineHeight = (z.hiLoSp * REGION_LINE).sp,
                )
                Text(
                    ad?.pop?.getOrNull(vm.mapDay)?.let { "$it%" } ?: "－", color = p.sub,
                    fontSize = z.popSp.sp, lineHeight = (z.popSp * REGION_LINE).sp, maxLines = 1,
                )
            }
        }
    }
}
