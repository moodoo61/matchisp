package live.zerolag.match.calltest.locale

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** يثبت لغة الواجهة واتجاهها عربياً بغض النظر عن لغة الهاتف */
object LocaleHelper {
    private val arabic: Locale = Locale("ar")

    fun wrap(context: Context): Context {
        Locale.setDefault(arabic)
        val config = Configuration(context.resources.configuration)
        config.setLocale(arabic)
        config.setLayoutDirection(arabic)
        return context.createConfigurationContext(config)
    }
}
