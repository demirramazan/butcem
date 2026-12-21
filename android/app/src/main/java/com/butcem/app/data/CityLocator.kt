package com.butcem.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Telefonun (yaklaşık) konumundan ili bulur. Konum hiçbir yere gönderilmez:
 * en yakın il merkezi Iller listesiyle cihazda hesaplanır.
 */
object CityLocator {
    @SuppressLint("MissingPermission") // çağıran izin aldıktan sonra kullanır
    suspend fun currentCity(ctx: Context): String? {
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        fun last(): Location? = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }

        var loc = last()?.takeIf { System.currentTimeMillis() - it.time < 30 * 60 * 1000 }
        if (loc == null && Build.VERSION.SDK_INT >= 30 && providers.isNotEmpty()) {
            loc = withTimeoutOrNull(12_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    lm.getCurrentLocation(providers.first(), null, ctx.mainExecutor) { cont.resume(it) }
                }
            }
        }
        if (loc == null) loc = last()
        return loc?.let { Iller.nearest(it.latitude, it.longitude) }?.takeIf { it.second < 250 }?.first
    }
}
