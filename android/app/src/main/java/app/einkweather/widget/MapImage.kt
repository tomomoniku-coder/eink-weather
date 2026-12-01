package app.einkweather.widget

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.einkweather.data.WxIcons
import app.einkweather.model.AreaDays
import app.einkweather.model.Region
import app.einkweather.ui.LAYOUT
import app.einkweather.ui.MAP_H
import app.einkweather.ui.MAP_W
import app.einkweather.ui.Palette
import app.einkweather.ui.RegionCardSizes
import app.einkweather.ui.SHORT
import app.einkweather.ui.SX
import app.einkweather.ui.SY
import app.einkweather.ui.TH
import app.einkweather.ui.TW
import app.einkweather.ui.UiSpecs
import app.einkweather.ui.drawOn
import app.einkweather.ui.offsetOf
import app.einkweather.ui.regionCardSizes
import app.einkweather.ui.tileColor
import app.einkweather.ui.weatherSpec
import java.io.File
import kotlin.math.min

/**
 * ウィジェットの全国の地図と地方のカードは、部品の数が多くホーム画面のアプリが重くなるので、1枚の画像に描く。
 * 押す場所は、ウィジェット側で画像の上に透明な枠を重ねて受ける。
 * 画像はウィジェットに送れる大きさを超えるので、アプリのファイルに保存し、WidgetImageProvider からホーム画面のアプリに読ませる
 */
object MapImage {
    private const val AUTHORITY = "app.einkweather.widgetimages"

    private fun dir(context: Context) = File(context.cacheDir, "widget").apply { mkdirs() }

    /** 描いた画像を保存して、ウィジェットに渡す Icon を返す。同じ内容なら描き直さない */
    private fun saved(context: Context, key: String, w: Int, h: Int, draw: (Canvas) -> Unit): Icon {
        val name = "map_${Integer.toHexString(key.hashCode())}.png"
        val file = File(dir(context), name)
        if (!file.exists()) {
            val bmp = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            draw(Canvas(bmp))
            val tmp = File(dir(context), "$name.tmp")
            tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tmp.renameTo(file)
            bmp.recycle()
            // 古い画像は消す（新しいもの10枚だけ残す）
            dir(context).listFiles { f -> f.name.startsWith("map_") && f.name.endsWith(".png") }
                ?.sortedByDescending { it.lastModified() }?.drop(10)?.forEach { it.delete() }
        }
        return Icon.createWithContentUri(Uri.parse("content://$AUTHORITY/$name"))
    }

