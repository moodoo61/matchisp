package live.zerolag.match.calltest.content

data class BrandInfo(
    val name: String = "",
    val logoUrl: String = "",
)

data class ImageAd(
    val url: String = "",
    val link: String = "",
)

data class FeatureItem(
    val id: String = "",
    val title: String = "",
    val icon: String = "",
    val imageUrl: String = "",
)

data class SpeedOption(
    val id: String = "",
    val value: String = "",
    val name: String = "",
    val default: Boolean = false,
)

data class PackageItem(
    val id: String = "",
    val name: String = "",
    val price: Double = 0.0,
    val time: String = "",
    val download: String = "",
    val validity: String = "",
)

data class ServiceItem(
    val name: String = "",
    val url: String = "",
    val icon: String = "",
)

data class ContactItem(
    val contactType: String = "",
    val display: String = "",
    val value: String = "",
    val notes: String = "",
)

data class AgentItem(
    val name: String = "",
    val shop: String = "",
    val address: String = "",
    val phone: String = "",
    val region: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val regionLatitude: Double? = null,
    val regionLongitude: Double? = null,
    val distanceKm: Double? = null,
    val regionDistanceKm: Double? = null,
) {
    fun mapLatitude(): Double? = latitude ?: regionLatitude
    fun mapLongitude(): Double? = longitude ?: regionLongitude
    fun hasMapPoint(): Boolean = mapLatitude() != null && mapLongitude() != null
}

data class SecurityConfig(
    val enabled: Boolean = true,
    val tryCount: Int = 10,
    val blockMinutes: Int = 2,
)

data class ExternalAuthConfig(
    val enabled: Boolean = false,
    val mode: String = "",
    val loginUrl: String = "",
    val remoteUrl: String = "",
    val linkLabel: String = "الدخول كمشترك",
)

data class LoginContentBundle(
    val brand: BrandInfo = BrandInfo(),
    val ads: List<ImageAd> = emptyList(),
    val ticker: List<String> = emptyList(),
    val features: List<FeatureItem> = emptyList(),
    val speeds: List<SpeedOption> = emptyList(),
    val packages: List<PackageItem> = emptyList(),
    val services: List<ServiceItem> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    val agents: List<AgentItem> = emptyList(),
    val security: SecurityConfig = SecurityConfig(),
    val externalAuth: ExternalAuthConfig = ExternalAuthConfig(),
    val statusServices: List<ServiceItem> = emptyList(),
    val morePageUrl: String = "",
)
