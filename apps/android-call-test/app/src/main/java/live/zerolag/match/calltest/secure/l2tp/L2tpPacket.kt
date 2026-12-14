package live.zerolag.match.calltest.secure.l2tp

internal data class L2tpPacket(
    val control: Boolean,
    val tunnelId: Int,
    val sessionId: Int,
    val ns: Int = 0,
    val nr: Int = 0,
    val payload: ByteArray = ByteArray(0),
) {
    fun encode(): ByteArray {
        return if (control) encodeControl() else encodeData()
    }

    private fun encodeControl(): ByteArray {
        val body = payload
        val len = 12 + body.size
        val out = ByteArray(len)
        out[0] = 0xC8.toByte()
        out[1] = 0x02
        putU16(out, 2, len)
        putU16(out, 4, tunnelId)
        putU16(out, 6, sessionId)
        putU16(out, 8, ns)
        putU16(out, 10, nr)
        body.copyInto(out, 12)
        return out
    }

    private fun encodeData(): ByteArray {
        val body = payload
        val out = ByteArray(6 + body.size)
        out[0] = 0x00
        out[1] = 0x02
        putU16(out, 2, tunnelId)
        putU16(out, 4, sessionId)
        body.copyInto(out, 6)
        return out
    }

    companion object {
        fun control(tunnelId: Int, sessionId: Int, ns: Int, nr: Int, avps: List<L2tpAvp>): L2tpPacket {
            val payload = avps.fold(ByteArray(0)) { acc, avp -> acc + avp.encode() }
            return L2tpPacket(true, tunnelId, sessionId, ns, nr, payload)
        }

        fun data(tunnelId: Int, sessionId: Int, payload: ByteArray) =
            L2tpPacket(false, tunnelId, sessionId, payload = payload)

        fun parse(buf: ByteArray, length: Int): L2tpPacket? {
            if (length < 6) return null
            val flags = ((buf[0].toInt() and 0xFF) shl 8) or (buf[1].toInt() and 0xFF)
            val ver = flags and 0x0F
            if (ver != 2) return null
            val control = flags and 0x8000 != 0
            val hasLen = flags and 0x4000 != 0
            val hasSeq = flags and 0x0800 != 0
            val hasOff = flags and 0x0200 != 0
            var i = 2
            if (hasLen) {
                if (i + 2 > length) return null
                i += 2
            }
            if (i + 4 > length) return null
            val tunnelId = u16(buf, i)
            val sessionId = u16(buf, i + 2)
            i += 4
            var ns = 0
            var nr = 0
            if (hasSeq) {
                if (i + 4 > length) return null
                ns = u16(buf, i)
                nr = u16(buf, i + 2)
                i += 4
            }
            if (hasOff) {
                if (i + 2 > length) return null
                val off = u16(buf, i)
                i += 2 + off
            }
            if (i > length) return null
            val payload = buf.copyOfRange(i, length)
            return L2tpPacket(control, tunnelId, sessionId, ns, nr, payload)
        }

        private fun putU16(out: ByteArray, at: Int, value: Int) {
            out[at] = ((value ushr 8) and 0xFF).toByte()
            out[at + 1] = (value and 0xFF).toByte()
        }

        private fun u16(buf: ByteArray, at: Int): Int {
            return ((buf[at].toInt() and 0xFF) shl 8) or (buf[at + 1].toInt() and 0xFF)
        }
    }
}
