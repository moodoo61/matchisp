package live.zerolag.match.calltest.hotspot

/**
 * حالة جلسة الهوتسبوت في عملية التطبيق — بوابة خدمة الاتصال.
 */
object HotspotSession {
    @Volatile var authenticated: Boolean = false
        private set
    @Volatile var gateway: String = ""
        private set
    @Volatile var username: String = ""
        private set
    @Volatile var baseUrl: String = ""
        private set

    fun markLoggedIn(gateway: String, baseUrl: String, username: String) {
        this.authenticated = true
        this.gateway = gateway
        this.baseUrl = baseUrl
        if (username.isNotBlank()) this.username = username
    }

    fun markLoggedOut() {
        authenticated = false
        username = ""
    }

    fun applyProbe(gateway: GatewayResolver.Result, status: MikroTikStatus) {
        this.gateway = gateway.gateway
        this.baseUrl = gateway.baseUrl
        if (status.loggedIn) {
            authenticated = true
            if (!status.username.isNullOrBlank()) username = status.username
        } else {
            authenticated = false
            username = ""
        }
    }
}
