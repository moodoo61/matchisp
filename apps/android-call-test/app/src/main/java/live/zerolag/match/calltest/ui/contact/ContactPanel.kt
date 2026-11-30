package live.zerolag.match.calltest.ui.contact

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.content.ContactItem
import live.zerolag.match.calltest.ui.widget.SectionCardStyle

object ContactPanel {
    fun show(activity: AppCompatActivity, panel: LinearLayout, contacts: List<ContactItem>) {
        panel.removeAllViews()
        if (contacts.isEmpty()) {
            panel.addView(TextView(activity).apply {
                text = "لا توجد وسائل تواصل"
                setTextColor(0xFF94A3B8.toInt())
            })
            return
        }
        contacts.forEachIndexed { index, item ->
            panel.addView(card(activity, panel, item, index))
        }
    }

    private fun card(
        activity: AppCompatActivity,
        parent: LinearLayout,
        item: ContactItem,
        index: Int,
    ): View {
        val view = LayoutInflater.from(activity).inflate(R.layout.item_contact_card, parent, false)
        SectionCardStyle.paint(view, view.findViewById(R.id.contactStripe), index)
        val title = item.display.ifBlank { item.contactType }.ifBlank { "تواصل" }
        view.findViewById<TextView>(R.id.contactDisplay).text = title
        val valueView = view.findViewById<TextView>(R.id.contactValue)
        if (item.value.isNotBlank()) {
            valueView.text = item.value
            valueView.visibility = View.VISIBLE
        } else {
            valueView.visibility = View.GONE
        }
        val notes = view.findViewById<TextView>(R.id.contactNotes)
        if (item.notes.isNotBlank()) {
            notes.text = item.notes
            notes.visibility = View.VISIBLE
        } else {
            notes.visibility = View.GONE
        }
        view.setOnClickListener { open(activity, item.value) }
        return view
    }

    private fun open(activity: AppCompatActivity, raw: String) {
        val value = raw.trim()
        if (value.isBlank()) return
        val intent = when {
            value.startsWith("http://") || value.startsWith("https://") ->
                Intent(Intent.ACTION_VIEW, Uri.parse(value))
            value.startsWith("mailto:") -> Intent(Intent.ACTION_VIEW, Uri.parse(value))
            value.contains("@") -> Intent(Intent.ACTION_VIEW, Uri.parse("mailto:$value"))
            value.startsWith("wa.me") || value.contains("whatsapp") ->
                Intent(Intent.ACTION_VIEW, Uri.parse(if (value.startsWith("http")) value else "https://$value"))
            value.matches(Regex("^[+0-9].*")) ->
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$value"))
            else -> null
        } ?: return
        runCatching { activity.startActivity(intent) }
    }
}
