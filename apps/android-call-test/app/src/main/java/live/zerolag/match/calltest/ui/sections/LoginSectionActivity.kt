package live.zerolag.match.calltest.ui.sections

import android.content.Intent
import android.os.Bundle
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.content.LoginContentStore
import live.zerolag.match.calltest.ui.RtlActivity
import live.zerolag.match.calltest.ui.contact.ContactPanel
import live.zerolag.match.calltest.status.SessionNotify
import live.zerolag.match.calltest.ui.login.LoginTabs
import live.zerolag.match.calltest.ui.logs.LogsPanel
import live.zerolag.match.calltest.ui.pricing.PricingPanel
import live.zerolag.match.calltest.ui.sales.SalesAgentsPanel
import live.zerolag.match.calltest.ui.settings.SettingsPanel
import live.zerolag.match.calltest.ui.widget.ServiceCards

/** صفحة قسم من تبويبات الدخول */
class LoginSectionActivity : RtlActivity() {
    private lateinit var titleView: TextView
    private lateinit var panel: LinearLayout
    private var kind: String = LoginTabs.SERVICES

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login_section)
        titleView = findViewById(R.id.sectionTitle)
        panel = findViewById(R.id.sectionPanel)
        findViewById<ImageButton>(R.id.btnSectionBack).setOnClickListener { finish() }
        LoginTabs.bind(this, intent.getStringExtra(EXTRA_KIND))
        val ver = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrDefault("")
        findViewById<TextView>(R.id.appFooter).text = "إصدار $ver  ·  تطوير م,محمد فؤاد"
        showKind(intent.getStringExtra(EXTRA_KIND) ?: LoginTabs.SERVICES)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        showKind(intent.getStringExtra(EXTRA_KIND) ?: kind)
    }

    fun showKind(next: String) {
        kind = next
        LoginTabs.highlight(this, kind)
        titleView.text = when (kind) {
            LoginTabs.PRICING -> "باقات الإنترنت"
            LoginTabs.SALES -> "نقاط المبيعات"
            LoginTabs.CONTACT -> "تواصل معنا"
            LoginTabs.LOGS -> "سجل التشخيص"
            LoginTabs.SETTINGS -> "الضبط"
            else -> "خدمات مجانية"
        }
        panel.removeAllViews()
        val content = LoginContentStore.bundle
        when (kind) {
            LoginTabs.PRICING -> PricingPanel.show(this, panel, content.packages)
            LoginTabs.SALES -> SalesAgentsPanel.show(this, panel, LoginContentStore.api, content.agents)
            LoginTabs.CONTACT -> ContactPanel.show(this, panel, content.contacts)
            LoginTabs.LOGS -> LogsPanel.show(this, panel)
            LoginTabs.SETTINGS -> SettingsPanel.show(this, panel)
            else -> ServiceCards.bind(this, panel, content.services)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == SessionNotify.PERM_REQ) SessionNotify.sync(this)
    }

    companion object {
        const val EXTRA_KIND = "kind"
    }
}
