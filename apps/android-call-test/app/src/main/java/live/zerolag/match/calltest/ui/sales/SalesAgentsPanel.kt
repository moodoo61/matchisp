package live.zerolag.match.calltest.ui.sales

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.content.AgentItem
import live.zerolag.match.calltest.content.PublicLoginApi
import live.zerolag.match.calltest.ui.widget.SectionCardStyle
import kotlinx.coroutines.launch

/** نقاط المبيعات: الأقرب أولاً، بلا تعليمات، وفق حقول نقطة النهاية */
object SalesAgentsPanel {
    fun show(
        activity: AppCompatActivity,
        panel: LinearLayout,
        api: PublicLoginApi?,
        cached: List<AgentItem>,
    ) {
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        panel.addView(list)
        render(activity, list, GeoDistance.sortNearest(cached, DeviceLocation.lastKnown(activity)))

        activity.lifecycleScope.launch {
            val origin = DeviceLocation.current(activity)
            val remote = if (api != null) {
                runCatching { api.loadAgents(origin?.latitude, origin?.longitude) }
                    .getOrDefault(cached)
            } else {
                cached
            }
            render(activity, list, GeoDistance.sortNearest(remote, origin), origin)
        }
    }

    private fun render(
        activity: AppCompatActivity,
        list: LinearLayout,
        agents: List<AgentItem>,
        origin: DeviceLocation.Point? = DeviceLocation.lastKnown(activity),
    ) {
        list.removeAllViews()
        if (agents.isEmpty()) {
            list.addView(TextView(activity).apply {
                text = "لا توجد نقاط بيع"
                setTextColor(0xFF94A3B8.toInt())
            })
            return
        }
        val showRegions = agents.any { it.region.isNotBlank() }
        var lastRegion = "\u0000"
        val regionColor = linkedMapOf<String, Int>()
        var nextRegionColor = 0
        agents.forEachIndexed { index, agent ->
            val region = agent.region.trim().ifBlank { "أخرى" }
            if (showRegions && region != lastRegion) {
                lastRegion = region
                val color = regionColor.getOrPut(region) { nextRegionColor++ }
                list.addView(regionHeader(activity, region, agent.regionDistanceKm, color))
            }
            val color = if (showRegions) {
                regionColor.getOrPut(region) { nextRegionColor++ }
            } else {
                index
            }
            list.addView(agentCard(activity, list, agent, origin, color))
        }
    }

    private fun regionHeader(
        activity: AppCompatActivity,
        region: String,
        distanceKm: Double?,
        colorIndex: Int,
    ): TextView {
        val distance = distanceKm?.let { GeoDistance.format(it) }.orEmpty()
        return TextView(activity).apply {
            text = if (distance.isBlank()) region else "$region  ·  $distance"
            setTextColor(SectionCardStyle.accent(colorIndex))
            textSize = 13f
            setPadding(8, 12, 8, 8)
        }
    }

    private fun agentCard(
        activity: AppCompatActivity,
        parent: LinearLayout,
        agent: AgentItem,
        origin: DeviceLocation.Point?,
        index: Int,
    ): View {
        val card = LayoutInflater.from(activity).inflate(R.layout.item_agent_card, parent, false)
        SectionCardStyle.paint(card, card.findViewById(R.id.agentStripe), index)

        val shop = agent.shop.trim()
        val name = agent.name.trim()
        val shopView = card.findViewById<TextView>(R.id.agentShop)
        val nameView = card.findViewById<TextView>(R.id.agentName)
        when {
            shop.isNotBlank() && name.isNotBlank() && !shop.equals(name, ignoreCase = true) -> {
                shopView.text = shop
                shopView.visibility = View.VISIBLE
                nameView.text = name
                nameView.visibility = View.VISIBLE
            }
            shop.isNotBlank() -> {
                shopView.text = shop
                shopView.visibility = View.VISIBLE
                nameView.visibility = View.GONE
            }
            name.isNotBlank() -> {
                shopView.text = name
                shopView.visibility = View.VISIBLE
                nameView.visibility = View.GONE
            }
            else -> {
                shopView.text = "وكيل"
                shopView.visibility = View.VISIBLE
                nameView.visibility = View.GONE
            }
        }

        val address = card.findViewById<TextView>(R.id.agentAddress)
        if (agent.address.isNotBlank()) {
            address.text = agent.address.trim()
            address.visibility = View.VISIBLE
        } else {
            address.visibility = View.GONE
        }

        val distanceView = card.findViewById<TextView>(R.id.agentDistance)
        val km = agent.distanceKm
        if (km != null) {
            distanceView.text = GeoDistance.format(km)
            distanceView.setTextColor(SectionCardStyle.accent(index))
            distanceView.visibility = View.VISIBLE
        } else {
            distanceView.visibility = View.GONE
        }

        val callBtn = card.findViewById<ImageButton>(R.id.btnAgentCall)
        if (agent.phone.isNotBlank()) {
            callBtn.visibility = View.VISIBLE
            callBtn.setColorFilter(SectionCardStyle.accent(index))
            callBtn.setOnClickListener {
                runCatching {
                    activity.startActivity(
                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:${agent.phone.trim()}")),
                    )
                }
            }
        } else {
            callBtn.visibility = View.GONE
        }
        card.setOnClickListener { openMap(activity, agent, origin) }
        return card
    }

    private fun openMap(
        activity: AppCompatActivity,
        agent: AgentItem,
        origin: DeviceLocation.Point?,
    ) {
        val lat = agent.mapLatitude()
        val lng = agent.mapLongitude()
        if (lat == null || lng == null) {
            Toast.makeText(activity, "لا يتوفر موقع جغرافي لهذا الوكيل", Toast.LENGTH_SHORT).show()
            return
        }
        activity.startActivity(
            Intent(activity, AgentMapActivity::class.java).apply {
                putExtra(AgentMapActivity.EXTRA_NAME, agent.shop.ifBlank { agent.name })
                putExtra(AgentMapActivity.EXTRA_LAT, lat)
                putExtra(AgentMapActivity.EXTRA_LNG, lng)
                putExtra(AgentMapActivity.EXTRA_DISTANCE_KM, agent.distanceKm ?: Double.NaN)
                if (origin != null) {
                    putExtra(AgentMapActivity.EXTRA_ORIGIN_LAT, origin.latitude)
                    putExtra(AgentMapActivity.EXTRA_ORIGIN_LNG, origin.longitude)
                }
            },
        )
    }
}
