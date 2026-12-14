package live.zerolag.match.calltest.secure.ppp

internal data class PppFrame(
    val protocol: Int,
    val payload: ByteArray,
) {
    fun encode(): ByteArray {
        val out = ByteArray(4 + payload.size)
        out[0] = 0xFF.toByte()
        out[1] = 0x03
        out[2] = ((protocol ushr 8) and 0xFF).toByte()
        out[3] = (protocol and 0xFF).toByte()
        payload.copyInto(out, 4)
        return out
    }

    companion object {
        const val LCP = 0xC021
        const val PAP = 0xC023
        const val CHAP = 0xC223
        const val IPCP = 0x8021
        const val IP = 0x0021

        const val CONFIGURE_REQUEST = 1
        const val CONFIGURE_ACK = 2
        const val CONFIGURE_NAK = 3
        const val CONFIGURE_REJECT = 4
        const val TERMINATE_REQUEST = 5
        const val TERMINATE_ACK = 6
        const val ECHO_REQUEST = 9
        const val ECHO_REPLY = 10
        const val AUTH_REQUEST = 1
        const val AUTH_ACK = 2
        const val AUTH_NAK = 3
        const val CHAP_CHALLENGE = 1
        const val CHAP_RESPONSE = 2
        const val CHAP_SUCCESS = 3
        const val CHAP_FAILURE = 4

        fun parse(buf: ByteArray): PppFrame? {
            if (buf.size < 4) return null
            var i = 0
            if (buf[0] == 0xFF.toByte() && buf[1] == 0x03.toByte()) i = 2
            if (i + 2 > buf.size) return null
            val protocol = ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
            return PppFrame(protocol, buf.copyOfRange(i + 2, buf.size))
        }

        fun control(code: Int, id: Int, data: ByteArray = ByteArray(0)): ByteArray {
            val len = 4 + data.size
            val out = ByteArray(len)
            out[0] = code.toByte()
            out[1] = id.toByte()
            out[2] = ((len ushr 8) and 0xFF).toByte()
            out[3] = (len and 0xFF).toByte()
            data.copyInto(out, 4)
            return out
        }
    }
}

internal data class PppControl(
    val code: Int,
    val id: Int,
    val data: ByteArray,
) {
    companion object {
        fun parse(payload: ByteArray): PppControl? {
            if (payload.size < 4) return null
            val len = ((payload[2].toInt() and 0xFF) shl 8) or (payload[3].toInt() and 0xFF)
            val end = len.coerceAtMost(payload.size).coerceAtLeast(4)
            return PppControl(
                payload[0].toInt() and 0xFF,
                payload[1].toInt() and 0xFF,
                payload.copyOfRange(4, end),
            )
        }
    }
}
