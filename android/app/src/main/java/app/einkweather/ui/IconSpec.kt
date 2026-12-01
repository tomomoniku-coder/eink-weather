package app.einkweather.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import app.einkweather.model.WxKind

/**
 * アイコンの形の定義。アプリ（Compose の ImageVector）とウィジェット（Bitmap）の両方をここから描く。
 * 線と塗りの色・太さを持つパスと、パスをまとめて動かすグループだけでできている
 */
sealed interface IconOp

/** SVG と同じ書き方のパス。透明の色は描かない */
data class PathOp(val d: String, val fill: Color?, val stroke: Color?, val width: Float) : IconOp

/** 原点を基準に scale 倍し、(pivotX, pivotY) を中心に rotate 度回し、(tx, ty) だけ動かす */
data class GroupOp(val tx: Float, val ty: Float, val rotate: Float, val pivotX: Float, val pivotY: Float, val scale: Float, val ops: List<IconOp>) : IconOp

class IconSpec(val viewport: Float, val ops: List<IconOp>)

class SpecBuilder(private val viewport: Float) {
    val ops = mutableListOf<IconOp>()

    fun path(d: String, fill: Color? = null, stroke: Color? = null, width: Float = 2f) {
        ops += PathOp(d, fill?.takeIf { it.alpha > 0f }, stroke?.takeIf { it.alpha > 0f }, width)
    }

    /** 線の太さも scale 倍になるので、呼ぶ側で太さを scale で割っておく */
    fun placed(tx: Float, ty: Float, rotate: Float, scale: Float, block: SpecBuilder.() -> Unit) {
        ops += GroupOp(tx, ty, rotate, viewport / 2, viewport / 2, scale, SpecBuilder(viewport).apply(block).ops)
    }
}

fun spec(viewport: Float, block: SpecBuilder.() -> Unit) = IconSpec(viewport, SpecBuilder(viewport).apply(block).ops)

fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r},$cy A$r,$r 0 1,0 ${cx + r},$cy A$r,$r 0 1,0 ${cx - r},$cy Z"

// ---------- 画面の操作に使う線のアイコン（24×24。E-inkカレンダーと同じ形） ----------

private fun ui(vararg ds: String, width: Float = 2f) = spec(24f) { ds.forEach { path(it, stroke = Color.Black, width = width) } }

object UiSpecs {
    val Refresh = ui("M20,12 A8,8 0 1,1 17.7,6.3 M20,4 L20,9 L15,9")
    val Prev = ui("M15,5 L8,12 L15,19")
    val Next = ui("M9,5 L16,12 L9,19")
    val Settings = ui(
        "M9.86,2.74 L14.14,2.74 L14.05,5.31 L15.29,5.82 L17.03,3.94 L20.06,6.97 L18.18,8.71 L18.69,9.95 L21.26,9.86 L21.26,14.14 L18.69,14.05 L18.18,15.29 L20.06,17.03 L17.03,20.06 L15.29,18.18 L14.05,18.69 L14.14,21.26 L9.86,21.26 L9.95,18.69 L8.71,18.18 L6.97,20.06 L3.94,17.03 L5.82,15.29 L5.31,14.05 L2.74,14.14 L2.74,9.86 L5.31,9.95 L5.82,8.71 L3.94,6.97 L6.97,3.94 L8.71,5.82 L9.95,5.31 Z M15,12 A3,3 0 1,1 9,12 A3,3 0 1,1 15,12 Z",
        width = 1.6f,
    )
    val Close = ui("M6,6 L18,18 M18,6 L6,18")
    val Trash = ui("M4,7 H20 M9,7 V4.5 H15 V7 M6,7 L7,20 H17 L18,7 M10,11 V16.5 M14,11 V16.5")
    val Plus = ui("M12,5 V19 M5,12 H19", width = 2.2f)
    val Pin = ui("M12,21 C12,21 5,14.6 5,9.8 A7,7 0 0 1 19,9.8 C19,14.6 12,21 12,21 Z", circle(12f, 9.8f, 2.6f))
    val Thermo = ui("M10,13.6 V5 A2,2 0 0 1 14,5 V13.6 A4,4 0 1 1 10,13.6 Z")
    val Drop = ui("M12,3.5 C12,3.5 6.5,10 6.5,14.2 A5.5,5.5 0 0 0 17.5,14.2 C17.5,10 12,3.5 12,3.5 Z")

    /**
     * 全国の天気に切り替えるボタンの北海道（輪郭だけの線）。指定された見本の画像と同じ9つの角を直線でつないだ形。
     * 22dp で知床と根室が潰れないよう、右端の2つの先を見本より上下と内側に広げている
     */
    val Hokkaido = ui(
        "M1.4,11.89 L11.4,3.71 L17.8,8.9 L22.7,5.6 L22.7,18.6 L17.8,14.5 L11.4,20.29 L5.99,15.92 L2.25,20.29 Z",
        width = 1.8f,
    )

