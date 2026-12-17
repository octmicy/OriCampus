package cn.edu.xyc.campus.data.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.amap.api.location.AMapLocationClient
import com.amap.api.maps.MapsInitializer
import com.amap.api.maps.model.LatLng
import com.amap.api.services.core.ServiceSettings
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.poisearch.PoiSearchV2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CampusPoi(val name: String, val address: String, val point: LatLng)

object AmapService {
    const val POLICY = "https://lbs.amap.com/pages/privacy/"

    fun confirmPrivacy(context: Context, agreed: Boolean) {
        MapsInitializer.updatePrivacyShow(context, true, true)
        MapsInitializer.updatePrivacyAgree(context, agreed)
        ServiceSettings.updatePrivacyShow(context, true, true)
        ServiceSettings.updatePrivacyAgree(context, agreed)
        AMapLocationClient.updatePrivacyShow(context, true, true)
        AMapLocationClient.updatePrivacyAgree(context, agreed)
    }

    suspend fun search(context: Context, term: String, center: LatLng? = null): List<CampusPoi> = withContext(Dispatchers.IO) {
        val keyword = if (center == null) CampusPlaces.SCHOOL else CampusPlaces.nearbyKeyword(term)
        val query = PoiSearchV2.Query(keyword, "", "新余市").apply {
            cityLimit = true
            if (center == null) showFields = PoiSearchV2.ShowFields(PoiSearchV2.ShowFields.CHILDREN)
            pageSize = 20
        }
        val search = PoiSearchV2(context.applicationContext, query)
        if (center != null) {
            search.bound = PoiSearchV2.SearchBound(LatLonPoint(center.latitude, center.longitude), 1100)
        }
        val result = search.searchPOI()
        buildList {
            for (poi in result.pois.orEmpty()) {
                val p = poi.latLonPoint ?: continue
                val name = poi.title?.takeIf { it.isNotBlank() } ?: continue
                if (center == null && name != CampusPlaces.SCHOOL) continue
                if (center != null && !CampusPlaces.matches(term, name)) continue
                add(CampusPoi(name, poi.snippet.orEmpty(), LatLng(p.latitude, p.longitude)))
                if (center == null) {
                    for (child in poi.subPois.orEmpty()) {
                        val point = child.latLonPoint ?: continue
                        val title = child.title?.takeIf { it.isNotBlank() } ?: continue
                        add(CampusPoi(title, child.snippet.orEmpty(), LatLng(point.latitude, point.longitude)))
                    }
                    break
                }
            }
        }
    }

    fun externalSearch(context: Context, text: String) {
        val term = CampusPlaces.query(text)
        val app = Uri.parse("androidamap://poi").buildUpon()
            .appendQueryParameter("sourceApplication", context.packageName)
            .appendQueryParameter("keywords", term).appendQueryParameter("dev", "0").build()
        val web = Uri.parse("https://uri.amap.com/search").buildUpon()
            .appendQueryParameter("keyword", term).appendQueryParameter("city", "新余市")
            .appendQueryParameter("src", context.packageName).build()
        open(context, app, web)
    }

    fun walk(context: Context, poi: CampusPoi) {
        val app = Uri.parse("amapuri://route/plan/").buildUpon()
            .appendQueryParameter("dlat", poi.point.latitude.toString())
            .appendQueryParameter("dlon", poi.point.longitude.toString())
            .appendQueryParameter("dname", poi.name)
            .appendQueryParameter("dev", "0").appendQueryParameter("t", "2").build()
        val web = Uri.parse("https://uri.amap.com/navigation").buildUpon()
            .appendQueryParameter("to", "${poi.point.longitude},${poi.point.latitude},${poi.name}")
            .appendQueryParameter("mode", "walk").appendQueryParameter("coordinate", "gaode")
            .appendQueryParameter("src", context.packageName).build()
        open(context, app, web)
    }

    private fun open(context: Context, app: Uri, web: Uri) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, app).setPackage("com.autonavi.minimap"))
        } catch (_: ActivityNotFoundException) {
            openWeb(context, web)
        }
    }

    fun openWeb(context: Context, uri: Uri) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "未找到可用的浏览器", Toast.LENGTH_SHORT).show()
        }
    }
}
