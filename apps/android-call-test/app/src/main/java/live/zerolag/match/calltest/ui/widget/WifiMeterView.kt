package live.zerolag.match.calltest.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.ConnectivityManager
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

/** أيقونة واي فاي أعلى يمين الصفحة — اللون يعكس قوة الإشارة */
class WifiMeterView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val paintOn = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val paintOff = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0x66FFFFFF
    }
    private val paintDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val arc = RectF()

    var level: Int = 0
        set(value) {
            field = value.coerceIn(0, 4)
            val c = colorFor(field)
            paintOn.color = c
            paintDot.color = c
            invalidate()
        }

    fun refreshFromSystem() {
        level = readLevel(context)
        contentDescription = "واي فاي · ${labelFor(level)}"
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (22 * resources.displayMetrics.density).toInt()
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stroke = width * 0.11f
        paintOn.strokeWidth = stroke
        paintOff.strokeWidth = stroke
        val cx = width / 2f
        val cy = height * 0.78f
        val maxR = width * 0.42f
        for (i in 0 until 3) {
            val r = maxR * (0.38f + 0.31f * i)
            arc.set(cx - r, cy - r, cx + r, cy + r)
            val active = level >= i + 2
            canvas.drawArc(arc, 225f, 90f, false, if (active) paintOn else paintOff)
        }
        paintDot.color = if (level >= 1) colorFor(level) else 0x66FFFFFF.toInt()
        canvas.drawCircle(cx, cy, stroke * 0.7f, paintDot)
    }

    companion object {
        fun colorFor(level: Int): Int = when (level) {
            0 -> 0xFF9CA3AF.toInt()
            1 -> 0xFFEF4444.toInt()
            2 -> 0xFFF59E0B.toInt()
            3 -> 0xFF84CC16.toInt()
            else -> 0xFF22C55E.toInt()
        }

        fun labelFor(level: Int): String = when (level) {
            0 -> "لا إشارة"
            1 -> "ضعيفة"
            2 -> "متوسطة"
            3 -> "جيدة"
            else -> "ممتازة"
        }

        fun readLevel(context: Context): Int {
            return try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                val rssi = wm.connectionInfo?.rssi ?: return 0
                max(0, WifiManager.calculateSignalLevel(rssi, 5))
            } catch (_: Exception) {
                0
            }
        }

        fun readSsid(context: Context): String {
            val app = context.applicationContext
            val candidates = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                    val caps = cm.getNetworkCapabilities(cm.activeNetwork)
                    val info = caps?.transportInfo as? WifiInfo
                    info?.ssid?.let { candidates += it }
                }
            }
            runCatching {
                val wm = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                wm.connectionInfo?.ssid?.let { candidates += it }
            }
            runCatching {
                val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                @Suppress("DEPRECATION")
                cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI)?.extraInfo?.let { candidates += it }
            }
            return candidates.map { cleanSsid(it) }.firstOrNull { it.isNotBlank() }.orEmpty()
        }

        private fun cleanSsid(raw: String): String {
            val cleaned = raw.trim().removePrefix("\"").removeSuffix("\"")
            return if (cleaned.isBlank() ||
                cleaned.equals("<unknown ssid>", ignoreCase = true) ||
                cleaned == "0x" ||
                cleaned.equals("unknown ssid", ignoreCase = true) ||
                cleaned.equals("null", ignoreCase = true)
            ) "" else cleaned
        }
    }
}