    /** 2つの天気のつなぎ：「のち」は矢印、「時々・一時」は斜線 */
    val Later = ui("M2,12 H18 M12,6 L18,12 L12,18", width = 3f)
    val Sometimes = ui("M16,3 L8,21", width = 3f)
}

// ---------- 天気のアイコン（40×40） ----------

private const val CLOUD = "M11,29 H30 A6.5,6.5 0 0 0 30.6,16 A9,9 0 0 0 13.3,17.4 A6,6 0 0 0 11,29 Z"
private const val RAYS = "M20,3 L20,8 M20,32 L20,37 M3,20 L8,20 M32,20 L37,20 M8,8 L11.5,11.5 M28.5,28.5 L32,32 M8,32 L11.5,28.5 M28.5,11.5 L32,8"
private const val THIN_RAYS = "M20,5 V9 M20,31 V35 M5,20 H9 M31,20 H35 M9.4,9.4 L12.2,12.2 M27.8,27.8 L30.6,30.6 M9.4,30.6 L12.2,27.8 M27.8,12.2 L30.6,9.4"
private const val UMBRELLA_CANOPY = "M6,21 A14,13 0 0 1 34,21 Q30.5,17.5 27,21 Q23.5,17.5 20,21 Q16.5,17.5 13,21 Q9.5,17.5 6,21 Z"
private const val UMBRELLA_HANDLE = "M20,21 V31.5 A3,3 0 0 1 14,31.5 M20,8 V6"

/** 雪だるまの輪郭。頭（中心 20,14・半径6.3）と胴（中心 20,26.5・半径8.5）の円を、つなぎ目の線なしで1本につなぐ */
private const val SNOWMAN = "M16.1,18.95 A6.3,6.3 0 1,1 23.9,18.95 A8.5,8.5 0 1,1 16.1,18.95 Z"
/** 雪だるまの周りの雪の粒（輪の中心） */
private val SNOW_FLAKES = listOf(11f to 5.5f, 21.5f to 3.2f, 30.5f to 5f, 7.5f to 13.5f, 7f to 22f, 32.5f to 17f)

/** 大雨の雨の線（傘の上に4本、左右に1本ずつ） */
private const val RAIN_STREAKS = "M10,3 L8,10 M17,2 L15,9 M24,2 L22,9 M31,3 L29,10 M5,16 L3,23 M37,16 L35,23"
/** 暴風雨・暴風雪の風の線（左下に2本。上の線の端は上に、下の線の端は下に巻く） */
private const val WIND = "M3,27.5 H12.5 A3.2,3.2 0 1,0 9.3,24.3 M3,33.5 H21 A2.6,2.6 0 1,1 18.4,36.1"
/** 雷の稲妻。上の端を雲の中まで伸ばし、雲の手前に描く */
private const val BOLT = "M22.5,15 L12.5,29 H19.5 L16,39 L28.5,23.5 H21.5 L25.5,15 Z"
/** 大雪で、小さくした雪だるまの上と左右に置く雪の粒（14個） */
private val HEAVY_FLAKES = listOf(
    5f to 4f, 13f to 2.5f, 21f to 3.5f, 29f to 2.5f, 36f to 5f, 9f to 9.5f, 17f to 8.5f,
    25f to 9f, 32.5f to 11f, 5f to 15.5f, 12.5f to 14.5f, 28f to 15.5f, 35f to 19f, 6f to 23f,
)

/** 雪は、どの表示でも雪だるまと輪の形の雪の粒で描く。目は描かない */
private fun SpecBuilder.snowman(color: Color, width: Float, flakeWidth: Float) {
    path(SNOWMAN, stroke = color, width = width)
    SNOW_FLAKES.forEach { (x, y) -> path(circle(x, y, 1.9f), stroke = color, width = flakeWidth) }
}

private fun SpecBuilder.umbrella(p: Palette, width: Float) {
    path(UMBRELLA_CANOPY, fill = p.umbrellaFill, stroke = p.rain, width = width)
    path(UMBRELLA_HANDLE, stroke = p.rain, width = width)
}

