package live.zerolag.match.calltest.ui.more

import android.app.Activity
import android.view.Gravity
import android.view.View
import androidx.appcompat.widget.PopupMenu
import live.zerolag.match.calltest.ui.login.LoginTabs

/** قائمة زر المزيد: السجلات والضبط */
object MoreMenu {
    fun show(activity: Activity, anchor: View) {
        PopupMenu(activity, anchor, Gravity.END).apply {
            menu.add(0, 1, 0, "السجلات")
            menu.add(0, 2, 1, "الضبط")
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> LoginTabs.open(activity, LoginTabs.LOGS)
                    2 -> LoginTabs.open(activity, LoginTabs.SETTINGS)
                }
                true
            }
            show()
        }
    }
}
