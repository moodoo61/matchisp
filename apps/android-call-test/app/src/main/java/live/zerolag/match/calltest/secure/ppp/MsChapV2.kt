package live.zerolag.match.calltest.secure.ppp

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/** RFC 2759 — مصادقة PPP مع RADIUS/MikroTik */
internal object MsChapV2 {
    fun respond(username: String, password: String, authenticatorChallenge: ByteArray): ByteArray {
        val peerChallenge = Random.Default.nextBytes(16)
        val nt = ntResponse(authenticatorChallenge, peerChallenge, username, password)
        val out = ByteArray(49)
        peerChallenge.copyInto(out, 0)
        nt.copyInto(out, 24)
        return out
    }

    private fun ntResponse(
        authChallenge: ByteArray,
        peerChallenge: ByteArray,
        username: String,
        password: String,
    ): ByteArray {
        val challenge = challengeHash(peerChallenge, authChallenge, username)
        val hash = md4(password.toByteArray(Charsets.UTF_16LE))
        return challengeResponse(challenge, hash)
    }

    private fun challengeHash(peer: ByteArray, auth: ByteArray, username: String): ByteArray {
        val sha = MessageDigest.getInstance("SHA-1")
        sha.update(peer)
        sha.update(auth)
        sha.update(username.toByteArray(Charsets.US_ASCII))
        return sha.digest().copyOf(8)
    }

    private fun challengeResponse(challenge: ByteArray, passwordHash: ByteArray): ByteArray {
        val z = ByteArray(21)
        passwordHash.copyInto(z)
        val out = ByteArray(24)
        desEncrypt(challenge, z.copyOfRange(0, 7)).copyInto(out, 0)
        desEncrypt(challenge, z.copyOfRange(7, 14)).copyInto(out, 8)
        desEncrypt(challenge, z.copyOfRange(14, 21)).copyInto(out, 16)
        return out
    }

    private fun desEncrypt(clear: ByteArray, key7: ByteArray): ByteArray {
        val key = SecretKeySpec(parityKey(key7), "DES")
        val cipher = Cipher.getInstance("DES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val block = ByteArray(8)
        clear.copyInto(block, 0, 0, minOf(8, clear.size))
        return cipher.doFinal(block)
    }

    private fun parityKey(key7: ByteArray): ByteArray {
        val key = ByteArray(8)
        key[0] = (key7[0].toInt() and 0xFE).toByte()
        key[1] = (((key7[0].toInt() shl 7) or ((key7[1].toInt() and 0xFF) ushr 1)) and 0xFE).toByte()
        key[2] = (((key7[1].toInt() shl 6) or ((key7[2].toInt() and 0xFF) ushr 2)) and 0xFE).toByte()
        key[3] = (((key7[2].toInt() shl 5) or ((key7[3].toInt() and 0xFF) ushr 3)) and 0xFE).toByte()
        key[4] = (((key7[3].toInt() shl 4) or ((key7[4].toInt() and 0xFF) ushr 4)) and 0xFE).toByte()
        key[5] = (((key7[4].toInt() shl 3) or ((key7[5].toInt() and 0xFF) ushr 5)) and 0xFE).toByte()
        key[6] = (((key7[5].toInt() shl 2) or ((key7[6].toInt() and 0xFF) ushr 6)) and 0xFE).toByte()
        key[7] = ((key7[6].toInt() shl 1) and 0xFE).toByte()
        for (i in key.indices) {
            val b = key[i].toInt()
            val bits = Integer.bitCount(b and 0xFE)
            key[i] = (if (bits % 2 == 0) b or 1 else b and 0xFE).toByte()
        }
        return key
    }

    private fun md4(input: ByteArray): ByteArray {
        val msg = ByteArray(((input.size + 9 + 63) / 64) * 64)
        input.copyInto(msg)
        msg[input.size] = 0x80.toByte()
        val bitLen = input.size.toLong() * 8
        var i = msg.size - 8
        var v = bitLen
        repeat(8) {
            msg[i++] = (v and 0xFF).toByte()
            v = v ushr 8
        }
        var a = 0x67452301
        var b = 0xEFCDAB89.toInt()
        var c = 0x98BADCFE.toInt()
        var d = 0x10325476
        val x = IntArray(16)
        var off = 0
        while (off < msg.size) {
            for (j in 0 until 16) {
                val p = off + j * 4
                x[j] = (msg[p].toInt() and 0xFF) or
                    ((msg[p + 1].toInt() and 0xFF) shl 8) or
                    ((msg[p + 2].toInt() and 0xFF) shl 16) or
                    ((msg[p + 3].toInt() and 0xFF) shl 24)
            }
            val aa = a
            val bb = b
            val cc = c
            val dd = d
            fun r1(v: Int, w: Int, x0: Int, y: Int, k: Int, s: Int) =
                Integer.rotateLeft(v + ((w and x0) or (w.inv() and y)) + k, s)
            fun r2(v: Int, w: Int, x0: Int, y: Int, k: Int, s: Int) =
                Integer.rotateLeft(v + ((w and x0) or (w and y) or (x0 and y)) + k + 0x5A827999, s)
            fun r3(v: Int, w: Int, x0: Int, y: Int, k: Int, s: Int) =
                Integer.rotateLeft(v + (w xor x0 xor y) + k + 0x6ED9EBA1, s)
            val s1 = intArrayOf(3, 7, 11, 19)
            for (j in 0 until 16) {
                val t = r1(a, b, c, d, x[j], s1[j % 4])
                a = d; d = c; c = b; b = t
            }
            val idx2 = intArrayOf(0, 4, 8, 12, 1, 5, 9, 13, 2, 6, 10, 14, 3, 7, 11, 15)
            val s2 = intArrayOf(3, 5, 9, 13)
            for (j in 0 until 16) {
                val t = r2(a, b, c, d, x[idx2[j]], s2[j % 4])
                a = d; d = c; c = b; b = t
            }
            val idx3 = intArrayOf(0, 8, 4, 12, 2, 10, 6, 14, 1, 9, 5, 13, 3, 11, 7, 15)
            val s3 = intArrayOf(3, 9, 11, 15)
            for (j in 0 until 16) {
                val t = r3(a, b, c, d, x[idx3[j]], s3[j % 4])
                a = d; d = c; c = b; b = t
            }
            a += aa; b += bb; c += cc; d += dd
            off += 64
        }
        val out = ByteArray(16)
        fun put(v: Int, at: Int) {
            out[at] = (v and 0xFF).toByte()
            out[at + 1] = ((v ushr 8) and 0xFF).toByte()
            out[at + 2] = ((v ushr 16) and 0xFF).toByte()
            out[at + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        put(a, 0); put(b, 4); put(c, 8); put(d, 12)
        return out
    }
}
