package live.zerolag.match.calltest

import android.app.Application
import android.content.Context
import live.zerolag.match.calltest.locale.LocaleHelper

class MatchApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }
}
