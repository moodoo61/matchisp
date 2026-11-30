package live.zerolag.match.calltest.ui.sales

import live.zerolag.match.calltest.content.AgentItem
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** مسافة ومسار نقاط المبيعات على الجهاز إن لم ترجعها الواجهة */
object GeoDistance {
    fun km(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double {
        val earthKm = 6371.0
        val dLat = Math.toRadians(bLat - aLat)
        val dLng = Math.toRadians(bLng - aLng)
        val s = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) *
            sin(dLng / 2) * sin(dLng / 2)
        return 2 * earthKm * asin(min(1.0, sqrt(s)))
    }

    fun format(km: Double): String {
        if (!km.isFinite()) return ""
        if (km < 1) return "${(km * 1000).roundToInt()} م"
        if (km < 10) return String.format(Locale.US, "%.1f كم", km)
        return "${km.roundToInt()} كم"
    }

    fun sortNearest(agents: List<AgentItem>, origin: DeviceLocation.Point?): List<AgentItem> {
        if (origin == null) return agents
        if (agents.any { it.distanceKm != null || it.regionDistanceKm != null }) {
            return agents.sortedWith(
                compareBy<AgentItem> { it.regionDistanceKm ?: Double.POSITIVE_INFINITY }
                    .thenBy { it.distanceKm ?: Double.POSITIVE_INFINITY },
            )
        }
        data class Ranked(val agent: AgentItem, val regionKm: Double, val agentKm: Double)
        val filled = agents.map { agent ->
            val pointLat = agent.mapLatitude()
            val pointLng = agent.mapLongitude()
            val agentKm = if (pointLat != null && pointLng != null) {
                km(origin.latitude, origin.longitude, pointLat, pointLng)
            } else {
                Double.POSITIVE_INFINITY
            }
            Ranked(agent, agentKm, agentKm)
        }
        val regionMin = filled.groupBy { it.agent.region.ifBlank { "أخرى" } }
            .mapValues { (_, rows) -> rows.minOf { it.agentKm } }
        return filled
            .sortedWith(
                compareBy<Ranked> {
                    regionMin[it.agent.region.ifBlank { "أخرى" }] ?: Double.POSITIVE_INFINITY
                }.thenBy { it.agentKm },
            )
            .map { ranked ->
                val regionKm = regionMin[ranked.agent.region.ifBlank { "أخرى" }]
                    ?.takeIf { it.isFinite() }
                val agentKm = ranked.agentKm.takeIf { it.isFinite() }
                ranked.agent.copy(
                    distanceKm = ranked.agent.distanceKm ?: agentKm,
                    regionDistanceKm = ranked.agent.regionDistanceKm ?: regionKm,
                )
            }
    }
}
