package live.zerolag.match.calltest.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import live.zerolag.match.calltest.R

/** شريط أخبار أفقي متحرك كما في login.html */
class NewsTickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 13f * resources.displayMetrics.scaledDensity
        typeface = ResourcesCompat.getFont(context, R.font.tajawal) ?: Typeface.DEFAULT
        isFakeBoldText = true
    }
    private var text: String = ""
    private var offset = 0f
    private var textWidth = 0f

    private val tick = object : Runnable {
        override fun run() {
            if (text.isBlank() || width == 0) {
                postDelayed(this, 32)
                return
            }
            offset += 1.6f
            val loop = if (textWidth > 0f) textWidth / 2f else width.toFloat()
            if (offset > loop) offset -= loop
            invalidate()
            postDelayed(this, 16)
        }
    }

    fun setItems(items: List<String>) {
        val clean = items.map { it.trim() }.filter { it.isNotEmpty() }
        text = if (clean.isEmpty()) {
            ""
        } else {
            val joined = clean.joinToString("     •     ")
            "$joined     •     $joined     •     "
        }
        textWidth = if (text.isEmpty()) 0f else paint.measureText(text)
        offset = 0f
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(tick)
        post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (text.isBlank()) return
        val y = height / 2f - (paint.descent() + paint.ascent()) / 2f
        val loop = if (textWidth > 0f) textWidth / 2f else width.toFloat()
        canvas.drawText(text, offset - loop, y, paint)
    }
}
