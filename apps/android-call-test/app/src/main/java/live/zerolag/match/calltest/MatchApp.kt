package live.zerolag.match.calltest

import android.app.Application
import android.content.Context
import live.zerolag.match.calltest.hotspot.HotspotCookies
import live.zerolag.match.calltest.hotspot.WifiJoinWatcher
import live.zerolag.match.calltest.locale.LocaleHelper
import live.zerolag.match.calltest.push.AndroidPushInbox
import live.zerolag.match.calltest.status.SessionNotify

class MatchApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        Prefs(this).purgeExpiredCards()
        SessionNotify.sync(this)
        AndroidPushInbox.start(this)
        WifiJoinWatcher.start(this)
    }
}
