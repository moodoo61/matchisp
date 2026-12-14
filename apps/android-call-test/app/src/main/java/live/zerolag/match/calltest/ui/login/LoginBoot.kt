package live.zerolag.match.calltest.ui.login

import android.view.View
import live.zerolag.match.calltest.content.LoginContentBundle
import live.zerolag.match.calltest.content.LoginContentStore
import live.zerolag.match.calltest.content.MatchApiLocator
import live.zerolag.match.calltest.content.PublicLoginApi
import live.zerolag.match.calltest.hotspot.HotspotSession
import live.zerolag.match.calltest.hotspot.MatchNetworkState
import live.zerolag.match.calltest.push.NetworkEventNotify
import live.zerolag.match.calltest.secure.SecureSession
import live.zerolag.match.calltest.status.SessionNotify

/** إقلاع شاشة الدخول: فحص الشبكة ثم النموذج — دون تذكرني */
internal object LoginBoot {
    suspend fun run(act: HotspotLoginActivity) {
        if (SecureSession.connected) {
            act.goHome()
            return
        }
        when (val state = act.networkProbe.probe(act)) {
            is MatchNetworkState.NoNetwork -> LoginFormUi.showOffline(
                act,
                "غير متصل بشبكة",
                "اتصل بشبكة الهوتسبوت ثم أعد المحاولة",
            )
            is MatchNetworkState.GatewayOnly -> LoginFormUi.showOffline(
                act,
                "شبكة غير معرّفة كـ Match",
                state.reason + "\nضع match-config.json و api.json على الراوتر.",
            )
            is MatchNetworkState.OnMatchNetwork -> onMatch(act, state)
        }
    }

    fun prepareBootUi(act: HotspotLoginActivity) {
        if (act.binding.screenLogin.visibility == View.VISIBLE) return
        act.binding.bootProgress.visibility = View.VISIBLE
        act.binding.screenLogin.visibility = View.GONE
        act.binding.screenOffline.visibility = View.GONE
        LoginTabs.hide(act)
    }

    private suspend fun onMatch(act: HotspotLoginActivity, state: MatchNetworkState.OnMatchNetwork) {
        act.gatewayBase = state.gateway.baseUrl
        act.gatewayLoginUrl = state.gateway.loginUrl
        live.zerolag.match.calltest.hotspot.MatchPresence.onMatch = true
        SessionNotify.sync(act)
        val apiBase = MatchApiLocator.resolve(act.prefs, state.config)
        NetworkEventNotify.prefetch(act, apiBase)
        if (state.loggedIn) {
            HotspotSession.markLoggedIn(
                state.gateway.gateway,
                state.gateway.baseUrl,
                state.username?.takeIf { it.isNotBlank() }
                    ?: HotspotSession.username.takeIf { it.isNotBlank() }
                    ?: act.prefs.hotspotUsername,
            )
            act.goHome()
            return
        }
        loadContent(act, state, apiBase)
        LoginFormUi.showLoginForm(act)
    }

    private suspend fun loadContent(
        act: HotspotLoginActivity,
        state: MatchNetworkState.OnMatchNetwork,
        apiBase: String,
    ) {
        act.loginCtx = runCatching { act.sessionClient.fetchLoginContext(state.gateway) }.getOrNull()
        act.api = PublicLoginApi(apiBase)
        act.content = runCatching { act.api!!.loadAll() }.getOrDefault(LoginContentBundle())
        LoginContentStore.bundle = act.content
        LoginContentStore.api = act.api
        act.blocker.applyConfig(
            act.content.security.enabled,
            act.content.security.tryCount,
            act.content.security.blockMinutes,
        )
        LoginPageContent.render(act, state.gateway.gateway, state.config?.name)
    }
}
