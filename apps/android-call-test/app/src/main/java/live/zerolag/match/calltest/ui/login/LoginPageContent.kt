package live.zerolag.match.calltest.ui.login

import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.content.RemoteImage
import live.zerolag.match.calltest.hotspot.DomainFlag
import live.zerolag.match.calltest.ui.widget.NetworkBar
import live.zerolag.match.calltest.ui.widget.spinnerAdapter

/** محتوى صفحة الدخول: العلامة، السرعات، الإعلانات، الشريط، التذييل */
internal object LoginPageContent {
    fun render(act: HotspotLoginActivity, gatewayHost: String, networkName: String?) {
        val b = act.binding
        val content = act.content
        b.brandName.text = content.brand.name.ifBlank {
            networkName?.takeIf { it.isNotBlank() } ?: "شبكة MATCHLINK"
        }
        RemoteImage.load(act.lifecycleScope, content.brand.logoUrl, b.brandLogo)
        b.newsTicker.setItems(content.ticker)
        refreshNetworkBar(act, gatewayHost)
        bindAds(act)

        val labels = mutableListOf<String>()
        val values = mutableListOf<String>()
        content.speeds.forEach {
            labels.add(it.name)
            values.add(it.value)
        }
        labels.add("كروت هوتسبوت")
        values.add(DomainFlag.SPEED_CARDS)
        b.speedDropdown.setAdapter(spinnerAdapter(act, labels))
        b.speedDropdown.tag = values to labels
        val saved = act.prefs.hotspotSpeed.ifBlank { DomainFlag.SPEED_CARDS }
        val idx = values.indexOfFirst { it == saved }.takeIf { it >= 0 }
            ?: content.speeds.indexOfFirst { it.default }.takeIf { it >= 0 }
            ?: values.lastIndex.coerceAtLeast(0)
        if (labels.isNotEmpty()) {
            b.speedDropdown.setText(labels[idx.coerceIn(0, labels.lastIndex)], false)
        }
        b.speedDropdown.setOnClickListener {
            LoginFormUi.scrollFormIntoView(act)
            b.speedDropdown.showDropDown()
        }
        b.speedDropdown.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) b.speedDropdown.showDropDown()
        }

        if (content.externalAuth.enabled) {
            b.guestLoginLink.visibility = View.VISIBLE
            b.guestLoginLink.text = content.externalAuth.linkLabel
        } else {
            b.guestLoginLink.visibility = View.GONE
        }
        LoginFormUi.hideError(act)
    }

    fun selectedSpeed(act: HotspotLoginActivity): String {
        @Suppress("UNCHECKED_CAST")
        val pair = act.binding.speedDropdown.tag as? Pair<List<String>, List<String>> ?: return ""
        val (values, labels) = pair
        val text = act.binding.speedDropdown.text?.toString().orEmpty()
        val idx = labels.indexOf(text)
        return values.getOrNull(idx).orEmpty()
    }

    fun refreshNetworkBar(act: HotspotLoginActivity, gatewayHost: String? = null) {
        val host = gatewayHost ?: act.gatewayBase
            .removePrefix("http://").removePrefix("https://").substringBefore('/')
        NetworkBar.bind(
            act.binding.wifiMeter,
            act.binding.wifiSsid,
            act.binding.gatewayLabel,
            host.ifBlank { null },
        )
    }

    fun bindFooter(act: HotspotLoginActivity) {
        val ver = runCatching {
            act.packageManager.getPackageInfo(act.packageName, 0).versionName
        }.getOrDefault("")
        act.findViewById<TextView>(R.id.appFooter).text = "إصدار $ver  ·  تطوير م,محمد فؤاد"
    }

    private fun bindAds(act: HotspotLoginActivity) {
        val ads = act.content.ads.filter { it.url.isNotBlank() }
        val b = act.binding
        b.adFlipper.removeAllViews()
        b.adDots.removeAllViews()
        if (ads.isEmpty()) {
            b.adBanner.visibility = View.GONE
            return
        }
        b.adBanner.visibility = View.VISIBLE
        ads.take(8).forEachIndexed { index, ad ->
            val img = ImageView(act).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                adjustViewBounds = false
                if (ad.link.isNotBlank()) {
                    setOnClickListener {
                        runCatching { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ad.link))) }
                    }
                }
            }
            b.adFlipper.addView(img)
            RemoteImage.load(act.lifecycleScope, ad.url, img, placeholderGone = false)
            val dot = View(act).apply {
                val size = (6 * act.resources.displayMetrics.density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginStart = 4
                    marginEnd = 4
                }
                setBackgroundColor(if (index == 0) 0xFF0EA5E9.toInt() else 0xFFE2E8F0.toInt())
            }
            b.adDots.addView(dot)
        }
        b.adFlipper.startFlipping()
    }
}
