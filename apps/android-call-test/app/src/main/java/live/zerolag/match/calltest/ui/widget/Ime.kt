package live.zerolag.match.calltest.ui.widget

import android.app.Activity
import android.view.inputmethod.InputMethodManager

object Ime {
    fun hide(activity: Activity) {
        val view = activity.currentFocus ?: activity.window.decorView
        val imm = activity.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
        view.clearFocus()
    }
}
