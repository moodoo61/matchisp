package live.zerolag.match.calltest.secure.l2tp

import live.zerolag.match.calltest.log.AppLog
import live.zerolag.match.calltest.secure.SecureSession
import live.zerolag.match.calltest.secure.ppp.MsChapV2
import live.zerolag.match.calltest.secure.ppp.PppControl
import live.zerolag.match.calltest.secure.ppp.PppFrame
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

internal class L2tpClient(
    private val address: InetAddress,
    private val port: Int,
    private val username: String,
    private val password: String,
) {
    private val socket = DatagramSocket()
    private val running = AtomicBoolean(true)
    private val recvBuf = ByteArray(2048)
    private var ns = 0
    private var nr = 0
    private val localTunnel = Random.Default.nextInt(1, 65535)
    private val localSession = Random.Default.nextInt(1, 65535)
    private var peerTunnel = 0
    private var peerSession = 0
    private var assignedIp = ""
    private var authProto = 0
    private var chapAlgo = 5
    private var lcpId = 1
    private var ipcpId = 1
    private var papId = 1
    private var lcpLocalOk = false
    private var lcpPeerOk = false
    private var ipcpLocalOk = false
    private var ipcpPeerOk = false
    private var authed = false
    private var magic = Random.Default.nextInt()

    fun protect(protectSocket: (DatagramSocket) -> Boolean) {
        if (!protectSocket(socket)) error("تعذر حماية مقبس النفق")
    }

    fun connectUdp() {
        socket.soTimeout = 8_000
        socket.connect(address, port)
    }

    fun handshake(): String {
        AppLog.i("l2tp", "بدء النفق إلى ${address.hostAddress}:$port  user=$username")
        AppLog.i("l2tp", "zerolink مخفي داخل التطبيق — لا يُعرض في الواجهة")
        sendControl(
            0,
            0,
            listOf(
                L2tpAvp.messageType(L2tpAvp.SCCRQ),
                L2tpAvp.u16(L2tpAvp.PROTOCOL_VERSION, 0x0100),
                L2tpAvp.text(L2tpAvp.HOST_NAME, "match"),
                L2tpAvp.u32(L2tpAvp.FRAMING_CAPABILITIES, 3),
                L2tpAvp.u16(L2tpAvp.ASSIGNED_TUNNEL_ID, localTunnel),
                L2tpAvp.u16(L2tpAvp.RECEIVE_WINDOW_SIZE, 4, mandatory = false),
            ),
        )
        AppLog.i("l2tp", "أرسل SCCRQ tunnel=$localTunnel")
        val scrp = waitControl(L2tpAvp.SCCRP)
        peerTunnel = scrp.firstOrNull { it.type == L2tpAvp.ASSIGNED_TUNNEL_ID }?.asU16()
            ?: error("الخادم لم يعيّن نفق L2TP")
        AppLog.i("l2tp", "استلم SCCRP peerTunnel=$peerTunnel — التحكم نجح (ليس انسداد IPsec)")
        sendZlb()
        sendControl(peerTunnel, 0, listOf(L2tpAvp.messageType(L2tpAvp.SCCCN)))

        sendControl(
            peerTunnel,
            0,
            listOf(
                L2tpAvp.messageType(L2tpAvp.ICRQ),
                L2tpAvp.u16(L2tpAvp.ASSIGNED_SESSION_ID, localSession),
                L2tpAvp.u32(L2tpAvp.CALL_SERIAL_NUMBER, Random.Default.nextInt()),
            ),
        )
        val icrp = waitControl(L2tpAvp.ICRP)
        peerSession = icrp.firstOrNull { it.type == L2tpAvp.ASSIGNED_SESSION_ID }?.asU16()
            ?: error("الخادم لم يعيّن جلسة L2TP")
        AppLog.i("l2tp", "استلم ICRP peerSession=$peerSession")
        sendZlb()
        sendControl(
            peerTunnel,
            peerSession,
            listOf(
                L2tpAvp.messageType(L2tpAvp.ICCN),
                L2tpAvp.u32(L2tpAvp.TX_CONNECT_SPEED, 100_000_000, mandatory = false),
                L2tpAvp.u32(L2tpAvp.FRAMING_TYPE, 2),
            ),
        )
        socket.soTimeout = 3_000
        sendPpp(PppFrame.LCP, PppFrame.control(PppFrame.CONFIGURE_REQUEST, lcpId, lcpRequestOptions()))
        AppLog.i("ppp", "أرسل LCP Configure-Request")
        var papSent = false
        var ipcpSent = false
        var lastLcpAt = System.currentTimeMillis()
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline && running.get()) {
            if (assignedIp.isNotBlank() && assignedIp != "0.0.0.0" && ipcpLocalOk && authed) break
            val pkt = receive()
            if (pkt != null) handle(pkt)
            if (!lcpLocalOk && System.currentTimeMillis() - lastLcpAt > 3_000) {
                lastLcpAt = System.currentTimeMillis()
                lcpId++
                sendPpp(PppFrame.LCP, PppFrame.control(PppFrame.CONFIGURE_REQUEST, lcpId, lcpRequestOptions()))
                AppLog.i("ppp", "إعادة LCP Configure-Request id=$lcpId")
            }
            if (lcpLocalOk && lcpPeerOk && !authed && authProto == PppFrame.PAP && !papSent) {
                papSent = true
                AppLog.i("ppp", "مصادقة PAP")
                sendPap()
            }
            if (authed && !ipcpSent) {
                ipcpSent = true
                AppLog.i("ppp", "أرسل IPCP Configure-Request")
                sendPpp(PppFrame.IPCP, PppFrame.control(PppFrame.CONFIGURE_REQUEST, ipcpId, ipAddressOption(0)))
            }
        }
        if (assignedIp.isBlank() || assignedIp == "0.0.0.0") {
            AppLog.e(
                "ppp",
                "فشل PPP/IP lcpLocal=$lcpLocalOk lcpPeer=$lcpPeerOk auth=$authed proto=${authName()} ip='$assignedIp'",
            )
            error("لم يكتمل تفاوض PPP/IP مع خادم L2TP (${authName()})")
        }
        AppLog.i("ppp", "تم تعيين العنوان $assignedIp")
        socket.soTimeout = 1_000
        return assignedIp
    }

    fun pump(tunIn: FileInputStream, tunOut: FileOutputStream) {
        val reader = Thread({
            val buf = ByteArray(1500)
            while (running.get()) {
                val n = runCatching { tunIn.read(buf) }.getOrDefault(-1)
                if (n <= 0) continue
                SecureSession.addTraffic(0, n)
                sendData(PppFrame(PppFrame.IP, buf.copyOf(n)).encode())
            }
        }, "l2tp-tun").apply { isDaemon = true; start() }
        try {
            while (running.get()) {
                val pkt = receive() ?: continue
                handle(pkt)
            }
        } finally {
            running.set(false)
            reader.join(500)
        }
    }

    fun close() {
        running.set(false)
        runCatching {
            sendControl(peerTunnel, 0, listOf(L2tpAvp.messageType(L2tpAvp.STOP_CCN)))
        }
        runCatching { socket.close() }
    }

    private fun handle(pkt: L2tpPacket) {
        if (pkt.control) {
            handleControl(pkt)
            return
        }
        val frame = PppFrame.parse(pkt.payload) ?: return
        when (frame.protocol) {
            PppFrame.LCP -> handleLcp(frame.payload)
            PppFrame.PAP -> handlePap(frame.payload)
            PppFrame.CHAP -> handleChap(frame.payload)
            PppFrame.IPCP -> handleIpcp(frame.payload)
            PppFrame.IP -> {
                SecureSession.addTraffic(frame.payload.size, 0)
                lastTunOut?.write(frame.payload)
            }
            else -> AppLog.i("ppp", "إطار غير متوقع proto=0x${frame.protocol.toString(16)} len=${frame.payload.size}")
        }
    }

    @Volatile private var lastTunOut: FileOutputStream? = null

    fun attachTun(out: FileOutputStream) {
        lastTunOut = out
    }

    private fun handleControl(pkt: L2tpPacket) {
        if (pkt.payload.isEmpty()) {
            nr = maxOf(nr, pkt.ns)
            return
        }
        nr = pkt.ns + 1
        val avps = L2tpAvp.parseList(pkt.payload, 0)
        val type = avps.firstOrNull { it.type == L2tpAvp.MESSAGE_TYPE }?.asU16() ?: return
        when (type) {
            L2tpAvp.HELLO -> sendZlb()
            L2tpAvp.STOP_CCN, L2tpAvp.CDN -> running.set(false)
        }
    }

    private fun handleLcp(payload: ByteArray) {
        val msg = PppControl.parse(payload) ?: return
        when (msg.code) {
            PppFrame.CONFIGURE_REQUEST -> {
                val (keep, reject) = splitLcpOptions(msg.data)
                if (reject.isNotEmpty()) {
                    AppLog.i("ppp", "LCP Reject خيارات ضغط")
                    sendPpp(PppFrame.LCP, PppFrame.control(PppFrame.CONFIGURE_REJECT, msg.id, reject))
                } else {
                    parseAuth(keep)
                    AppLog.i("ppp", "LCP Ack من الخادم auth=${authName()}")
                    sendPpp(PppFrame.LCP, PppFrame.control(PppFrame.CONFIGURE_ACK, msg.id, keep))
                    lcpPeerOk = true
                }
            }
            PppFrame.CONFIGURE_ACK -> {
                lcpLocalOk = true
                AppLog.i("ppp", "LCP محلي مكتمل")
            }
            PppFrame.ECHO_REQUEST -> sendPpp(
                PppFrame.LCP,
                PppFrame.control(PppFrame.ECHO_REPLY, msg.id, msg.data),
            )
            PppFrame.TERMINATE_REQUEST -> {
                sendPpp(PppFrame.LCP, PppFrame.control(PppFrame.TERMINATE_ACK, msg.id))
                running.set(false)
            }
        }
        if (lcpLocalOk && lcpPeerOk && authProto == 0) {
            authed = true
            AppLog.i("ppp", "لا مصادقة مطلوبة")
        }
    }

    private fun handlePap(payload: ByteArray) {
        val msg = PppControl.parse(payload) ?: return
        when (msg.code) {
            PppFrame.AUTH_ACK -> {
                authed = true
                AppLog.i("ppp", "PAP مقبول")
            }
            PppFrame.AUTH_NAK -> {
                AppLog.e("ppp", "PAP مرفوض")
                error("رفض الخادم بيانات PPP (PAP)")
            }
        }
    }

    private fun handleChap(payload: ByteArray) {
        val msg = PppControl.parse(payload) ?: return
        when (msg.code) {
            PppFrame.CHAP_CHALLENGE -> {
                val clen = msg.data.firstOrNull()?.toInt()?.and(0xFF) ?: return
                val challenge = msg.data.copyOfRange(1, 1 + clen)
                AppLog.i("ppp", "CHAP challenge algo=$chapAlgo len=$clen")
                val response = if (chapAlgo == 0x81) {
                    MsChapV2.respond(username, password, challenge)
                } else {
                    val md = MessageDigest.getInstance("MD5")
                    md.update(msg.id.toByte())
                    md.update(password.toByteArray(Charsets.US_ASCII))
                    md.update(challenge)
                    md.digest()
                }
                val name = username.toByteArray(Charsets.US_ASCII)
                val data = ByteArray(1 + response.size + name.size)
                data[0] = response.size.toByte()
                response.copyInto(data, 1)
                name.copyInto(data, 1 + response.size)
                sendPpp(PppFrame.CHAP, PppFrame.control(PppFrame.CHAP_RESPONSE, msg.id, data))
            }
            PppFrame.CHAP_SUCCESS -> {
                authed = true
                AppLog.i("ppp", "CHAP مقبول")
            }
            PppFrame.CHAP_FAILURE -> {
                AppLog.e("ppp", "CHAP مرفوض")
                error("رفض الخادم بيانات PPP (CHAP)")
            }
        }
    }

    private fun handleIpcp(payload: ByteArray) {
        val msg = PppControl.parse(payload) ?: return
        when (msg.code) {
            PppFrame.CONFIGURE_REQUEST -> {
                sendPpp(PppFrame.IPCP, PppFrame.control(PppFrame.CONFIGURE_ACK, msg.id, msg.data))
                ipcpPeerOk = true
            }
            PppFrame.CONFIGURE_ACK -> {
                ipFromOption(msg.data)?.takeIf { it != "0.0.0.0" }?.let { assignedIp = it }
                ipcpLocalOk = true
                AppLog.i("ppp", "IPCP Ack ip=$assignedIp")
            }
            PppFrame.CONFIGURE_NAK, PppFrame.CONFIGURE_REJECT -> {
                val ip = ipFromOption(msg.data) ?: return
                assignedIp = ip
                ipcpId++
                AppLog.i("ppp", "IPCP Nak → طلب $ip")
                sendPpp(PppFrame.IPCP, PppFrame.control(PppFrame.CONFIGURE_REQUEST, ipcpId, ipAddressOption(ipv4(ip))))
            }
        }
    }

    private fun parseAuth(options: ByteArray) {
        var i = 0
        while (i + 2 <= options.size) {
            val type = options[i].toInt() and 0xFF
            val len = options[i + 1].toInt() and 0xFF
            if (len < 2 || i + len > options.size) break
            if (type == 3 && len >= 4) {
                authProto = ((options[i + 2].toInt() and 0xFF) shl 8) or (options[i + 3].toInt() and 0xFF)
                if (authProto == PppFrame.CHAP && len >= 5) chapAlgo = options[i + 4].toInt() and 0xFF
            }
            i += len
        }
    }

    private fun sendPap() {
        val user = username.toByteArray(Charsets.US_ASCII)
        val pass = password.toByteArray(Charsets.US_ASCII)
        val data = ByteArray(2 + user.size + pass.size)
        data[0] = user.size.toByte()
        user.copyInto(data, 1)
        data[1 + user.size] = pass.size.toByte()
        pass.copyInto(data, 2 + user.size)
        sendPpp(PppFrame.PAP, PppFrame.control(PppFrame.AUTH_REQUEST, papId++, data))
    }

    private fun lcpRequestOptions(): ByteArray {
        val mru = byteArrayOf(1, 4, 0x05, 0x78)
        val mag = byteArrayOf(
            5, 6,
            ((magic ushr 24) and 0xFF).toByte(),
            ((magic ushr 16) and 0xFF).toByte(),
            ((magic ushr 8) and 0xFF).toByte(),
            (magic and 0xFF).toByte(),
        )
        return mru + mag
    }

    private fun ipAddressOption(ip: Int): ByteArray {
        return byteArrayOf(
            3, 6,
            ((ip ushr 24) and 0xFF).toByte(),
            ((ip ushr 16) and 0xFF).toByte(),
            ((ip ushr 8) and 0xFF).toByte(),
            (ip and 0xFF).toByte(),
        )
    }

    private fun ipFromOption(data: ByteArray): String? {
        var i = 0
        while (i + 6 <= data.size) {
            val type = data[i].toInt() and 0xFF
            val len = data[i + 1].toInt() and 0xFF
            if (type == 3 && len >= 6) {
                return "${data[i + 2].toInt() and 0xFF}.${data[i + 3].toInt() and 0xFF}." +
                    "${data[i + 4].toInt() and 0xFF}.${data[i + 5].toInt() and 0xFF}"
            }
            i += if (len >= 2) len else 2
        }
        return null
    }

    private fun ipv4(ip: String): Int {
        val p = ip.split('.')
        if (p.size != 4) return 0
        return p.fold(0) { acc, s -> (acc shl 8) or (s.toInt() and 0xFF) }
    }

    private fun sendPpp(protocol: Int, payload: ByteArray) {
        sendData(PppFrame(protocol, payload).encode())
    }

    private fun sendData(payload: ByteArray) {
        send(L2tpPacket.data(peerTunnel, peerSession, payload).encode())
    }

    private fun sendControl(tunnel: Int, session: Int, avps: List<L2tpAvp>) {
        val pkt = L2tpPacket.control(tunnel, session, ns, nr, avps)
        send(pkt.encode())
        ns += 1
    }

    private fun sendZlb() {
        send(L2tpPacket.control(peerTunnel, 0, ns, nr, emptyList()).encode())
    }

    private fun send(bytes: ByteArray) {
        socket.send(DatagramPacket(bytes, bytes.size, address, port))
    }

    private fun receive(): L2tpPacket? {
        val dp = DatagramPacket(recvBuf, recvBuf.size)
        return try {
            socket.receive(dp)
            L2tpPacket.parse(recvBuf, dp.length)
        } catch (_: Exception) {
            null
        }
    }

    private fun waitControl(expected: Int): List<L2tpAvp> {
        val deadline = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < deadline) {
            val pkt = receive() ?: continue
            if (!pkt.control || pkt.payload.isEmpty()) continue
            nr = pkt.ns + 1
            val avps = L2tpAvp.parseList(pkt.payload, 0)
            val type = avps.firstOrNull { it.type == L2tpAvp.MESSAGE_TYPE }?.asU16()
            if (type == L2tpAvp.STOP_CCN) {
                AppLog.e("l2tp", "StopCCN أثناء انتظار $expected")
                error("الخادم أنهى نفق L2TP")
            }
            if (type == expected) return avps
            AppLog.i("l2tp", "رسالة تحكم غير متوقعة type=$type أثناء انتظار $expected")
        }
        AppLog.e("l2tp", "مهلة انتظار $expected — إن لم يصل SCCRP فالغالب IPsec إلزامي")
        error("انتهت مهلة انتظار L2TP ($expected)")
    }

    private fun splitLcpOptions(data: ByteArray): Pair<ByteArray, ByteArray> {
        val keep = ArrayList<Byte>()
        val reject = ArrayList<Byte>()
        var i = 0
        while (i + 2 <= data.size) {
            val type = data[i].toInt() and 0xFF
            val len = data[i + 1].toInt() and 0xFF
            if (len < 2 || i + len > data.size) break
            val slice = data.copyOfRange(i, i + len)
            if (type == 7 || type == 8) reject += slice.toList() else keep += slice.toList()
            i += len
        }
        return keep.toByteArray() to reject.toByteArray()
    }

    private fun authName(): String = when (authProto) {
        0 -> "none"
        PppFrame.PAP -> "PAP"
        PppFrame.CHAP -> if (chapAlgo == 0x81) "MSCHAPv2" else "CHAP-$chapAlgo"
        else -> "0x${authProto.toString(16)}"
    }
}
