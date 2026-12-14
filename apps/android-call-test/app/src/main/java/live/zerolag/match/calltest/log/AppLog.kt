package live.zerolag.match.calltest.log

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** سجل تشخيصي داخل التطبيق لتتبع فشل الاتصال */
object AppLog {
    data class Line(val at: Long, val tag: String, val message: String)

    private val lock = Any()
    private val lines = ArrayDeque<Line>()
    private const val LIMIT = 400
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun i(tag: String, message: String) = add(tag, message)

    fun e(tag: String, message: String, err: Throwable? = null) {
        add(tag, if (err == null) message else "$message | ${err.javaClass.simpleName}: ${err.message}")
    }

    fun snapshot(): List<Line> = synchronized(lock) { lines.toList() }

    fun clear() = synchronized(lock) { lines.clear() }

    fun format(line: Line): String = "${timeFmt.format(Date(line.at))}  [${line.tag}]  ${line.message}"

    private fun add(tag: String, message: String) {
        synchronized(lock) {
            if (lines.size >= LIMIT) lines.removeFirst()
            lines.addLast(Line(System.currentTimeMillis(), tag, message))
        }
        android.util.Log.i("Match/$tag", message)
    }
}