    private class Pens(context: Context, val p: Palette) {
        val density = context.resources.displayMetrics.density
        val sp = density * context.resources.configuration.fontScale
        private val face = Typeface.create(if (p.simple) "sans-serif-condensed" else "sans-serif", Typeface.NORMAL)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = density }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textAlign = Paint.Align.LEFT }

        fun textWidth(s: String, sizeSp: Float): Float { text.textSize = sizeSp * sp; return text.measureText(s) }

        /** 文字を cx を中心に、上端 top から書く。書いた高さを返す */
        fun centered(c: Canvas, s: String, cx: Float, top: Float, sizeSp: Float, color: Color): Float {
            text.textSize = sizeSp * sp
            text.color = color.toArgb()
            val fm = text.fontMetrics
            c.drawText(s, cx - text.measureText(s) / 2, top - fm.ascent, text)
            return fm.descent - fm.ascent
        }

        /** 「最高/最低」を色分けして、cx を中心に書く */
        fun hiLo(c: Canvas, hi: String?, lo: String?, cx: Float, top: Float, sizeSp: Float): Float {
            val parts = listOf((hi?.ifBlank { null } ?: "－") to p.hi, "/" to p.sub, (lo?.ifBlank { null } ?: "－") to p.lo)
            val total = parts.sumOf { textWidth(it.first, sizeSp).toDouble() }.toFloat()
            var x = cx - total / 2
            text.textSize = sizeSp * sp
            val fm = text.fontMetrics
            parts.forEach { (s, col) ->
                text.color = col.toArgb()
                c.drawText(s, x, top - fm.ascent, text)
                x += text.measureText(s)
            }
            return fm.descent - fm.ascent
        }

        fun lineHeight(sizeSp: Float): Float { text.textSize = sizeSp * sp; return text.fontMetrics.let { it.descent - it.ascent } }

        /** 角の丸い枠（アプリのカードと同じ、塗りと1dpの枠線） */
        fun tile(c: Canvas, r: RectF, radius: Float, color: Color) {
            fill.color = color.toArgb()
            c.drawRoundRect(r, radius, radius, fill)
            line.color = p.border.toArgb()
            val half = line.strokeWidth / 2
            c.drawRoundRect(RectF(r.left + half, r.top + half, r.right - half, r.bottom - half), radius, radius, line)
        }

        /** 天気コードのアイコン。2つの天気は矢印（のち）か斜線（時々・一時）でつなぐ（アプリの WxIcon と同じ比率） */
        fun wx(c: Canvas, icons: WxIcons, cx: Float, top: Float, size: Float) {
            val second = icons.second
            if (second == null) {
                weatherSpec(icons.first, p).drawOn(c, cx - size / 2, top, size)
                return
            }
            val small = size * 0.7f
            val joint = (size / density * 0.22f).coerceAtLeast(8f) * density
            val gap = density
            val total = small * 2 + joint + gap * 2
            var x = cx - total / 2
            weatherSpec(icons.first, p).drawOn(c, x, top + (size - small) / 2, small)
            x += small + gap
            (if (icons.later) UiSpecs.Later else UiSpecs.Sometimes).drawOn(c, x, top + (size - joint) / 2, joint, p.text)
            x += joint + gap
            weatherSpec(second, p).drawOn(c, x, top + (size - small) / 2, small)
        }
    }

    /** 府県マスの位置と大きさ（dp）。ウィジェットの押す枠と画像の両方で使う */
    data class Cell(val key: String, val x: Float, val y: Float, val w: Float, val h: Float)

    fun japanCells(prefNames: List<String>, widthDp: Float, heightDp: Float): Pair<Float, List<Cell>> {
        val scale = min(widthDp / MAP_W, heightDp / MAP_H)
        return scale to prefNames.mapNotNull { name ->
            val l = LAYOUT[name] ?: return@mapNotNull null
            val (ox, oy) = offsetOf(name)
            val cw = if (l.size > 2) l[2] else 1
            val ch = if (l.size > 3) l[3] else 1
            Cell(name, (l[0] * SX + ox) * scale, (l[1] * SY + oy) * scale, (TW + (cw - 1) * SX) * scale, (TH + (ch - 1) * SY) * scale)
        }
    }

    /** 全国の地図：府県ごとに、代表都市の天気と最高/最低気温（アプリの JapanMap と同じ） */
    fun japan(context: Context, p: Palette, widthDp: Float, heightDp: Float, day: Int, data: Map<String, AreaDays>, version: Any?): Icon {
        val catalog = WidgetModel.catalog
        val (scale, cells) = japanCells(catalog.prefs.map { it.name }, widthDp, heightDp)
        val pens = Pens(context, p)
        val d = pens.density
        val w = (MAP_W * scale * d).toInt()
        val h = (MAP_H * scale * d).toInt()
        val key = "japan:${p.hashCode()}:$w:$h:$day:$version:${pens.sp}"
        return saved(context, key, w, h) { c ->
            cells.forEach { cell ->
                val pref = catalog.prefs.first { it.name == cell.key }
                val ad = data[pref.areas.first().c10]
                val code = ad?.codes?.getOrNull(day)
                val icons = catalog.icons(code)
                val big = cell.w > TW * scale * 1.5f
                val fs = if (big) 12f else (8f * scale).coerceIn(7f, 10f)
                val r = RectF(cell.x * d, cell.y * d, (cell.x + cell.w) * d, (cell.y + cell.h) * d)
                pens.tile(c, r, 4 * d, tileColor(icons.first, p))
                val cx = r.centerX()
                val top = r.top + 2 * d
                val bottom = r.bottom - 2 * d
                pens.centered(c, SHORT[pref.name] ?: pref.name, cx, top, fs, p.text)
                val lh = pens.lineHeight(fs)
                val iconSize = (if (big) 30 * scale else 15 * scale) * d
                val midTop = (top + lh + bottom - lh) / 2 - iconSize / 2
                if (code != null) weatherSpec(icons.first, p).drawOn(c, cx - iconSize / 2, midTop, iconSize)
                else pens.centered(c, "－", cx, (top + bottom) / 2 - lh / 2, fs, p.mid)
                pens.hiLo(c, ad?.hi?.getOrNull(day)?.toString(), ad?.lo?.getOrNull(day)?.toString(), cx, bottom - lh, fs)
            }
        }
    }

    /** 地方のカードの位置と大きさ（dp）と、文字・間隔・アイコンの大きさ（アプリの RegionMap と同じ計算） */
    fun regionCells(region: Region, widthDp: Float, heightDp: Float): Pair<RegionCardSizes, List<Cell>> {
        val gap = 6f
        val cardW = (widthDp - gap * (region.cols - 1)) / region.cols
        val rowH = min(112f, (heightDp - gap * (region.rows - 1)) / region.rows)
        return regionCardSizes(rowH, cardW) to region.cards.map { Cell(it.area.c10, (cardW + gap) * it.x, (rowH + gap) * it.y, cardW, rowH) }
    }

    /** 地方のカード：代表都市の天気・最高/最低・降水確率（アプリの RegionMap と同じ） */
    fun region(context: Context, p: Palette, region: Region, widthDp: Float, heightDp: Float, day: Int, data: Map<String, AreaDays>, version: Any?): Icon {
        val catalog = WidgetModel.catalog
        val (z, cells) = regionCells(region, widthDp, heightDp)
        val pens = Pens(context, p)
        val d = pens.density
        val w = (widthDp * d).toInt()
        val h = ((cells.maxOfOrNull { it.y + it.h } ?: 1f) * d).toInt()
        val key = "region:${region.name}:${p.hashCode()}:$w:$h:$day:$version:${pens.sp}"
        return saved(context, key, w, h) { c ->
            cells.forEach { cell ->
                val ad = data[cell.key]
                val code = ad?.codes?.getOrNull(day)
                val icons = catalog.icons(code)
                val area = catalog.areaByCode.getValue(cell.key)
                val r = RectF(cell.x * d, cell.y * d, (cell.x + cell.w) * d, (cell.y + cell.h) * d)
                pens.tile(c, r, p.cardRadius.value * d, tileColor(icons.first, p))
                val iconPx = z.icon * d
                val gap = z.gap * d
                val block = pens.lineHeight(z.citySp) + gap + iconPx + gap + pens.lineHeight(z.hiLoSp) + gap + pens.lineHeight(z.popSp)
                var y = r.centerY() - block / 2
                val cx = r.centerX()
                y += pens.centered(c, area.city, cx, y, z.citySp, p.text) + gap
                if (code != null) pens.wx(c, icons, cx, y, iconPx)
                else pens.centered(c, "－", cx, y + iconPx / 2 - pens.lineHeight(z.citySp) / 2, z.citySp, p.mid)
                y += iconPx + gap
                y += pens.hiLo(c, ad?.hi?.getOrNull(day)?.toString(), ad?.lo?.getOrNull(day)?.toString(), cx, y, z.hiLoSp) + gap
                pens.centered(c, ad?.pop?.getOrNull(day)?.let { "$it%" } ?: "－", cx, y, z.popSp, p.sub)
            }
        }
    }
}

/**
 * ウィジェットの地図の画像を、ホーム画面のアプリに読ませるための入り口。
 * アプリのキャッシュの widget フォルダにある map_*.png だけを読み取り専用で返す（天気の画像のほかは出さない）
 */
class WidgetImageProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (mode != "r") throw SecurityException("read only")
        val name = uri.lastPathSegment ?: return null
        if (!Regex("map_[0-9a-f-]+\\.png").matches(name)) return null
        val file = File(File(context!!.cacheDir, "widget"), name)
        if (!file.exists()) return null
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/png"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?) = 0
}
