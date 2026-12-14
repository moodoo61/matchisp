package live.zerolag.match.calltest.ui.login

import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.Toast
import live.zerolag.match.calltest.hotspot.HotspotSession
import live.zerolag.match.calltest.status.SessionNotify
import live.zerolag.match.calltest.ui.widget.Ime

/** شاشات نموذج الدخول: نموذج / غير متصل / أخطاء / حظر */
internal object LoginFormUi {
    fun bind(act: HotspotLoginActivity) {
        val b = act.binding
        b.checkRemember.visibility = View.VISIBLE
        OptionHint.bind(
            b.checkRemember,
            OptionHint.REMEMBER,
            "تذكرني",
            "هذا الخيار يقوم بحفظ رقم الكرت ليتم تسجيل الدخول بشكل تلقائي في الاتصال التالي",
        )
        OptionHint.bind(
            b.checkBlockUpdates,
            OptionHint.UPDATES,
            "إيقاف التحديثات",
            "هذا الخيار يقوم بمنع عمليات التحديث التلقائية للتطبيقات",
        )
        OptionHint.bind(
            b.checkSecureLink,
            OptionHint.SECURE,
            "اتصال آمن",
            "هذا الخيار يوفر عملية اتصال أمنه لحماية كروتك من السرقه او سرعة عنوان MAC الخاص بهاتفك",
        )
        b.btnShowPassword.setOnClickListener {
            setPasswordVisible(act, b.passwordLayout.visibility != View.VISIBLE)
        }
        val fields = listOf(b.inputCard, b.inputPassword, b.speedDropdown)
        fields.forEach { field ->
            field.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) scrollFormIntoView(act)
            }
            field.setOnClickListener { scrollFormIntoView(act) }
        }
    }

    fun showLoginForm(act: HotspotLoginActivity) {
        val b = act.binding
        b.bootProgress.visibility = View.GONE
        b.screenOffline.visibility = View.GONE
        b.screenLogin.visibility = View.VISIBLE
        LoginTabs.bind(act, LoginTabs.HOME)
        refreshBlock(act)
        if (act.blocker.isBlocked()) act.handler.post(act.blockTicker)
    }

    fun showOffline(act: HotspotLoginActivity, title: String, detail: String) {
        live.zerolag.match.calltest.hotspot.MatchPresence.onMatch = false
        SessionNotify.sync(act)
        val b = act.binding
        b.bootProgress.visibility = View.GONE
        b.screenLogin.visibility = View.GONE
        b.screenOffline.visibility = View.VISIBLE
        b.offlineTitle.text = title
        b.offlineDetail.text = detail
        LoginTabs.hide(act)
        HotspotSession.markLoggedOut()
    }

    fun showError(act: HotspotLoginActivity, message: String) {
        val b = act.binding
        b.loginErrorAlert.visibility = View.VISIBLE
        b.loginErrorMessage.text = message
        b.loginStatus.visibility = View.GONE
        b.loginStatus.text = ""
    }

    fun hideError(act: HotspotLoginActivity) {
        val b = act.binding
        b.loginErrorAlert.visibility = View.GONE
        b.loginStatus.visibility = View.GONE
        b.loginStatus.text = ""
        b.loginStatus.setTextColor(0xFF64748B.toInt())
    }

    fun setConnecting(act: HotspotLoginActivity, connecting: Boolean) {
        val b = act.binding
        b.btnHotspotLogin.isEnabled = !connecting
        b.btnHotspotLogin.text = if (connecting) "جارٍ الاتصال…" else "تسجيل الدخول"
        if (connecting) {
            hideError(act)
            b.loginStatus.visibility = View.GONE
        }
    }

    fun refreshBlock(act: HotspotLoginActivity) {
        val b = act.binding
        if (!act.blocker.isBlocked()) {
            b.blockPanel.visibility = View.GONE
            setConnecting(act, false)
            return
        }
        val sec = (act.blocker.remainingMs() / 1000).toInt()
        b.blockPanel.visibility = View.VISIBLE
        b.blockPanel.text = "محظور مؤقتاً — متبقّي ${sec}ث"
        setConnecting(act, false)
        b.btnHotspotLogin.isEnabled = false
    }

    fun toggleGuest(act: HotspotLoginActivity) {
        val ext = act.content.externalAuth
        if (ext.mode == "redirect" && ext.remoteUrl.isNotBlank()) {
            runCatching { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ext.remoteUrl))) }
            return
        }
        act.guestMode = !act.guestMode
        if (act.guestMode) setPasswordVisible(act, true)
        Toast.makeText(
            act,
            if (act.guestMode) "وضع المشترك" else "وضع الكرت",
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun setPasswordVisible(act: HotspotLoginActivity, visible: Boolean) {
        val b = act.binding
        b.passwordLayout.visibility = if (visible) View.VISIBLE else View.GONE
        b.btnShowPassword.alpha = if (visible) 0.45f else 1f
        if (visible) scrollFormIntoView(act)
    }

    fun hideKeyboard(act: HotspotLoginActivity) {
        Ime.hide(act)
    }

    fun scrollFormIntoView(act: HotspotLoginActivity) {
        val scroll = act.binding.screenLogin
        val target = act.binding.loginRow
        val run = Runnable {
            val content = scroll.getChildAt(0) ?: return@Runnable
            var y = target.top
            var parent = target.parent as? View
            while (parent != null && parent !== content) {
                y += parent.top
                parent = parent.parent as? View
            }
            val pad = (12 * act.resources.displayMetrics.density).toInt()
            val dest = (y + target.height - scroll.height + pad).coerceAtLeast(0)
            scroll.smoothScrollTo(0, dest)
        }
        scroll.post(run)
        scroll.postDelayed(run, 280)
    }
}
