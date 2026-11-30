package live.zerolag.match.calltest.ui.sales

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.hotspot.WifiNetwork
import live.zerolag.match.calltest.ui.RtlActivity
import org.json.JSONObject

/** خريطة الوكيل ومسار الوصول إليه */
class AgentMapActivity : RtlActivity() {
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_agent_map)
        WifiNetwork.unbindProcess(this)

        val name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "الوكيل" }
        val destLat = intent.getDoubleExtra(EXTRA_LAT, Double.NaN)
        val destLng = intent.getDoubleExtra(EXTRA_LNG, Double.NaN)
        val originLat = intent.getDoubleExtra(EXTRA_ORIGIN_LAT, Double.NaN)
        val originLng = intent.getDoubleExtra(EXTRA_ORIGIN_LNG, Double.NaN)
        val distanceKm = intent.getDoubleExtra(EXTRA_DISTANCE_KM, Double.NaN)

        findViewById<TextView>(R.id.mapTitle).text = name
        findViewById<ImageButton>(R.id.btnMapClose).setOnClickListener { finish() }

        val distanceLabel = when {
            distanceKm.isFinite() -> "يبعد عنك ${GeoDistance.format(distanceKm)}"
            originLat.isFinite() && originLng.isFinite() && destLat.isFinite() && destLng.isFinite() ->
                "يبعد عنك ${GeoDistance.format(GeoDistance.km(originLat, originLng, destLat, destLng))}"
            else -> "موقع الوكيل على الخريطة"
        }
        findViewById<TextView>(R.id.mapDistance).text = distanceLabel

        findViewById<Button>(R.id.btnNavigate).setOnClickListener {
            if (!destLat.isFinite() || !destLng.isFinite()) {
                Toast.makeText(this, "لا يتوفر موقع للوكيل", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            openExternalNavigation(name, destLat, destLng, originLat, originLng)
        }

        web = findViewById(R.id.mapWeb)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.loadsImagesAutomatically = true
        web.settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                view.loadUrl(request.url.toString())
                return true
            }
        }
        if (!destLat.isFinite() || !destLng.isFinite()) {
            Toast.makeText(this, "لا يتوفر موقع للوكيل", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        web.loadDataWithBaseURL(
            "https://www.openstreetmap.org/",
            mapHtml(name, destLat, destLng, originLat, originLng),
            "text/html",
            "utf-8",
            null,
        )
    }

    override fun onDestroy() {
        if (this::web.isInitialized) web.destroy()
        WifiNetwork.bindProcess(this)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (this::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    private fun openExternalNavigation(
        name: String,
        destLat: Double,
        destLng: Double,
        originLat: Double,
        originLng: Double,
    ) {
        val dest = "$destLat,$destLng"
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$dest")).apply {
            setPackage("com.google.android.apps.maps")
        }
        if (nav.resolveActivity(packageManager) != null) {
            startActivity(nav)
            return
        }
        val origin = if (originLat.isFinite() && originLng.isFinite()) {
            "&origin=$originLat,$originLng"
        } else {
            ""
        }
        val webMaps = Uri.parse(
            "https://www.google.com/maps/dir/?api=1&destination=$dest$origin&travelmode=driving",
        )
        val geo = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:$dest?q=$dest(${Uri.encode(name)})"),
        )
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, webMaps)) }
            .recoverCatching { startActivity(geo) }
            .onFailure {
                Toast.makeText(this, "تعذر فتح تطبيق الخرائط", Toast.LENGTH_SHORT).show()
            }
    }

    private fun mapHtml(
        name: String,
        destLat: Double,
        destLng: Double,
        originLat: Double,
        originLng: Double,
    ): String {
        val title = JSONObject.quote(name)
        val hasOrigin = originLat.isFinite() && originLng.isFinite()
        val originJs = if (hasOrigin) "[$originLat,$originLng]" else "null"
        return """
<!DOCTYPE html>
<html lang="ar">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1"/>
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"/>
<style>
  html,body,#map{height:100%;margin:0;background:#0f172a}
  .hint{position:absolute;z-index:500;left:8px;right:8px;top:8px;background:#0f172acc;color:#fff;
        font:14px sans-serif;padding:8px 10px;border-radius:8px;text-align:center}
</style>
</head>
<body>
<div id="map"></div>
<div class="hint" id="hint">جاري رسم المسار…</div>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<script>
  const dest = [$destLat, $destLng];
  const origin = $originJs;
  const name = $title;
  const map = L.map('map');
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; OpenStreetMap'
  }).addTo(map);
  const destMarker = L.marker(dest).addTo(map).bindPopup(name);
  const hint = document.getElementById('hint');
  if (origin) {
    L.marker(origin).addTo(map).bindPopup('موقعك');
    map.fitBounds(L.latLngBounds([origin, dest]).pad(0.2));
    const osrm = 'https://router.project-osrm.org/route/v1/driving/'
      + origin[1] + ',' + origin[0] + ';' + dest[1] + ',' + dest[0]
      + '?overview=full&geometries=geojson';
    fetch(osrm).then(function(r){ return r.json(); }).then(function(data){
      const coords = data && data.routes && data.routes[0] && data.routes[0].geometry
        && data.routes[0].geometry.coordinates;
      if (!coords) throw new Error('no route');
      const latlngs = coords.map(function(c){ return [c[1], c[0]]; });
      L.polyline(latlngs, {color:'#0ea5e9', weight:5}).addTo(map);
      map.fitBounds(L.latLngBounds(latlngs).pad(0.15));
      hint.textContent = 'مسار الوصول إلى ' + name;
    }).catch(function(){
      L.polyline([origin, dest], {color:'#0ea5e9', dashArray:'8,8', weight:4}).addTo(map);
      hint.textContent = 'تعذر جلب المسار التفصيلي — الخط المباشر إلى ' + name;
    });
  } else {
    map.setView(dest, 15);
    destMarker.openPopup();
    hint.textContent = name;
  }
</script>
</body>
</html>
        """.trimIndent()
    }

    companion object {
        const val EXTRA_NAME = "name"
        const val EXTRA_LAT = "lat"
        const val EXTRA_LNG = "lng"
        const val EXTRA_ORIGIN_LAT = "originLat"
        const val EXTRA_ORIGIN_LNG = "originLng"
        const val EXTRA_DISTANCE_KM = "distanceKm"
    }
}
