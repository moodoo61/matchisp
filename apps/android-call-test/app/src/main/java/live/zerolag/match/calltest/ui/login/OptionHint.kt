package live.zerolag.match.calltest.ui.login

import android.content.Context
import android.widget.CheckBox
import androidx.appcompat.app.AlertDialog
import live.zerolag.match.calltest.Prefs

/** نافذة شرح لخيار الدخول — تُخفى لكل خيار على حدة */
object OptionHint {
    const val REMEMBER = "remember"
    const val UPDATES = "updates"
    const val SECURE = "secure"

    fun bind(box: CheckBox, key: String, title: String, body: String) {
        box.setOnClickListener {
            val prefs = Prefs(box.context)
            if (prefs.hintSkipped(key)) return@setOnClickListener
            show(box.context, prefs, key, title, body)
        }
    }

    private fun show(context: Context, prefs: Prefs, key: String, title: String, body: String) {
        AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(body)
            .setPositiveButton("حسناً", null)
            .setNeutralButton("عدم عرض التعليمات مرة أخرى") { _, _ ->
                prefs.skipHint(key)
            }
            .show()
    }
}
