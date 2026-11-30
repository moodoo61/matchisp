package live.zerolag.match.calltest.hotspot

data class MikroTikLoginContext(
    val loginAction: String,
    val chapId: String?,
    val chapChallenge: String?,
    val mac: String?,
    val linkLogin: String?,
    val linkOrig: String?,
    val error: String?,
)

data class MikroTikStatus(
    val loggedIn: Boolean,
    val username: String?,
    val htmlSnippet: String = "",
)
