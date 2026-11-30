package live.zerolag.match.calltest.ui.pricing

import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.content.PackageItem
import live.zerolag.match.calltest.ui.widget.SectionCardStyle

object PricingPanel {
    fun show(activity: AppCompatActivity, panel: LinearLayout, packages: List<PackageItem>) {
        panel.removeAllViews()
        if (packages.isEmpty()) {
            panel.addView(TextView(activity).apply {
                text = "لا توجد باقات"
                setTextColor(0xFF94A3B8.toInt())
            })
            return
        }
        packages.forEachIndexed { index, item ->
            panel.addView(card(activity, panel, item, index))
        }
    }

    private fun card(
        activity: AppCompatActivity,
        parent: LinearLayout,
        item: PackageItem,
        index: Int,
    ): View {
        val view = LayoutInflater.from(activity).inflate(R.layout.item_package_card, parent, false)
        SectionCardStyle.paint(view, view.findViewById(R.id.packageStripe), index)
        val accent = SectionCardStyle.accent(index)
        val nameView = view.findViewById<TextView>(R.id.packageName)
        nameView.text = item.name.ifBlank { "باقة" }
        nameView.setBackgroundColor(accent)
        val meta = view.findViewById<LinearLayout>(R.id.packageMeta)
        meta.removeAllViews()
        listOf(
            formatPrice(item.price) to R.drawable.ic_pkg_price,
            item.download.trim() to R.drawable.ic_pkg_download,
            item.time.trim() to R.drawable.ic_pkg_time,
            item.validity.trim() to R.drawable.ic_pkg_validity,
        ).filter { it.first.isNotBlank() }.forEach { (label, icon) ->
            meta.addView(detailRow(activity, meta, label, icon, accent))
        }
        meta.visibility = if (meta.childCount == 0) View.GONE else View.VISIBLE
        return view
    }

    private fun detailRow(
        activity: AppCompatActivity,
        parent: LinearLayout,
        text: String,
        iconRes: Int,
        accent: Int,
    ): View {
        val row = LayoutInflater.from(activity).inflate(R.layout.item_package_detail, parent, false)
        val icon = row.findViewById<ImageView>(R.id.detailIcon)
        icon.setImageResource(iconRes)
        icon.setColorFilter(accent)
        row.findViewById<TextView>(R.id.detailText).text = text
        return row
    }

    private fun formatPrice(price: Double): String {
        if (!price.isFinite() || price <= 0) return ""
        val amount = if (price % 1.0 == 0.0) price.toInt().toString() else price.toString()
        return "$amount ريال"
    }
}
