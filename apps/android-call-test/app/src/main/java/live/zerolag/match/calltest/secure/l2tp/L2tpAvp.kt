package live.zerolag.match.calltest.secure.l2tp

internal data class L2tpAvp(
    val type: Int,
    val value: ByteArray,
    val mandatory: Boolean = true,
) {
    companion object {
        const val MESSAGE_TYPE = 0
        const val RESULT_CODE = 1
        const val PROTOCOL_VERSION = 2
        const val FRAMING_CAPABILITIES = 3
        const val BEARER_CAPABILITIES = 4
        const val HOST_NAME = 7
        const val VENDOR_NAME = 8
        const val ASSIGNED_TUNNEL_ID = 9
        const val RECEIVE_WINDOW_SIZE = 10
        const val ASSIGNED_SESSION_ID = 14
        const val CALL_SERIAL_NUMBER = 15
        const val FRAMING_TYPE = 19
        const val TX_CONNECT_SPEED = 23

        const val SCCRQ = 1
        const val SCCRP = 2
        const val SCCCN = 3
        const val STOP_CCN = 4
        const val HELLO = 6
        const val OCRQ = 7
        const val OCRP = 8
        const val OCCN = 9
        const val ICRQ = 10
        const val ICRP = 11
        const val ICCN = 12
        const val CDN = 14

        fun u16(type: Int, value: Int, mandatory: Boolean = true) = L2tpAvp(
            type,
            byteArrayOf(((value ushr 8) and 0xFF).toByte(), (value and 0xFF).toByte()),
            mandatory,
        )

        fun u32(type: Int, value: Int, mandatory: Boolean = true) = L2tpAvp(
            type,
            byteArrayOf(
                ((value ushr 24) and 0xFF).toByte(),
                ((value ushr 16) and 0xFF).toByte(),
                ((value ushr 8) and 0xFF).toByte(),
                (value and 0xFF).toByte(),
            ),
            mandatory,
        )

        fun text(type: Int, value: String, mandatory: Boolean = true) =
            L2tpAvp(type, value.toByteArray(Charsets.US_ASCII), mandatory)

        fun messageType(type: Int) = u16(MESSAGE_TYPE, type)

        fun parseList(buf: ByteArray, offset: Int): List<L2tpAvp> {
            val out = ArrayList<L2tpAvp>()
            var i = offset
            while (i + 6 <= buf.size) {
                val header = ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
                val len = header and 0x03FF
                if (len < 6 || i + len > buf.size) break
                val mandatory = header and 0x8000 != 0
                val type = ((buf[i + 4].toInt() and 0xFF) shl 8) or (buf[i + 5].toInt() and 0xFF)
                out += L2tpAvp(type, buf.copyOfRange(i + 6, i + len), mandatory)
                i += len
            }
            return out
        }
    }

    fun encode(): ByteArray {
        val len = 6 + value.size
        val header = (if (mandatory) 0x8000 else 0) or (len and 0x03FF)
        val out = ByteArray(len)
        out[0] = ((header ushr 8) and 0xFF).toByte()
        out[1] = (header and 0xFF).toByte()
        out[4] = ((type ushr 8) and 0xFF).toByte()
        out[5] = (type and 0xFF).toByte()
        value.copyInto(out, 6)
        return out
    }

    fun asU16(): Int {
        if (value.size < 2) return 0
        return ((value[0].toInt() and 0xFF) shl 8) or (value[1].toInt() and 0xFF)
    }
}
