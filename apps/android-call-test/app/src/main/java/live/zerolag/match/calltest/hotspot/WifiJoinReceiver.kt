package live.zerolag.match.calltest.hotspot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** إيقاظ مراقب الواي فاي عند تغيّر الشبكة حتى بعد خروج الواجهة. */
class WifiJoinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        WifiJoinWatcher.onBroadcast(context.applicationContext)
    }
}
