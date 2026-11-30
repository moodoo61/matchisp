package live.zerolag.match.calltest.ui.widget

import android.view.View
import android.widget.TextView

object NetworkBar {
    fun bind(
        meter: WifiMeterView,
        ssidView: TextView,
        gatewayView: TextView?,
        gatewayHost: String?,
    ) {
        meter.refreshFromSystem()
        val ssid = WifiMeterView.readSsid(meter.context)
        if (ssid.isBlank()) {
            ssidView.visibility = View.GONE
            ssidView.text = ""
        } else {
            ssidView.visibility = View.VISIBLE
            ssidView.text = ssid
        }
        gatewayView?.visibility = View.GONE
        gatewayView?.text = when {
            gatewayHost.isNullOrBlank() -> "متصل"
            else -> "متصل · $gatewayHost"
        }
    }
}
