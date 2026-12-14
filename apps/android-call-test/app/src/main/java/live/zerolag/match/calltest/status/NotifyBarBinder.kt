package live.zerolag.match.calltest.status

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.view.View
import android.widget.RemoteViews
import androidx.appcompat.content.res.AppCompatResources
import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.hotspot.HotspotSession
import live.zerolag.match.calltest.secure.SecureSession

/** يبني محتوى شريط الإشعار: أيقونة + قيمة قصيرة */
object NotifyBarBinder {
    fun bind(context: Context, prefs: Prefs): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notify_session_bar)
        val statusIcon = when {
            SecureSession.connected -> R.drawable.ic_opt_shield
            HotspotSession.authenticated -> R.drawable.ic_bar_on
            else -> R.drawable.ic_bar_off
        }
        cell(
            context, views, prefs.notifyShowStatus,
            R.id.cellStatus, R.id.iconStatus, statusIcon, R.id.textStatus,
            SessionLive.statusLabel(),
        )
        cell(
            context, views, prefs.notifyShowSsid,
            R.id.cellSsid, R.id.iconSsid, R.drawable.ic_bar_wifi, R.id.textSsid,
            SessionLive.ssidLabel(context),
        )
        cell(
            context, views, prefs.notifyShowTime,
            R.id.cellDuration, R.id.iconDuration, R.drawable.ic_pkg_time, R.id.textDuration,
            SessionLive.durationLabel(),
        )
        cell(
            context, views, prefs.notifyShowRemainTime,
            R.id.cellRemainTime, R.id.iconRemainTime, R.drawable.ic_bar_remain_time, R.id.textRemainTime,
            SessionLive.remainTimeLabel(),
        )
        cell(
            context, views, prefs.notifyShowBytes,
            R.id.cellDownload, R.id.iconDownload, R.drawable.ic_pkg_download, R.id.textDownload,
            SessionLive.downloadLabel(),
        )
        cell(
            context, views, prefs.notifyShowRemainBytes,
            R.id.cellRemainData, R.id.iconRemainData, R.drawable.ic_bar_remain_data, R.id.textRemainData,
            SessionLive.remainBytesLabel(),
        )
        cell(
            context, views, prefs.notifyShowSpeed,
            R.id.cellSpeed, R.id.iconSpeed, R.drawable.ic_bar_speed, R.id.textSpeed,
            DeviceTraffic.speedLabel,
        )
        return views
    }

    fun fallbackText(context: Context, prefs: Prefs): String {
        val parts = mutableListOf<String>()
        if (prefs.notifyShowSsid) parts += SessionLive.ssidLabel(context)
        if (prefs.notifyShowTime) parts += SessionLive.durationLabel()
        if (prefs.notifyShowRemainTime) parts += SessionLive.remainTimeLabel()
        if (prefs.notifyShowBytes) parts += SessionLive.downloadLabel()
        if (prefs.notifyShowRemainBytes) parts += SessionLive.remainBytesLabel()
        if (prefs.notifyShowSpeed) parts += DeviceTraffic.speedLabel
        return parts.joinToString("  ")
    }

    private fun cell(
        context: Context,
        views: RemoteViews,
        show: Boolean,
        cellId: Int,
        iconId: Int,
        iconRes: Int,
        textId: Int,
        text: String?,
    ) {
        if (!show) {
            views.setViewVisibility(cellId, View.GONE)
            return
        }
        views.setViewVisibility(cellId, View.VISIBLE)
        views.setImageViewBitmap(iconId, bitmap(context, iconRes))
        if (textId != 0) {
            views.setTextViewText(textId, text.orEmpty().ifBlank { "-" })
            views.setTextColor(textId, 0xFFFFFFFF.toInt())
        }
    }

    private fun bitmap(context: Context, res: Int): Bitmap {
        val size = (14 * context.resources.displayMetrics.density).toInt().coerceAtLeast(14)
        val d = AppCompatResources.getDrawable(context, res)?.mutate()
            ?: return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        d.colorFilter = PorterDuffColorFilter(0xFFFFFFFF.toInt(), PorterDuff.Mode.SRC_IN)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        d.setBounds(0, 0, size, size)
        d.draw(canvas)
        return bmp
    }
}