fun weatherSpec(kind: WxKind, p: Palette): IconSpec = spec(40f) {
    // シンプルは細い線だけ（色の面は Palette で透明になる）。雨は傘、雪は雪だるまで、標準も同じ形
    val w = if (p.simple) 2.2f else 2f
    val fw = if (p.simple) 1.8f else 1.6f
    when (kind) {
        WxKind.SUN -> if (p.simple) {
            path(circle(20f, 20f, 6.5f), stroke = p.sunLine, width = w)
            path(THIN_RAYS, stroke = p.sunLine, width = w)
        } else {
            path(circle(20f, 20f, 8f), fill = p.sunFill, stroke = p.sunLine, width = w)
            path(RAYS, stroke = p.sunLine, width = w)
        }
        WxKind.CLOUD -> path(CLOUD, fill = p.cloudFill, stroke = p.cloudLine, width = w)
        WxKind.RAIN -> umbrella(p, w)
        WxKind.SNOW -> snowman(p.snow, w, fw)
        WxKind.HEAVY_RAIN -> {
            path(RAIN_STREAKS, stroke = p.rain, width = w)
            placed(4.8f, 10.5f, 0f, 0.76f) { umbrella(p, w / 0.76f) }
        }
        WxKind.STORM_RAIN -> {
            placed(15f, -4f, -25f, 0.74f) { umbrella(p, w / 0.74f) }
            path(WIND, stroke = p.cloudLine, width = w)
        }
        WxKind.THUNDER -> {
            placed(0f, -6f, 0f, 1f) { path(CLOUD, fill = p.cloudFill, stroke = p.cloudLine, width = w) }
            // 太陽に色がない表示では、稲妻の中を背景色で塗って後ろの雲の線を隠す
            path(BOLT, fill = if (p.sunFill.alpha == 0f) p.card else p.sunFill, stroke = p.sunLine, width = w)
        }
        WxKind.HEAVY_SNOW -> {
            placed(4.4f, 11f, 0f, 0.78f) { path(SNOWMAN, stroke = p.snow, width = w / 0.78f) }
            HEAVY_FLAKES.forEach { (x, y) -> path(circle(x, y, 1.6f), stroke = p.snow, width = fw) }
        }
        WxKind.BLIZZARD -> {
            placed(16f, 0f, -20f, 0.64f) { snowman(p.snow, w / 0.64f, fw / 0.64f) }
            path(WIND, stroke = p.cloudLine, width = w)
        }
    }
}

// ---------- アプリ用：ImageVector にする ----------

fun IconSpec.toImageVector(): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = viewport, viewportHeight = viewport)
        .apply { ops.forEach { addOp(it) } }
        .build()

/**
 * 透明の色は塗りも線も描かない（SpecBuilder.path で外してある）。
 * Compose は1色だけのアイコンをその色でまとめて塗るが、色の比較で透明度を見ないため、
 * 透明（0,0,0,0）と黒が混ざるとアイコン全体が透明で塗られて消える（E-inkの標準の晴れで起きた）
 */
private fun ImageVector.Builder.addOp(op: IconOp) {
    when (op) {
        is PathOp -> addPath(
            pathData = addPathNodes(op.d),
            fill = op.fill?.let { SolidColor(it) },
            stroke = op.stroke?.let { SolidColor(it) },
            strokeLineWidth = op.width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        is GroupOp -> group(translationX = op.tx, translationY = op.ty) {
            group(rotate = op.rotate, pivotX = op.pivotX, pivotY = op.pivotY) {
                group(scaleX = op.scale, scaleY = op.scale) { op.ops.forEach { addOp(it) } }
            }
        }
    }
}

// ---------- ウィジェット用：Bitmap にする ----------

/** px 四方の Bitmap に描く。tint を渡すと、すべての線と塗りをその色にする（操作のアイコン用） */
fun IconSpec.toBitmap(px: Int, tint: Color? = null): Bitmap {
    val bmp = Bitmap.createBitmap(px.coerceAtLeast(1), px.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    drawOn(Canvas(bmp), 0f, 0f, px.toFloat(), tint)
    return bmp
}

/** Canvas の (left, top) から size 四方に描く */
fun IconSpec.drawOn(c: Canvas, left: Float, top: Float, size: Float, tint: Color? = null) {
    c.save()
    c.translate(left, top)
    c.scale(size / viewport, size / viewport)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    fun draw(op: IconOp) {
        when (op) {
            is PathOp -> {
                val path = PathParser.createPathFromPathData(op.d)
                op.fill?.let {
                    paint.style = Paint.Style.FILL
                    paint.color = (tint ?: it).toArgb()
                    c.drawPath(path, paint)
                }
                op.stroke?.let {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = op.width
                    paint.color = (tint ?: it).toArgb()
                    c.drawPath(path, paint)
                }
            }
            is GroupOp -> {
                c.save()
                c.translate(op.tx, op.ty)
                c.rotate(op.rotate, op.pivotX, op.pivotY)
                c.scale(op.scale, op.scale)
                op.ops.forEach { draw(it) }
                c.restore()
            }
        }
    }
    ops.forEach { draw(it) }
    c.restore()
}
