package live.zerolag.match.calltest.ui.settings

import android.view.LayoutInflater
import android.view.View
import android.widget.AutoCompleteTextView
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.textfield.TextInputLayout
import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.status.SessionNotify
import live.zerolag.match.calltest.ui.widget.spinnerAdapter

object SettingsPanel {
    private val periods = listOf(
        1 to "يوم",
        3 to "3 أيام",
        7 to "أسبوع",
        14 to "أسبوعان",
        30 to "شهر",
    )

    fun show(activity: AppCompatActivity, panel: LinearLayout) {
        panel.removeAllViews()
        val view = LayoutInflater.from(activity).inflate(R.layout.view_settings_panel, panel, false)
        val prefs = Prefs(activity)

        val switchPurge = view.findViewById<SwitchCompat>(R.id.switchCardPurge)
        val periodLayout = view.findViewById<TextInputLayout>(R.id.purgePeriodLayout)
        val period = view.findViewById<AutoCompleteTextView>(R.id.purgePeriod)
        switchPurge.isChecked = prefs.cardPurgeEnabled
        periodLayout.isEnabled = prefs.cardPurgeEnabled
        period.setAdapter(spinnerAdapter(activity, periods.map { it.second }))
        val selected = periods.firstOrNull { it.first == prefs.cardPurgeDays } ?: periods[2]
        period.setText(selected.second, false)
        switchPurge.setOnCheckedChangeListener { _, on ->
            prefs.cardPurgeEnabled = on
            periodLayout.isEnabled = on
            if (on) prefs.purgeExpiredCards()
        }
        period.setOnItemClickListener { _, _, index, _ ->
            prefs.cardPurgeDays = periods.getOrNull(index)?.first ?: 7
            prefs.purgeExpiredCards()
        }

        val switchNotify = view.findViewById<SwitchCompat>(R.id.switchNotifyBar)
        val rows = listOf(
            FlagRow(
                view.findViewById(R.id.rowStatus),
                R.drawable.ic_bar_on,
                "الحالة",
                "أيقونة الاتصال: متصل أو آمن أو غير متصل",
                prefs.notifyShowStatus,
            ) { prefs.notifyShowStatus = it },
            FlagRow(
                view.findViewById(R.id.rowSsid),
                R.drawable.ic_bar_wifi,
                "الواي فاي",
                "اسم شبكة الواي فاي الحالية",
                prefs.notifyShowSsid,
            ) { prefs.notifyShowSsid = it },
            FlagRow(
                view.findViewById(R.id.rowDuration),
                R.drawable.ic_pkg_time,
                "المدة",
                "زمن الجلسة منذ تسجيل الدخول",
                prefs.notifyShowTime,
            ) { prefs.notifyShowTime = it },
            FlagRow(
                view.findViewById(R.id.rowRemainTime),
                R.drawable.ic_bar_remain_time,
                "تبقّي وقت",
                "الوقت المتبقي للكرت أو الباقة",
                prefs.notifyShowRemainTime,
            ) { prefs.notifyShowRemainTime = it },
            FlagRow(
                view.findViewById(R.id.rowDownload),
                R.drawable.ic_pkg_download,
                "التحميل",
                "حجم البيانات المستهلكة في الجلسة",
                prefs.notifyShowBytes,
            ) { prefs.notifyShowBytes = it },
            FlagRow(
                view.findViewById(R.id.rowRemainData),
                R.drawable.ic_bar_remain_data,
                "تبقّي بيانات",
                "الرصيد المتبقي من التحميل",
                prefs.notifyShowRemainBytes,
            ) { prefs.notifyShowRemainBytes = it },
            FlagRow(
                view.findViewById(R.id.rowSpeed),
                R.drawable.ic_bar_speed,
                "السرعة",
                "سرعة نقل البيانات الحالية من الجهاز",
                prefs.notifyShowSpeed,
            ) { prefs.notifyShowSpeed = it },
        )
        switchNotify.isChecked = prefs.notifyBarEnabled
        rows.forEach { bindRow(activity, it, prefs.notifyBarEnabled) }
        switchNotify.setOnCheckedChangeListener { _, on ->
            prefs.notifyBarEnabled = on
            rows.forEach { it.root.alpha = if (on) 1f else 0.45f }
            rows.forEach { it.check.isEnabled = on }
            if (on) SessionNotify.requestAndStart(activity) else SessionNotify.stop(activity)
        }

        panel.addView(view)
    }

    private fun bindRow(activity: AppCompatActivity, row: FlagRow, enabled: Boolean) {
        row.check.isChecked = row.checked
        row.check.isEnabled = enabled
        row.root.alpha = if (enabled) 1f else 0.45f
        row.icon.setImageResource(row.iconRes)
        row.icon.setColorFilter(0xFF0EA5E9.toInt())
        row.title.text = row.titleText
        row.hint.text = row.hintText
        row.root.setOnClickListener {
            if (!row.check.isEnabled) return@setOnClickListener
            row.check.isChecked = !row.check.isChecked
        }
        row.check.setOnCheckedChangeListener { _, on ->
            row.save(on)
            SessionNotify.sync(activity)
        }
    }

    private class FlagRow(
        val root: View,
        val iconRes: Int,
        val titleText: String,
        val hintText: String,
        val checked: Boolean,
        val save: (Boolean) -> Unit,
    ) {
        val check: CheckBox = root.findViewById(R.id.flagCheck)
        val icon: ImageView = root.findViewById(R.id.flagIcon)
        val title: TextView = root.findViewById(R.id.flagTitle)
        val hint: TextView = root.findViewById(R.id.flagHint)
    }
}
