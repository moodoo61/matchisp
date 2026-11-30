package live.zerolag.match.calltest.ui.login

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import live.zerolag.match.calltest.ui.RtlActivity
import androidx.lifecycle.lifecycleScope
import live.zerolag.match.calltest.AppPermissions
import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.content.LoginContentBundle
import live.zerolag.match.calltest.content.LoginContentStore
import live.zerolag.match.calltest.content.MatchApiLocator
import live.zerolag.match.calltest.content.PublicLoginApi
import live.zerolag.match.calltest.content.RemoteImage
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.databinding.ActivityHotspotLoginBinding
import live.zerolag.match.calltest.hotspot.CaptivePortalAck
import live.zerolag.match.calltest.hotspot.DomainFlag
import live.zerolag.match.calltest.hotspot.HotBlocker
import live.zerolag.match.calltest.hotspot.HotspotSession
import live.zerolag.match.calltest.hotspot.HotspotSessionClient
import live.zerolag.match.calltest.hotspot.MatchNetworkProbe
import live.zerolag.match.calltest.hotspot.MatchNetworkState
import live.zerolag.match.calltest.hotspot.MikroTikLoginContext
import live.zerolag.match.calltest.hotspot.NetworkMonitor
import live.zerolag.match.calltest.ui.status.HomeActivity
import live.zerolag.match.calltest.ui.widget.NetworkBar
import live.zerolag.match.calltest.ui.widget.spinnerAdapter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class HotspotLoginActivity : RtlActivity() {
    private lateinit var binding: ActivityHotspotLoginBinding
    private lateinit var prefs: Prefs
    private lateinit var blocker: HotBlocker
    private val sessionClient = HotspotSessionClient()
    private val networkProbe = MatchNetworkProbe()
    private var networkMonitor: NetworkMonitor? = null
    private var bootJob: Job? = null
    private var gatewayBase: String = ""
    private var gatewayLoginUrl: String = ""
    private var api: PublicLoginApi? = null
    private var content: LoginContentBundle = LoginContentBundle()
    private var guestMode = false
    private var loginCtx: MikroTikLoginContext? = null
    private var probing = false
    private val handler = Handler(Looper.getMainLooper())
    private val blockTicker = object : Runnable {
        override fun run() {
            refreshBlockUi()
            if (blocker.isBlocked()) handler.postDelayed(this, 1000)
        }
    }
    private val wifiTicker = object : Runnable {
        override fun run() {
            refreshNetworkBar()
            handler.postDelayed(this, 2000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHotspotLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = Prefs(this)
        blocker = HotBlocker(prefs)

        binding.btnHotspotLogin.setOnClickListener { doLogin() }
        binding.btnRetryGateway.setOnClickListener { boot() }
        binding.btnRetryOffline.setOnClickListener { boot() }
        binding.guestLoginLink.setOnClickListener { toggleGuestMode() }
        binding.checkRemember.isChecked = prefs.rememberHotspot
        binding.checkBlockUpdates.isChecked = prefs.blockUpdates
        binding.cardLayout.setEndIconOnClickListener { showCardHistory() }
        binding.btnShowPassword.setOnClickListener {
            setPasswordFieldVisible(binding.passwordLayout.visibility != View.VISIBLE)
        }
        bindFormScroll()
        if (prefs.rememberHotspot && prefs.hotspotUsername.isNotBlank()) {
            binding.inputCard.setText(prefs.hotspotUsername)
            binding.inputPassword.setText(prefs.hotspotPassword)
        }

        bindFooter()
        CaptivePortalAck.capture(intent)
        AppPermissions.requestWifiIdentity(this)
        networkMonitor = NetworkMonitor(this) { boot() }
        networkMonitor?.start()
        handler.post(wifiTicker)
        boot()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CaptivePortalAck.capture(intent)
        boot()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshNetworkBar()
    }

    override fun onDestroy() {
        networkMonitor?.stop()
        networkMonitor = null
        bootJob?.cancel()
        handler.removeCallbacks(blockTicker)
        handler.removeCallbacks(wifiTicker)
        super.onDestroy()
    }

    private fun boot() {
        if (probing) return
        probing = true
        bootJob?.cancel()
        val keepLogin = binding.screenLogin.visibility == View.VISIBLE
        if (!keepLogin) {
            binding.bootProgress.visibility = View.VISIBLE
            binding.screenLogin.visibility = View.GONE
            binding.screenOffline.visibility = View.GONE
            LoginTabs.hide(this)
        }

        bootJob = lifecycleScope.launch {
            try {
                when (val state = networkProbe.probe(this@HotspotLoginActivity)) {
                    is MatchNetworkState.NoNetwork -> showOffline(
                        "غير متصل بشبكة",
                        "اتصل بشبكة الهوتسبوت ثم أعد المحاولة",
                    )
                    is MatchNetworkState.GatewayOnly -> showOffline(
                        "شبكة غير معرّفة كـ Match",
                        state.reason + "\nضع match-config.json و api.json على الراوتر.",
                    )
                    is MatchNetworkState.OnMatchNetwork -> {
                        gatewayBase = state.gateway.baseUrl
                        gatewayLoginUrl = state.gateway.loginUrl
                        if (state.loggedIn) {
                            HotspotSession.markLoggedIn(
                                state.gateway.gateway,
                                state.gateway.baseUrl,
                                state.username?.takeIf { it.isNotBlank() }
                                    ?: HotspotSession.username.takeIf { it.isNotBlank() }
                                    ?: prefs.hotspotUsername,
                            )
                            goHome()
                            return@launch
                        }
                        loginCtx = runCatching {
                            sessionClient.fetchLoginContext(state.gateway)
                        }.getOrNull()
                        val apiBase = MatchApiLocator.resolve(prefs, state.config)
                        api = PublicLoginApi(apiBase)
                        content = runCatching { api!!.loadAll() }.getOrDefault(LoginContentBundle())
                        LoginContentStore.bundle = content
                        LoginContentStore.api = api
                        blocker.applyConfig(
                            content.security.enabled,
                            content.security.tryCount,
                            content.security.blockMinutes,
                        )
                        renderContent(state.gateway.gateway, state.config?.name)
                        binding.bootProgress.visibility = View.GONE
                        binding.screenOffline.visibility = View.GONE
                        binding.screenLogin.visibility = View.VISIBLE
                        LoginTabs.bind(this@HotspotLoginActivity, LoginTabs.HOME)
                        refreshBlockUi()
                        if (blocker.isBlocked()) handler.post(blockTicker)
                    }
                }
            } finally {
                probing = false
            }
        }
    }

    private fun showOffline(title: String, detail: String) {
        binding.bootProgress.visibility = View.GONE
        binding.screenLogin.visibility = View.GONE
        binding.screenOffline.visibility = View.VISIBLE
        binding.offlineTitle.text = title
        binding.offlineDetail.text = detail
        LoginTabs.hide(this)
        HotspotSession.markLoggedOut()
    }

    private fun renderContent(gatewayHost: String, networkName: String?) {
        binding.brandName.text = content.brand.name.ifBlank {
            networkName?.takeIf { it.isNotBlank() } ?: "شبكة MATCHLINK"
        }
        RemoteImage.load(lifecycleScope, content.brand.logoUrl, binding.brandLogo)
        binding.newsTicker.setItems(content.ticker)
        refreshNetworkBar(gatewayHost)

        bindAds()

        val labels = mutableListOf<String>()
        val values = mutableListOf<String>()
        content.speeds.forEach {
            labels.add(it.name)
            values.add(it.value)
        }
        labels.add("كروت هوتسبوت")
        values.add(DomainFlag.SPEED_CARDS)
        binding.speedDropdown.setAdapter(spinnerAdapter(this, labels))
        binding.speedDropdown.tag = values to labels
        val saved = prefs.hotspotSpeed.ifBlank { DomainFlag.SPEED_CARDS }
        val idx = values.indexOfFirst { it == saved }.takeIf { it >= 0 }
            ?: content.speeds.indexOfFirst { it.default }.takeIf { it >= 0 }
            ?: values.lastIndex.coerceAtLeast(0)
        if (labels.isNotEmpty()) {
            binding.speedDropdown.setText(labels[idx.coerceIn(0, labels.lastIndex)], false)
        }
        binding.speedDropdown.setOnClickListener {
            scrollFormIntoView()
            binding.speedDropdown.showDropDown()
        }
        binding.speedDropdown.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) binding.speedDropdown.showDropDown()
        }

        if (content.externalAuth.enabled) {
            binding.guestLoginLink.visibility = View.VISIBLE
            binding.guestLoginLink.text = content.externalAuth.linkLabel
        } else {
            binding.guestLoginLink.visibility = View.GONE
        }
        hideLoginError()
    }

    private fun bindAds() {
        val ads = content.ads.filter { it.url.isNotBlank() }
        binding.adFlipper.removeAllViews()
        binding.adDots.removeAllViews()
        if (ads.isEmpty()) {
            binding.adBanner.visibility = View.GONE
            return
        }
        binding.adBanner.visibility = View.VISIBLE
        ads.take(8).forEachIndexed { index, ad ->
            val img = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                adjustViewBounds = false
                if (ad.link.isNotBlank()) {
                    setOnClickListener {
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ad.link))) }
                    }
                }
            }
            binding.adFlipper.addView(img)
            RemoteImage.load(lifecycleScope, ad.url, img, placeholderGone = false)
            val dot = View(this).apply {
                val size = (6 * resources.displayMetrics.density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginStart = 4
                    marginEnd = 4
                }
                setBackgroundColor(if (index == 0) 0xFF0EA5E9.toInt() else 0xFFE2E8F0.toInt())
            }
            binding.adDots.addView(dot)
        }
        binding.adFlipper.startFlipping()
    }

    private fun showLoginError(message: String) {
        binding.loginErrorAlert.visibility = View.VISIBLE
        binding.loginErrorMessage.text = message
        binding.loginStatus.visibility = View.GONE
        binding.loginStatus.text = ""
    }

    private fun hideLoginError() {
        binding.loginErrorAlert.visibility = View.GONE
        binding.loginStatus.visibility = View.GONE
        binding.loginStatus.text = ""
        binding.loginStatus.setTextColor(0xFF64748B.toInt())
    }

    private fun selectedSpeedValue(): String {
        @Suppress("UNCHECKED_CAST")
        val pair = binding.speedDropdown.tag as? Pair<List<String>, List<String>> ?: return ""
        val (values, labels) = pair
        val text = binding.speedDropdown.text?.toString().orEmpty()
        val idx = labels.indexOf(text)
        return values.getOrNull(idx).orEmpty()
    }

    private fun toggleGuestMode() {
        if (content.externalAuth.mode == "redirect" && content.externalAuth.remoteUrl.isNotBlank()) {
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(content.externalAuth.remoteUrl)))
            }
            return
        }
        guestMode = !guestMode
        if (guestMode) setPasswordFieldVisible(true)
        toast(if (guestMode) "وضع المشترك" else "وضع الكرت")
    }

    private fun setPasswordFieldVisible(visible: Boolean) {
        binding.passwordLayout.visibility = if (visible) View.VISIBLE else View.GONE
        binding.btnShowPassword.alpha = if (visible) 0.45f else 1f
        if (visible) scrollFormIntoView()
    }

    private fun bindFormScroll() {
        val fields = listOf(binding.inputCard, binding.inputPassword, binding.speedDropdown)
        fields.forEach { field ->
            field.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) scrollFormIntoView()
            }
            field.setOnClickListener { scrollFormIntoView() }
        }
    }

    private fun scrollFormIntoView() {
        val scroll = binding.screenLogin
        val target = binding.loginRow
        val run = Runnable {
            val content = scroll.getChildAt(0) ?: return@Runnable
            var y = target.top
            var parent = target.parent as? View
            while (parent != null && parent !== content) {
                y += parent.top
                parent = parent.parent as? View
            }
            val pad = (12 * resources.displayMetrics.density).toInt()
            val dest = (y + target.height - scroll.height + pad).coerceAtLeast(0)
            scroll.smoothScrollTo(0, dest)
        }
        scroll.post(run)
        scroll.postDelayed(run, 280)
    }

    private fun doLogin() {
        if (gatewayBase.isBlank()) {
            toast("لا توجد بوابة")
            return
        }
        if (blocker.isBlocked()) {
            refreshBlockUi()
            return
        }
        val user = binding.inputCard.text?.toString()?.trim().orEmpty()
        val pass = binding.inputPassword.text?.toString().orEmpty()
        if (user.isEmpty()) {
            toast("أدخل اسم المستخدم")
            return
        }
        val speed = selectedSpeedValue()
        val domain = DomainFlag.buildDomain(speed, binding.checkBlockUpdates.isChecked)
        prefs.rememberHotspot = binding.checkRemember.isChecked
        prefs.blockUpdates = binding.checkBlockUpdates.isChecked
        prefs.hotspotSpeed = speed
        prefs.hotspotUsername = user
        if (binding.checkRemember.isChecked) {
            prefs.hotspotPassword = pass
        }

        binding.btnHotspotLogin.isEnabled = false
        hideLoginError()
        binding.loginStatus.visibility = View.VISIBLE
        binding.loginStatus.text = "جارٍ تسجيل الدخول…"

        lifecycleScope.launch {
            val gw = live.zerolag.match.calltest.hotspot.GatewayResolver.resolve(this@HotspotLoginActivity)
                ?: run {
                    binding.btnHotspotLogin.isEnabled = true
                    binding.loginStatus.visibility = View.VISIBLE
                    binding.loginStatus.text = "انقطع الاتصال بالشبكة"
                    return@launch
                }

            if (guestMode && content.externalAuth.enabled && content.externalAuth.mode == "credentials") {
                val ctx = loginCtx ?: runCatching { sessionClient.fetchLoginContext(gw) }.getOrNull()
                val loginUrl = content.externalAuth.loginUrl
                if (loginUrl.isBlank() || api == null) {
                    binding.btnHotspotLogin.isEnabled = true
                    binding.loginStatus.visibility = View.VISIBLE
                    binding.loginStatus.text = "إعداد الدخول كمشترك غير مكتمل"
                    return@launch
                }
                api!!.subscriberLogin(
                    loginUrl = loginUrl,
                    username = user,
                    password = pass,
                    linkLogin = ctx?.linkLogin ?: gw.loginUrl,
                    linkOrig = ctx?.linkOrig.orEmpty(),
                    mac = ctx?.mac,
                ).onSuccess {
                    val again = networkProbe.probe(this@HotspotLoginActivity)
                    if (again is MatchNetworkState.OnMatchNetwork && again.loggedIn) {
                        prefs.saveCard(user, pass)
                        blocker.registerSuccess()
                        goHome()
                    } else {
                        finishLocalLogin(gw, user, pass, domain)
                    }
                }.onFailure {
                    blocker.registerFailure()
                    binding.btnHotspotLogin.isEnabled = true
                    showLoginError(it.message ?: "فشل دخول المشترك")
                    refreshBlockUi()
                    if (blocker.isBlocked()) handler.post(blockTicker)
                }
                return@launch
            }

            finishLocalLogin(gw, user, pass, domain)
        }
    }

    private suspend fun finishLocalLogin(
        gw: live.zerolag.match.calltest.hotspot.GatewayResolver.Result,
        user: String,
        pass: String,
        domain: String,
    ) {
        val result = sessionClient.login(gw, user, pass, domain)
        val confirmed = networkProbe.probe(this)
        binding.btnHotspotLogin.isEnabled = true
        if (confirmed is MatchNetworkState.OnMatchNetwork && confirmed.loggedIn) {
            prefs.saveCard(user, pass)
            blocker.registerSuccess()
            goHome()
            return
        }
        blocker.registerFailure()
        val reason = result.exceptionOrNull()?.message
            ?: "فشل تسجيل الدخول — الراوتر ما زال يعتبرك غير مسجّل"
        showLoginError(reason)
        refreshBlockUi()
        if (blocker.isBlocked()) handler.post(blockTicker)
    }

    private fun refreshBlockUi() {
        if (!blocker.isBlocked()) {
            binding.blockPanel.visibility = View.GONE
            binding.btnHotspotLogin.isEnabled = true
            return
        }
        val sec = (blocker.remainingMs() / 1000).toInt()
        binding.blockPanel.visibility = View.VISIBLE
        binding.blockPanel.text = "محظور مؤقتاً — متبقّي ${sec}ث"
        binding.btnHotspotLogin.isEnabled = false
    }

    private fun goHome() {
        CaptivePortalAck.notifyInternetReady(this)
        val user = listOf(
            HotspotSession.username,
            prefs.hotspotUsername,
            binding.inputCard.text?.toString()?.trim().orEmpty(),
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        startActivity(Intent(this, HomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            putExtra(HomeActivity.EXTRA_USERNAME, user)
        })
        finish()
    }

    private fun showCardHistory() {
        val history = prefs.cardHistory()
        if (history.isEmpty()) {
            toast("لا توجد كروت سابقة")
            return
        }
        val adapter = object : ArrayAdapter<Prefs.SavedCard>(this, R.layout.item_card_history, history) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: layoutInflater.inflate(R.layout.item_card_history, parent, false)
                val item = getItem(position) ?: return view
                view.findViewById<TextView>(R.id.cardUser).text = item.username
                val hint = view.findViewById<TextView>(R.id.cardHint)
                if (item.lastLoginAt > 0L) {
                    hint.text = formatCardLoginAt(item.lastLoginAt)
                    hint.visibility = View.VISIBLE
                } else {
                    hint.visibility = View.GONE
                }
                return view
            }
        }
        AlertDialog.Builder(this)
            .setTitle("الكروت السابقة")
            .setAdapter(adapter) { _, which ->
                val item = history.getOrNull(which) ?: return@setAdapter
                binding.inputCard.setText(item.username)
                binding.inputPassword.setText(item.password)
                if (item.password.isNotBlank()) setPasswordFieldVisible(true)
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun formatCardLoginAt(at: Long): String {
        val fmt = java.text.SimpleDateFormat("dd/MM/yyyy  HH:mm", java.util.Locale.US)
        return fmt.format(java.util.Date(at))
    }

    private fun refreshNetworkBar(gatewayHost: String? = null) {
        val host = gatewayHost ?: gatewayBase
            .removePrefix("http://").removePrefix("https://").substringBefore('/')
        NetworkBar.bind(binding.wifiMeter, binding.wifiSsid, binding.gatewayLabel, host.ifBlank { null })
    }

    private fun bindFooter() {
        val ver = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrDefault("")
        findViewById<TextView>(R.id.appFooter).text = "إصدار $ver  ·  تطوير م,محمد فؤاد"
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
