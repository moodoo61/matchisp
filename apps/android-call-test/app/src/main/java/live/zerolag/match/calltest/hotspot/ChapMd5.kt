package live.zerolag.match.calltest.hotspot

import java.security.MessageDigest

/**
 * HTTP-CHAP كما في وثائق MikroTik و md5.js:
 * password = hexMD5(chap-id + password + chap-challenge)
 *
 * $(chap-id) و $(chap-challenge) داخل نص JavaScript قد يظهران بايت خام
 * أو تسلسل ثماني JS مثل `\371` — المتصفح يفكّه قبل MD5.
 */
object ChapMd5 {
    data class Challenge(val id: ByteArray, val challenge: ByteArray) {
        val usable: Boolean
            get() = id.isNotEmpty() && challenge.isNotEmpty() &&
                !looksLikeTemplate(id) && !looksLikeTemplate(challenge)
    }

    fun hash(chapId: ByteArray, password: String, chapChallenge: ByteArray): String {
        val md = MessageDigest.getInstance("MD5")
        md.update(chapId)
        md.update(jsBytes(password))
        md.update(chapChallenge)
        return md.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xFF) }
    }

    fun extract(latinHtml: String): Challenge? {
        val key = "hexMD5("
        val start = latinHtml.indexOf(key, ignoreCase = true)
        if (start < 0) return null
        var i = start + key.length
        while (i < latinHtml.length && latinHtml[i].isWhitespace()) i++
        if (i >= latinHtml.length) return null
        val q1 = latinHtml[i]
        if (q1 != '\'' && q1 != '"') return null
        i++
        val idStart = i
        val mid = "document.login.password.value"
        val midAt = latinHtml.indexOf(mid, i)
        if (midAt < 0) return null
        var j = midAt - 1
        while (j > idStart && latinHtml[j].isWhitespace()) j--
        if (j <= idStart || latinHtml[j] != '+') return null
        j--
        while (j > idStart && latinHtml[j].isWhitespace()) j--
        if (latinHtml[j] != q1) return null
        val id = decodeChapBytes(sliceBytes(latinHtml, idStart, j))

        i = midAt + mid.length
        while (i < latinHtml.length && latinHtml[i].isWhitespace()) i++
        if (i >= latinHtml.length || latinHtml[i] != '+') return null
        i++
        while (i < latinHtml.length && latinHtml[i].isWhitespace()) i++
        if (i >= latinHtml.length) return null
        val q2 = latinHtml[i]
        if (q2 != '\'' && q2 != '"') return null
        i++
        val chStart = i
        val chEnd = latinHtml.indexOf(q2, chStart)
        if (chEnd < 0) return null
        val challenge = decodeChapBytes(sliceBytes(latinHtml, chStart, chEnd))
        return Challenge(id, challenge)
    }

    /** يفك `\371` و `\xFF` كما يفعل محرّك JS داخل النص المقتبس */
    fun decodeChapBytes(raw: ByteArray): ByteArray {
        if (raw.isEmpty()) return raw
        val s = raw.toString(Charsets.ISO_8859_1)
        if (!looksJsEscaped(s)) return raw
        return unescapeJs(s)
    }

    private fun looksJsEscaped(s: String): Boolean {
        if (!s.contains('\\')) return false
        return Regex("""^(?:\\[0-7]{1,3}|\\x[0-9A-Fa-f]{2}|\\['"\\nrt])+""").matches(s)
    }

    fun unescapeJs(s: String): ByteArray {
        val out = ArrayList<Byte>(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\' || i + 1 >= s.length) {
                out.add((c.code and 0xFF).toByte())
                i++
                continue
            }
            val n = s[i + 1]
            when {
                n in '0'..'7' -> {
                    var value = 0
                    var k = 0
                    while (k < 3 && i + 1 + k < s.length && s[i + 1 + k] in '0'..'7') {
                        value = value * 8 + (s[i + 1 + k] - '0')
                        k++
                    }
                    out.add((value and 0xFF).toByte())
                    i += 1 + k
                }
                n == 'x' && i + 3 < s.length -> {
                    val hex = s.substring(i + 2, i + 4)
                    out.add((hex.toIntOrNull(16) ?: 0).toByte())
                    i += 4
                }
                n == 'n' -> { out.add(0x0A.toByte()); i += 2 }
                n == 'r' -> { out.add(0x0D.toByte()); i += 2 }
                n == 't' -> { out.add(0x09.toByte()); i += 2 }
                else -> {
                    out.add((n.code and 0xFF).toByte())
                    i += 2
                }
            }
        }
        return out.toByteArray()
    }

    private fun jsBytes(s: String): ByteArray =
        ByteArray(s.length) { idx -> (s[idx].code and 0xFF).toByte() }

    private fun sliceBytes(latin: String, start: Int, end: Int): ByteArray =
        ByteArray(end - start) { idx -> (latin[start + idx].code and 0xFF).toByte() }

    private fun looksLikeTemplate(bytes: ByteArray): Boolean {
        val s = bytes.toString(Charsets.ISO_8859_1)
        return s.contains("\$(") || s.contains("chap-id") || s.contains("chap-challenge")
    }
}
