package live.zerolag.match.calltest.content

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.ImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object RemoteImage {
    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun load(scope: CoroutineScope, url: String?, into: ImageView, placeholderGone: Boolean = true) {
        if (url.isNullOrBlank()) {
            if (placeholderGone) into.visibility = android.view.View.GONE
            return
        }
        into.visibility = android.view.View.VISIBLE
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { fetch(url) }
            if (bmp != null) into.setImageBitmap(bmp)
            else if (placeholderGone) into.visibility = android.view.View.GONE
        }
    }

    private fun fetch(url: String): Bitmap? {
        return try {
            val req = Request.Builder().url(url).get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } catch (_: Exception) {
            null
        }
    }
}
