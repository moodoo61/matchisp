package live.zerolag.match.calltest.ui.logs

import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import live.zerolag.match.calltest.log.AppLog
import live.zerolag.match.calltest.ui.widget.SectionCardStyle

object LogsPanel {
    fun show(activity: AppCompatActivity, panel: LinearLayout) {
        panel.removeAllViews()
        val pad = (12 * activity.resources.displayMetrics.density).toInt()

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        header.addView(
            TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "سجل التشخيص"
                setTextColor(0xFF0F172A.toInt())
                textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
            },
        )
        header.addView(
            TextView(activity).apply {
                text = "مسح"
                setTextColor(0xFF0EA5E9.toInt())
                textSize = 14f
                setPadding(pad, pad / 2, pad, pad / 2)
                setOnClickListener {
                    AppLog.clear()
                    AppLog.i("log", "تم مسح السجل")
                    show(activity, panel)
                }
            },
        )
        panel.addView(header)

        val lines = AppLog.snapshot()
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = pad }
        }
        val stripe = View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                (6 * activity.resources.displayMetrics.density).toInt(),
                LinearLayout.LayoutParams.MATCH_PARENT,
            )
        }
        val body = TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(0xFF334155.toInt())
            setTextIsSelectable(true)
            setPadding(pad, pad, pad, pad)
            text = if (lines.isEmpty()) {
                "لا توجد أحداث بعد. أعد محاولة الاتصال الآمن ثم افتح هذا التبويب."
            } else {
                lines.joinToString("\n") { AppLog.format(it) }
            }
        }
        card.addView(stripe)
        card.addView(body)
        SectionCardStyle.paint(card, stripe, 0)
        panel.addView(card)
    }
}
