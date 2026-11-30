package live.zerolag.match.calltest.ui.widget

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.content.RemoteImage
import live.zerolag.match.calltest.content.ServiceItem

object ServiceCards {
    data class Extra(
        val name: String,
        val iconRes: Int = android.R.drawable.ic_menu_call,
        val onClick: () -> Unit,
    )

    fun bind(
        activity: AppCompatActivity,
        container: LinearLayout,
        services: List<ServiceItem>,
        extra: List<Extra> = emptyList(),
    ) {
        container.removeAllViews()
        data class Cell(val item: ServiceItem, val iconRes: Int?, val click: (() -> Unit)?)
        val all = services.map { Cell(it, null, null) } +
            extra.map { Cell(ServiceItem(name = it.name), it.iconRes, it.onClick) }
        if (all.isEmpty()) {
            val empty = TextView(activity).apply {
                text = "لا توجد خدمات معروضة"
                setTextColor(0xFF94A3B8.toInt())
            }
            container.addView(empty)
            return
        }
        var row: LinearLayout? = null
        all.forEachIndexed { index, cell ->
            val item = cell.item
            val click = cell.click
            if (index % 3 == 0) {
                row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    )
                }
                container.addView(row)
            }
            val card = LayoutInflater.from(activity).inflate(R.layout.item_service_card, row, false)
            val icon = card.findViewById<ImageView>(R.id.serviceIcon)
            val name = card.findViewById<TextView>(R.id.serviceName)
            name.text = item.name
            when {
                item.icon.isNotBlank() ->
                    RemoteImage.load(activity.lifecycleScope, item.icon, icon, placeholderGone = false)
                cell.iconRes != null -> icon.setImageResource(cell.iconRes)
                else -> icon.setImageResource(android.R.drawable.ic_menu_view)
            }
            card.setOnClickListener {
                if (click != null) {
                    click()
                } else if (item.url.startsWith("http")) {
                    runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url))) }
                }
            }
            row!!.addView(card)
        }
        val remainder = all.size % 3
        if (remainder != 0) {
            repeat(3 - remainder) {
                row!!.addView(android.view.View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
            }
        }
    }
}
