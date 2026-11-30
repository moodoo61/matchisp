package live.zerolag.match.calltest.ui.widget

import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources

/** ألوان بطاقات الأقسام بدون تداخل */
object SectionCardStyle {
    private val accents = intArrayOf(
        0xFF0EA5E9.toInt(),
        0xFF8B5CF6.toInt(),
        0xFF10B981.toInt(),
        0xFFF59E0B.toInt(),
        0xFFEC4899.toInt(),
        0xFF6366F1.toInt(),
    )
    private val fills = intArrayOf(
        0xFFF0F9FF.toInt(),
        0xFFF5F3FF.toInt(),
        0xFFECFDF5.toInt(),
        0xFFFFFBEB.toInt(),
        0xFFFDF2F8.toInt(),
        0xFFEEF2FF.toInt(),
    )

    fun accent(index: Int): Int = accents[index % accents.size]
    fun fill(index: Int): Int = fills[index % fills.size]

    fun paint(card: View, stripe: View, index: Int) {
        val radius = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            14f,
            card.resources.displayMetrics,
        )
        card.background = GradientDrawable().apply {
            cornerRadius = radius
            setColor(fill(index))
            setStroke(
                TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    1f,
                    card.resources.displayMetrics,
                ).toInt(),
                (0x40 shl 24) or (accent(index) and 0x00FFFFFF),
            )
        }
        stripe.setBackgroundColor(accent(index))
    }

    fun chip(
        parent: LinearLayout,
        text: String,
        accent: Int,
        iconRes: Int = 0,
    ): TextView {
        val pad = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            8f,
            parent.resources.displayMetrics,
        ).toInt()
        val iconSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            14f,
            parent.resources.displayMetrics,
        ).toInt()
        val radius = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            20f,
            parent.resources.displayMetrics,
        )
        return TextView(parent.context).apply {
            this.text = text
            setTextColor(accent)
            textSize = 11f
            setPadding(pad, pad / 2, pad, pad / 2)
            if (iconRes != 0) {
                val icon = AppCompatResources.getDrawable(context, iconRes)?.mutate()
                icon?.setTint(accent)
                icon?.setBounds(0, 0, iconSize, iconSize)
                setCompoundDrawablesRelative(icon, null, null, null)
                compoundDrawablePadding = pad / 2
            }
            background = GradientDrawable().apply {
                cornerRadius = radius
                setColor(0xFFFFFFFF.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = pad / 2 }
        }
    }
}
