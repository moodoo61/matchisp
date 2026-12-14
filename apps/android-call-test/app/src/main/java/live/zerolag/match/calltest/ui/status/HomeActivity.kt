package live.zerolag.match.calltest.ui.status

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import java.net.Inet4Address
import android.widget.AutoCompleteTextView
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import live.zerolag.match.calltest.ui.RtlActivity
import androidx.lifecycle.lifecycleScope
import live.zerolag.match.calltest.AppPermissions
import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.content.LoginContentBundle
import live.zerolag.match.calltest.content.MatchApiLocator
import live.zerolag.match.calltest.content.PublicLoginApi
import live.zerolag.match.calltest.content.RemoteImage
import live.zerolag.match.calltest.content.SpeedOption
import live.zerolag.match.calltest.databinding.ActivityHomeBinding
import live.zerolag.match.calltest.hotspot.CaptivePortalAck
import live.zerolag.match.calltest.hotspot.DomainFlag
import live.zerolag.match.calltest.hotspot.GatewayResolver
import live.zerolag.match.calltest.hotspot.HotspotSession
import live.zerolag.match.calltest.hotspot.HotspotSessionClient
import live.zerolag.match.calltest.hotspot.MatchNetworkProbe
import live.zerolag.match.calltest.hotspot.MatchNetworkState
import live.zerolag.match.calltest.hotspot.NetworkMonitor
import live.zerolag.match.calltest.hotspot.StatusFields
import live.zerolag.match.calltest.hotspot.WifiNetwork
import live.zerolag.match.calltest.ui.call.CallActivity
import live.zerolag.match.calltest.ui.login.HotspotLoginActivity
import live.zerolag.match.calltest.ui.login.LoginTabs
import live.zerolag.match.calltest.secure.SecureLink
import live.zerolag.match.calltest.secure.SecureSession
import live.zerolag.match.calltest.status.SessionLive
import live.zerolag.match.calltest.status.SessionNotify
import live.zerolag.match.calltest.ui.widget.NetworkBar
import live.zerolag.match.calltest.ui.widget.ServiceCards
import live.zerolag.match.calltest.ui.widget.spinnerAdapter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class HomeActivity : RtlActivity() {
    companion object {
        const val EXTRA_USERNAME = "username"
    }

    private lateinit var binding: ActivityHomeBinding
    private lateinit var prefs: Prefs
    private val sessionClient = HotspotSessionClient()
    private val networkProbe = MatchNetworkProbe()
    private var networkMonitor: NetworkMonitor? = null
    private var gateway: GatewayResolver.Result? = null
    private var content: LoginContentBundle = LoginContentBundle()
    private var speedValues: List<String> = emptyList()
    private var probeJob: Job? = null
    private var uiReady = false
    private var leavingToLogin = false
    private val handler = Handler(Looper.getMainLooper())
    private val wifiTicker = object : Runnable {
        override fun run() {
            if (uiReady) {
                refreshNetworkBar()
                if (SecureSession.connected) bindSecureTraffic()
                SessionLive.tick()
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        networkMonitor = NetworkMonitor(this) { ensureSession() }
        networkMonitor?.start()
        handler.post(wifiTicker)
        ensureSession()
    }

    override fun onDestroy() {
        networkMonitor?.stop()
        networkMonitor = null
        probeJob?.cancel()
        handler.removeCallbacks(wifiTicker)
        super.onDestroy()
    }

    private fun ensureSession() {
        if (leavingToLogin || isFinishing) return
        probeJob?.cancel()
        if (SecureSession.connected) {
            if (!uiReady) {
                binding = ActivityHomeBinding.inflate(layoutInflater)
                setContentView(binding.root)
                uiReady = true
                setupUi()
            }
            bindSecureStatus()
            load(prefs.lastApiBase.takeIf { it.isNotBlank() })
            return
        }
        if (uiReady && HotspotSession.authenticated) {
            SessionNotify.sync(this)
            return
        }
        if (!uiReady) {
            val root = FrameLayout(this)
            root.addView(
                ProgressBar(this).apply {
                    isIndeterminate = true
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { gravity = android.view.Gravity.CENTER }
                },
            )
            setContentView(root)
        }
        probeJob = lifecycleScope.launch {
            when (val state = networkProbe.probe(this@HomeActivity)) {
                is MatchNetworkState.OnMatchNetwork -> {
                    live.zerolag.match.calltest.hotspot.MatchPresence.onMatch = true
                    SessionNotify.sync(this@HomeActivity)
                    if (state.loggedIn) {
                        gateway = state.gateway
                        HotspotSession.markLoggedIn(
                            state.gateway.gateway,
                            state.gateway.baseUrl,
                            state.username?.takeIf { it.isNotBlank() }
                                ?: HotspotSession.username.takeIf { it.isNotBlank() }
                                ?: intent.getStringExtra(EXTRA_USERNAME)
                                ?: prefs.hotspotUsername,
                        )
                        CaptivePortalAck.notifyInternetReady(this@HomeActivity)
                    }
                    if (!uiReady) {
                        binding = ActivityHomeBinding.inflate(layoutInflater)
                        setContentView(binding.root)
                        uiReady = true
                        setupUi()
                    }
                    if (state.loggedIn) load(state.config?.apiBase)
                }
                else -> {
                    live.zerolag.match.calltest.hotspot.MatchPresence.onMatch = false
                    SessionNotify.sync(this@HomeActivity)
                    if (!uiReady) {
                        binding = ActivityHomeBinding.inflate(layoutInflater)
                        setContentView(binding.root)
                        uiReady = true
                        setupUi()
                    }
                }
            }
        }
    }

    private fun setupUi() {
        binding.btnLogoutHotspot.setOnClickListener { logout(eraseCookie = true) }
        binding.btnDisconnectKeep.setOnClickListener { logoutAndExit() }
        binding.btnChangeSpeed.setOnClickListener { changeSpeed() }
        bindFooter()
        LoginTabs.bind(this, LoginTabs.HOME)
        SessionNotify.sync(this)
        if (SecureSession.connected) {
            WifiNetwork.unbindProcess(this)
            CaptivePortalAck.notifyInternetReady(this, throughVpn = true)
        } else {
            WifiNetwork.bindProcess(this)
        }
        live.zerolag.match.calltest.push.AndroidPushInbox.start(this)
        live.zerolag.match.calltest.push.NetworkEventNotify.prefetch(this, prefs.lastApiBase)
        AppPermissions.requestWifiIdentity(this)
        refreshNetworkBar()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (uiReady) refreshNetworkBar()
    }

    private fun load(apiBaseHint: String?) {
        lifecycleScope.launch {
            val gw = gateway
            val fields = if (gw != null) {
                runCatching { sessionClient.fetchStatusFields(gw) }.getOrDefault(StatusFields())
            } else StatusFields()
            bindStatus(fields)

            val matchConfig = gw?.let { networkProbe.fetchMatchConfigSync(it.baseUrl) }
            val apiBase = when {
                !apiBaseHint.isNullOrBlank() -> apiBaseHint
                else -> MatchApiLocator.resolve(prefs, matchConfig)
            }
            val api = PublicLoginApi(apiBase)
            content = runCatching { api.loadAll() }.getOrDefault(LoginContentBundle())
            binding.brandName.text = content.brand.name.ifBlank { "إتصال يصنع الفرق" }
            RemoteImage.load(lifecycleScope, content.brand.logoUrl, binding.brandLogo)

            speedValues = content.speeds.map { it.value }
            updateSpeedLabel(prefs.hotspotSpeed, content.speeds)

            val services = content.statusServices.ifEmpty { content.services }
            ServiceCards.bind(
                this@HomeActivity,
                binding.statusServicesList,
                services,
                extra = listOf(
                    ServiceCards.Extra(
                        name = "الاتصال",
                        iconRes = R.drawable.ic_call,
                    ) {
                        if (!HotspotSession.authenticated) {
                            toast("يلزم تسجيل دخول الهوتسبوت أولاً")
                            openLogin()
                        } else {
                            startActivity(Intent(this@HomeActivity, CallActivity::class.java))
                        }
                    },
                ),
            )
            if (SecureSession.connected) {
                binding.currentSpeed.text = "اتصال آمن"
                bindSecureTraffic()
            }
        }
    }

    private fun bindStatus(fields: StatusFields) {
        val user = pick(
            HotspotSession.username,
            prefs.hotspotUsername,
            intent.getStringExtra(EXTRA_USERNAME).orEmpty(),
            fields.username,
        )
        binding.sessionUser.text = user
        if (user != "—") {
            prefs.hotspotUsername = user
            gateway?.let { HotspotSession.markLoggedIn(it.gateway, it.baseUrl, user) }
        }
        binding.sessionIp.text = pick(
            SecureSession.assignedIp.takeIf { SecureSession.connected }.orEmpty(),
            fields.ip,
            localIpv4(),
        )
        if (SecureSession.connected) {
            bindSecureTraffic()
        } else {
            val left = pick(fields.sessionTimeLeft)
            val up = pick(fields.uptime)
            binding.sessionTime.text = joinPair(left, up)
            binding.sessionBytes.text = joinPair(pick(fields.remainBytes), pick(fields.bytesOut, fields.bytesIn))
        }
        SessionLive.publish(fields)
        refreshNetworkBar()
    }

    private fun pick(vararg values: String): String {
        return values.map { it.trim() }.firstOrNull {
            it.isNotEmpty() && !it.startsWith("\$(") && it != "none" && it != "---" && it != "—"
        } ?: "—"
    }

    private fun joinPair(a: String, b: String): String = when {
        a != "—" && b != "—" -> "$a / $b"
        a != "—" -> a
        else -> b
    }

    private fun localIpv4(): String {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val lp = cm.getLinkProperties(cm.activeNetwork) ?: return ""
            lp.linkAddresses
                .mapNotNull { it.address as? Inet4Address }
                .firstOrNull { !it.isLoopbackAddress }
                ?.hostAddress
                .orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun refreshNetworkBar() {
        NetworkBar.bind(
            binding.wifiMeter,
            binding.wifiSsid,
            binding.gatewayLabel,
            gateway?.gateway ?: HotspotSession.gateway,
        )
    }

    private fun bindFooter() {
        val ver = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrDefault("")
        findViewById<TextView>(R.id.appFooter).text = "إصدار $ver  ·  تطوير م,محمد فؤاد"
    }

    private fun updateSpeedLabel(value: String, options: List<SpeedOption>) {
        val name = options.firstOrNull { it.value == value }?.name
            ?: if (DomainFlag.isCards(value)) "كروت هوتسبوت" else value
        binding.currentSpeed.text = name
    }

    private fun changeSpeed() {
        val gw = gateway ?: GatewayResolver.resolve(this)
        if (gw == null) {
            toast("لا توجد بوابة")
            return
        }
        val user = prefs.hotspotUsername.ifBlank { HotspotSession.username }
        val pass = prefs.hotspotPassword
        if (user.isBlank()) {
            toast("لا تتوفر بيانات الجلسة لإعادة الدخول")
            return
        }
        val labels = content.speeds.map { it.name } + "كروت هوتسبوت"
        val values = content.speeds.map { it.value } + DomainFlag.SPEED_CARDS
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_change_speed, null)
        val dropdown = view.findViewById<AutoCompleteTextView>(R.id.speedDropdown)
        val check = view.findViewById<CheckBox>(R.id.checkBlockUpdates)
        val status = view.findViewById<TextView>(R.id.speedStatus)
        dropdown.setAdapter(spinnerAdapter(this, labels))
        val saved = prefs.hotspotSpeed.ifBlank { DomainFlag.SPEED_CARDS }
        val savedIdx = values.indexOfFirst { it == saved }.takeIf { it >= 0 } ?: values.lastIndex
        dropdown.setText(labels[savedIdx], false)
        check.isChecked = prefs.blockUpdates

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .setPositiveButton("تغيير", null)
            .setNegativeButton("إلغاء", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val idx = labels.indexOf(dropdown.text?.toString().orEmpty())
                val speed = values.getOrNull(idx)
                if (speed == null) {
                    status.text = "اختر سرعة"
                    return@setOnClickListener
                }
                prefs.blockUpdates = check.isChecked
                prefs.hotspotSpeed = speed
                val domain = DomainFlag.buildDomain(speed, check.isChecked)
                status.text = "جارٍ التغيير…"
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                lifecycleScope.launch {
                    val result = sessionClient.changeSpeed(gw, user, pass, domain)
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                    result.onSuccess {
                        updateSpeedLabel(speed, content.speeds)
                        bindStatus(runCatching { sessionClient.fetchStatusFields(gw) }.getOrDefault(StatusFields()))
                        toast("تم تغيير السرعة")
                        dialog.dismiss()
                    }.onFailure {
                        status.text = it.message ?: "فشل تغيير السرعة"
                    }
                }
            }
        }
        dialog.show()
    }

    private fun bindSecureStatus() {
        binding.sessionUser.text = pick(SecureSession.username, prefs.hotspotUsername)
        binding.sessionIp.text = pick(SecureSession.assignedIp)
        binding.currentSpeed.text = "اتصال آمن"
        bindSecureTraffic()
        refreshNetworkBar()
        bindFooter()
    }

    private fun bindSecureTraffic() {
        if (!uiReady || !SecureSession.connected) return
        binding.sessionTime.text = "${SecureSession.elapsedLabel()} / —"
        binding.sessionBytes.text = "${SecureSession.downloadLabel()} / —"
    }

    private fun logout(eraseCookie: Boolean) {
        lifecycleScope.launch {
            live.zerolag.match.calltest.push.NetworkEventNotify.onSwitchUser(this@HomeActivity)
            endSession(eraseCookie)
            openLogin()
        }
    }

    private fun logoutAndExit() {
        lifecycleScope.launch {
            live.zerolag.match.calltest.push.NetworkEventNotify.onDisconnect(this@HomeActivity)
            endSession(eraseCookie = false)
            kotlinx.coroutines.delay(700)
            // لا نقتل العملية هنا حتى يبقى مراقب الواي فاي فعّالاً لتذكرني.
            finishAffinity()
            moveTaskToBack(true)
        }
    }

    private suspend fun endSession(eraseCookie: Boolean) {
        if (SecureSession.connected) SecureLink.disconnect(this)
        val gw = gateway ?: GatewayResolver.resolve(this)
        gw?.let { sessionClient.logout(it, eraseCookie) }
        CaptivePortalAck.reset()
        HotspotSession.markLoggedOut()
        if (eraseCookie) {
            live.zerolag.match.calltest.hotspot.HotspotCookies.clear(this)
        } else {
            live.zerolag.match.calltest.hotspot.RememberGate.hold(this)
        }
        SessionNotify.stop(this)
    }

    private fun openLogin() {
        if (leavingToLogin || isFinishing) return
        leavingToLogin = true
        startActivity(
            Intent(this, HotspotLoginActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
            },
        )
        finish()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
