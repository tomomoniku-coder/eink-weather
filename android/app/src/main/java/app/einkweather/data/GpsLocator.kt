package app.einkweather.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * 端末の位置から、その位置を含む気象庁の地域（一次細分区域）を決める。
 * 判定はアプリに組み込んだ地域境界データ（assets/class10s.json）で行い、位置情報は外部に送らない
 */
class GpsLocator(private val context: Context) {
    private class Region(val code: String, val polys: List<List<DoubleArray>>, val minX: Double, val minY: Double, val maxX: Double, val maxY: Double)

    private val regions: List<Region> by lazy { loadRegions() }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** 現在地の地域コード。許可がない・位置が取れない・日本の外のときは null */
    suspend fun currentAreaCode(): String? {
        if (!hasPermission()) return null
        val loc = currentLocation() ?: return null
        return withContext(Dispatchers.Default) { areaAt(loc.latitude, loc.longitude) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        // 通信網とGPSの両方に問い合わせ、先に位置が返ってきた方を使う
        val fresh = coroutineScope {
            val ch = Channel<Location?>(Channel.UNLIMITED)
            val jobs = providers.filter { it != LocationManager.PASSIVE_PROVIDER }.map { p ->
                launch {
                    ch.send(
                        withTimeoutOrNull(20_000) {
                            suspendCancellableCoroutine<Location?> { cont ->
                                val signal = CancellationSignal()
                                cont.invokeOnCancellation { signal.cancel() }
                                LocationManagerCompat.getCurrentLocation(lm, p, signal, Executors.newSingleThreadExecutor()) { cont.resume(it) }
                            }
                        },
                    )
                }
            }
            var found: Location? = null
            repeat(jobs.size) { if (found == null) found = ch.receive() }
            jobs.forEach { it.cancel() }
            found
        }
        if (fresh != null) return fresh
        return providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }

    fun areaAt(lat: Double, lon: Double): String? {
        return regions.firstOrNull { r ->
            lon in r.minX..r.maxX && lat in r.minY..r.maxY && r.polys.any { inside(it, lon, lat) }
        }?.code
    }

    /** 点が多角形の中にあるか（交差数で判定） */
    private fun inside(ring: List<DoubleArray>, x: Double, y: Double): Boolean {
        var c = false
        var j = ring.size - 1
        for (i in ring.indices) {
            val xi = ring[i][0]; val yi = ring[i][1]; val xj = ring[j][0]; val yj = ring[j][1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c
            j = i
        }
        return c
    }

    private fun loadRegions(): List<Region> {
        val root = JSONObject(context.assets.open("class10s.json").bufferedReader().use { it.readText() })
        val features = root.getJSONArray("features")
        return (0 until features.length()).map { i ->
            val f = features.getJSONObject(i)
            val g = f.getJSONObject("geometry")
            val coords = g.getJSONArray("coordinates")
            val polys = mutableListOf<List<DoubleArray>>()
            fun ring(a: JSONArray) = (0 until a.length()).map { k -> a.getJSONArray(k).let { doubleArrayOf(it.getDouble(0), it.getDouble(1)) } }
            if (g.getString("type") == "MultiPolygon") {
                for (p in 0 until coords.length()) polys += ring(coords.getJSONArray(p).getJSONArray(0))
            } else {
                polys += ring(coords.getJSONArray(0))
            }
            val all = polys.flatten()
            Region(
                f.getJSONObject("properties").getString("code"), polys,
                all.minOf { it[0] }, all.minOf { it[1] }, all.maxOf { it[0] }, all.maxOf { it[1] },
            )
        }
    }
}
