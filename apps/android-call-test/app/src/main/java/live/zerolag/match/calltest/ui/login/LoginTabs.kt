package live.zerolag.match.calltest.ui.login

import android.app.Activity
import android.content.Intent
import android.widget.ImageView
import android.widget.TextView
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.hotspot.HotspotSession
import live.zerolag.match.calltest.ui.sections.LoginSectionActivity
import live.zerolag.match.calltest.ui.status.HomeActivity

/** تبويبات سفلية مشتركة بين الدخول والجلسة */
object LoginTabs {
    const val SERVICES = "services"
    const val PRICING = "pricing"
    const val HOME = "home"
    const val SALES = "sales"
    const val CONTACT = "contact"

    fun bind(activity: Activity, selected: String? = null) {
        val tabs = activity.findViewById<android.view.View>(R.id.infoTabs) ?: return
        tabs.visibility = android.view.View.VISIBLE
        highlight(activity, selected)
        activity.findViewById<TextView>(R.id.tabServices).setOnClickListener { open(activity, SERVICES) }
        activity.findViewById<TextView>(R.id.tabPricing).setOnClickListener { open(activity, PRICING) }
        activity.findViewById<ImageView>(R.id.tabHome).setOnClickListener { open(activity, HOME) }
        activity.findViewById<TextView>(R.id.tabSales).setOnClickListener { open(activity, SALES) }
        activity.findViewById<TextView>(R.id.tabContact).setOnClickListener { open(activity, CONTACT) }
    }

    fun hide(activity: Activity) {
        activity.findViewById<android.view.View>(R.id.infoTabs)?.visibility = android.view.View.GONE
    }

    fun open(activity: Activity, kind: String) {
        if (kind == HOME) {
            openHome(activity)
            return
        }
        if (activity is LoginSectionActivity) {
            activity.showKind(kind)
            return
        }
        activity.startActivity(
            Intent(activity, LoginSectionActivity::class.java).apply {
                putExtra(LoginSectionActivity.EXTRA_KIND, kind)
            },
        )
    }

    private fun openHome(activity: Activity) {
        when {
            activity is HomeActivity -> return
            activity is HotspotLoginActivity && !HotspotSession.authenticated -> return
            HotspotSession.authenticated -> {
                activity.startActivity(
                    Intent(activity, HomeActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
                )
                if (activity is LoginSectionActivity) activity.finish()
            }
            else -> {
                activity.startActivity(
                    Intent(activity, HotspotLoginActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
                )
                if (activity !is HotspotLoginActivity) activity.finish()
            }
        }
    }

    fun highlight(activity: Activity, kind: String?) {
        fun apply(id: Int, tabId: String, filled: Boolean) {
            val view = activity.findViewById<TextView>(id) ?: return
            val selected = kind == tabId
            view.alpha = 1f
            when {
                filled && selected -> {
                    view.setBackgroundResource(R.drawable.bg_tab_filled)
                    view.setTextColor(0xFFFFFFFF.toInt())
                }
                filled -> {
                    view.setBackgroundResource(R.drawable.bg_tab_filled)
                    view.setTextColor(0xFFFFFFFF.toInt())
                    view.alpha = 0.45f
                }
                selected -> {
                    view.setBackgroundResource(R.drawable.bg_tab_underline)
                    view.setTextColor(0xFF0EA5E9.toInt())
                }
                else -> {
                    view.background = null
                    view.setTextColor(0xFF64748B.toInt())
                }
            }
        }
        apply(R.id.tabServices, SERVICES, true)
        apply(R.id.tabPricing, PRICING, false)
        apply(R.id.tabSales, SALES, false)
        apply(R.id.tabContact, CONTACT, false)

        val home = activity.findViewById<ImageView>(R.id.tabHome) ?: return
        val homeOn = kind == HOME || kind == null
        if (homeOn) {
            home.setBackgroundResource(R.drawable.bg_tab_filled)
            home.setColorFilter(0xFFFFFFFF.toInt())
            home.alpha = 1f
        } else {
            home.background = null
            home.setColorFilter(0xFF64748B.toInt())
            home.alpha = 1f
        }
    }
}
