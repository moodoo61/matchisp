package live.zerolag.match.calltest.ui.services

import android.app.Activity
import android.content.Intent
import android.widget.Toast

object ServiceLauncher {
    fun open(activity: Activity, rawUrl: String, title: String = "") {
        val url = normalize(rawUrl)
        if (url == null) {
            Toast.makeText(activity, "لا يوجد رابط لهذه الخدمة", Toast.LENGTH_SHORT).show()
            return
        }
        activity.startActivity(
            Intent(activity, ServiceWebActivity::class.java).apply {
                putExtra(ServiceWebActivity.EXTRA_URL, url)
                putExtra(ServiceWebActivity.EXTRA_TITLE, title)
            },
        )
    }

    fun normalize(raw: String): String? {
        val s = raw.trim()
        if (s.isBlank()) return null
        return when {
            s.startsWith("http://") || s.startsWith("https://") -> s
            s.startsWith("//") -> "http:$s"
            else -> "http://$s"
        }
    }
}
