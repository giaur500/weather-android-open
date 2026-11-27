package emsoft.weather.core.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.createBitmap

/**
 * Rysuje czerwoną pinezkę lokalizacji (łezka z subtelnym białym obrysem i ciemniejszym środkiem,
 * zgodnie z makietami kafelka podglądu i pełnoekranowej mapy „Opady”).
 */
internal object MapPinBitmap {
    private const val FILL_COLOR = 0xFFE53935.toInt()
    private const val INNER_DOT_COLOR = 0xFF8E1B1B.toInt()
    private const val SHADOW_COLOR = 0x33000000

    fun create(density: Float, sizeDp: Float = 38f): Bitmap {
        val w = (sizeDp * density).toInt().coerceAtLeast(32)
        val h = (sizeDp * 1.25f * density).toInt().coerceAtLeast(40)
        val bitmap = createBitmap(w, h)
        val canvas = Canvas(bitmap)

        val cx = w / 2f
        val r = w * 0.36f
        val cy = r + 3f * density
        val tipY = h - 3f * density

        // Subtelny cień u podstawy grotu pinezki
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SHADOW_COLOR
            style = Paint.Style.FILL
        }
        canvas.drawOval(
            cx - r * 0.45f,
            tipY - 2.5f * density,
            cx + r * 0.45f,
            tipY + 1.5f * density,
            shadowPaint,
        )

        val teardrop = Path().apply {
            moveTo(cx, tipY)
            cubicTo(cx - r * 0.2f, tipY - r * 0.55f, cx - r, cy + r * 0.72f, cx - r, cy)
            cubicTo(cx - r, cy - r * 0.58f, cx - r * 0.58f, cy - r, cx, cy - r)
            cubicTo(cx + r * 0.58f, cy - r, cx + r, cy - r * 0.58f, cx + r, cy)
            cubicTo(cx + r, cy + r * 0.72f, cx + r * 0.2f, tipY - r * 0.55f, cx, tipY)
            close()
        }

        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = FILL_COLOR
            style = Paint.Style.FILL
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INNER_DOT_COLOR
            style = Paint.Style.FILL
        }

        canvas.drawPath(teardrop, outlinePaint)
        canvas.drawPath(teardrop, fillPaint)
        canvas.drawCircle(cx, cy, r * 0.34f, dotPaint)
        return bitmap
    }
}
