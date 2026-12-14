package live.zerolag.match.calltest.ui.login

import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** اختيار كرت سابق من السجل */
internal object LoginCardPicker {
    fun show(act: HotspotLoginActivity) {
        act.prefs.purgeExpiredCards()
        val history = act.prefs.cardHistory()
        if (history.isEmpty()) {
            Toast.makeText(act, "لا توجد كروت سابقة", Toast.LENGTH_SHORT).show()
            return
        }
        val adapter = object : ArrayAdapter<Prefs.SavedCard>(act, R.layout.item_card_history, history) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: act.layoutInflater.inflate(R.layout.item_card_history, parent, false)
                val item = getItem(position) ?: return view
                view.findViewById<TextView>(R.id.cardUser).text = item.username
                val viaH = view.findViewById<TextView>(R.id.cardViaH)
                val viaShield = view.findViewById<android.widget.ImageView>(R.id.cardViaShield)
                if (item.secure) {
                    viaH.visibility = View.INVISIBLE
                    viaShield.visibility = View.VISIBLE
                    viaShield.setColorFilter(0xFF0EA5E9.toInt())
                } else {
                    viaH.visibility = View.VISIBLE
                    viaShield.visibility = View.INVISIBLE
                }
                val hint = view.findViewById<TextView>(R.id.cardHint)
                hint.visibility = View.VISIBLE
                hint.text = if (item.lastLoginAt > 0L) formatAt(item.lastLoginAt) else "—"
                return view
            }
        }
        AlertDialog.Builder(act)
            .setTitle("الكروت السابقة")
            .setAdapter(adapter) { _, which ->
                val item = history.getOrNull(which) ?: return@setAdapter
                act.binding.inputCard.setText(item.username)
                act.binding.inputPassword.setText(item.password)
                act.binding.checkSecureLink.isChecked = item.secure
                if (item.password.isNotBlank()) LoginFormUi.setPasswordVisible(act, true)
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun formatAt(at: Long): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy  HH:mm", Locale.US)
        return fmt.format(Date(at))
    }
}
