package app.einkweather.model

import java.time.LocalDate
import java.time.LocalDateTime

/** 配色（カレンダーと同じ2種類） */
enum class AppTheme { COLOR, EINK }

/** アイコンと文字。SIMPLE は細い線のアイコンと縦長の文字を、色を付けず濃いグレーで表示する */
enum class AppStyle { STANDARD, SIMPLE }

/**
 * 天気アイコンの種類。
 * HEAVY_RAIN＝大雨、STORM_RAIN＝暴風雨、THUNDER＝雷、HEAVY_SNOW＝大雪、BLIZZARD＝暴風雪
 */
enum class WxKind { SUN, CLOUD, RAIN, SNOW, HEAVY_RAIN, STORM_RAIN, THUNDER, HEAVY_SNOW, BLIZZARD }

/**
 * 気象庁の地域（一次細分区域。神奈川県東部など）。
 * city は地域時系列予報の代表地点（東部なら横浜）、sid はその地点のアメダス番号
 */
data class Area(
    val c10: String,
    val shortName: String,
    val areaName: String,
    val city: String,
    val office: String,
    val sid: String,
)

/** 全国の地図の1マス分の府県。北海道・沖縄は複数の予報区の地域をまとめる */
data class Pref(
    val name: String,
    val full: String,
    val offices: List<String>,
    val areas: List<Area>,
)

/** 地方（東北・関東甲信など）。全国の地図でタップした府県の地方の、全地域のカードを並べる */
data class Region(
    val name: String,
    /** 画面の上に出す名前（東北地方など） */
    val full: String,
    val prefNames: List<String>,
    val cols: Int,
    val rows: Int,
    val cards: List<RegionCard>,
)

/** 地方の画面のカード1枚。x, y は cols × rows のマスの位置（代表都市の緯度経度に近いマスを割り当てたもの） */
data class RegionCard(val area: Area, val x: Int, val y: Int)

/** 表示する地点。登録・現在地ともに地域コードで持ち、名前は代表都市名 */
data class Loc(val c10: String, val name: String)

/** 3時間ごとの1枠。hourLabel は 24（その日の0時）, 3, 6 … 21 */
data class Slot(
    val time: LocalDateTime,
    val hourLabel: Int,
    val weather: String?,
    val temp: Int?,
    val pop: String?,
    /** 予想気温がなく、最高と最低の中間の値を入れたとき true */
    val estimated: Boolean,
)

data class DayForecast(
    val date: LocalDate,
    val code: Int?,
    val hi: Int?,
    val lo: Int?,
    /** その日の6時間ごとの降水確率の最大（明後日は週間予報の値） */
    val pop: String?,
    val slots: List<Slot>,
)

data class WeekDay(val date: LocalDate, val code: Int?, val hi: String, val lo: String, val pop: String)

/** 1地点分の天気。current は今日の大きな数字に使うアメダスの現在の気温 */
data class LocalWeather(
    val loc: Loc,
    val days: List<DayForecast>,
    val week: List<WeekDay>,
    val current: Double?,
    val reportTime: LocalDateTime?,
    val fetchedAt: LocalDateTime,
)

/** 全国の天気で使う、地域ごとの3日分の天気・気温・降水確率 */
data class AreaDays(val codes: List<Int?>, val hi: List<Int?>, val lo: List<Int?>, val pop: List<String?>)

data class NationalWeather(val byArea: Map<String, AreaDays>, val dates: List<LocalDate>, val reportTime: LocalDateTime?, val fetchedAt: LocalDateTime)
