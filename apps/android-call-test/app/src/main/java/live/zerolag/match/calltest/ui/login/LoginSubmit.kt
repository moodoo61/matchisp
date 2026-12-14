package live.zerolag.match.calltest.ui.login

import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import live.zerolag.match.calltest.hotspot.DomainFlag
import live.zerolag.match.calltest.hotspot.GatewayResolver
import live.zerolag.match.calltest.hotspot.MatchNetworkState
import live.zerolag.match.calltest.log.AppLog
import live.zerolag.match.calltest.secure.L2tpSettings
import live.zerolag.match.calltest.secure.SecureLink

/** تنفيذ تسجيل الدخول: هوتسبوت / مشترك / اتصال آمن */
internal object LoginSubmit {
    fun fromForm(act: HotspotLoginActivity) {
        submit(
            act = act,
            user = act.binding.inputCard.text?.toString()?.trim().orEmpty(),
            pass = act.binding.inputPassword.text?.toString().orEmpty(),
            secure = act.binding.checkSecureLink.isChecked,
            blockUpdates = act.binding.checkBlockUpdates.isChecked,
        )
    }

    fun submit(
        act: HotspotLoginActivity,
        user: String,
        pass: String,
        secure: Boolean,
        blockUpdates: Boolean,
    ) {
        LoginFormUi.hideKeyboard(act)
        if (act.blocker.isBlocked()) {
            LoginFormUi.refreshBlock(act)
            return
        }
        if (user.isEmpty()) {
            Toast.makeText(act, "أدخل اسم المستخدم", Toast.LENGTH_SHORT).show()
            return
        }
        val speed = LoginPageContent.selectedSpeed(act).ifBlank { act.prefs.hotspotSpeed }
        val domain = DomainFlag.buildDomain(speed, blockUpdates)
        val remember = act.binding.checkRemember.isChecked && !secure
        act.prefs.rememberHotspot = remember
        act.prefs.blockUpdates = blockUpdates
        act.prefs.secureLink = secure
        act.prefs.hotspotSpeed = speed
        act.prefs.hotspotUsername = user
        if (!remember) {
            live.zerolag.match.calltest.hotspot.HotspotCookies.clear(act)
        }

        if (secure) {
            LoginFormUi.setConnecting(act, true)
            startSecure(act, user, pass)
            return
        }
        if (act.gatewayBase.isBlank()) {
            Toast.makeText(act, "لا توجد بوابة", Toast.LENGTH_SHORT).show()
            return
        }
        LoginFormUi.setConnecting(act, true)
        act.lifecycleScope.launch { hotspot(act, user, pass, domain) }
    }

    fun onVpnPrepared(act: HotspotLoginActivity, granted: Boolean) {
        val pending = act.pendingSecure ?: return
        act.pendingSecure = null
        if (!granted) {
            LoginFormUi.setConnecting(act, false)
            LoginFormUi.showError(act, "يلزم السماح بالاتصال الآمن")
            return
        }
        connectSecure(act, pending.first, pending.second, pending.third)
    }

    private fun startSecure(act: HotspotLoginActivity, user: String, pass: String) {
        val settings = L2tpSettings(act.prefs.l2tpHost, act.prefs.l2tpPort)
        if (!settings.ready) {
            LoginFormUi.setConnecting(act, false)
            LoginFormUi.showError(act, "دومين الاتصال الآمن غير مضبوط في match-config.json (l2tpHost)")
            return
        }
        val prepare = SecureLink.prepareIntent(act)
        if (prepare != null) {
            act.pendingSecure = Triple(user, pass, settings)
            act.startVpnPrepare(prepare)
            return
        }
        connectSecure(act, user, pass, settings)
    }

    private fun connectSecure(
        act: HotspotLoginActivity,
        user: String,
        pass: String,
        settings: L2tpSettings,
    ) {
        AppLog.i("l2tp", "طلب اتصال آمن host=${settings.host}")
        act.lifecycleScope.launch {
            val result = SecureLink.connect(act, settings, user, pass)
            LoginFormUi.setConnecting(act, false)
            if (result.isSuccess) {
                act.prefs.saveCard(user, pass, "l2tp")
                act.blocker.registerSuccess()
                act.goHome()
            } else {
                act.blocker.registerFailure()
                LoginFormUi.showError(act, result.exceptionOrNull()?.message ?: "فشل الاتصال الآمن")
                LoginFormUi.refreshBlock(act)
                if (act.blocker.isBlocked()) act.handler.post(act.blockTicker)
            }
        }
    }

    private suspend fun hotspot(
        act: HotspotLoginActivity,
        user: String,
        pass: String,
        domain: String,
    ) {
        val gw = GatewayResolver.resolve(act) ?: run {
            LoginFormUi.setConnecting(act, false)
            LoginFormUi.showError(act, "انقطع الاتصال بالشبكة")
            return
        }
        if (act.guestMode && act.content.externalAuth.enabled && act.content.externalAuth.mode == "credentials") {
            val ctx = act.loginCtx ?: runCatching { act.sessionClient.fetchLoginContext(gw) }.getOrNull()
            val loginUrl = act.content.externalAuth.loginUrl
            val api = act.api
            if (loginUrl.isBlank() || api == null) {
                LoginFormUi.setConnecting(act, false)
                LoginFormUi.showError(act, "إعداد الدخول كمشترك غير مكتمل")
                return
            }
            val sub = api.subscriberLogin(
                loginUrl = loginUrl,
                username = user,
                password = pass,
                linkLogin = ctx?.linkLogin ?: gw.loginUrl,
                linkOrig = ctx?.linkOrig.orEmpty(),
                mac = ctx?.mac,
            )
            if (sub.isSuccess) {
                val again = act.networkProbe.probe(act)
                if (again is MatchNetworkState.OnMatchNetwork && again.loggedIn) {
                    act.prefs.saveCard(user, pass)
                    keepCookie(act)
                    act.blocker.registerSuccess()
                    act.goHome()
                } else {
                    finishLocal(act, gw, user, pass, domain)
                }
            } else {
                act.blocker.registerFailure()
                LoginFormUi.setConnecting(act, false)
                LoginFormUi.showError(act, sub.exceptionOrNull()?.message ?: "فشل دخول المشترك")
                LoginFormUi.refreshBlock(act)
                if (act.blocker.isBlocked()) act.handler.post(act.blockTicker)
            }
            return
        }
        finishLocal(act, gw, user, pass, domain)
    }

    private suspend fun finishLocal(
        act: HotspotLoginActivity,
        gw: GatewayResolver.Result,
        user: String,
        pass: String,
        domain: String,
    ) {
        val result = act.sessionClient.login(gw, user, pass, domain, remember = act.prefs.rememberHotspot)
        val confirmed = act.networkProbe.probe(act)
        LoginFormUi.setConnecting(act, false)
        if (confirmed is MatchNetworkState.OnMatchNetwork && confirmed.loggedIn) {
            act.prefs.saveCard(user, pass)
            keepCookie(act)
            act.blocker.registerSuccess()
            act.goHome()
            return
        }
        act.blocker.registerFailure()
        val reason = result.exceptionOrNull()?.message
            ?: "فشل تسجيل الدخول — الراوتر ما زال يعتبرك غير مسجّل"
        LoginFormUi.showError(act, reason)
        LoginFormUi.refreshBlock(act)
        if (act.blocker.isBlocked()) act.handler.post(act.blockTicker)
    }

    private fun keepCookie(act: HotspotLoginActivity) {
        if (!act.prefs.rememberHotspot) return
        live.zerolag.match.calltest.hotspot.HotspotCookies.persist(act)
    }
}
