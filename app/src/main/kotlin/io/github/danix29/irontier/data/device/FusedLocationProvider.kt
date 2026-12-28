package io.github.danix29.irontier.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.checkin.LocationFix
import io.github.danix29.irontier.domain.checkin.LocationOutcome
import io.github.danix29.irontier.domain.checkin.LocationProvider
import java.time.Instant
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Single shot by design. Never call requestLocationUpdates: it would keep the GPS on. */
internal class FusedLocationProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LocationProvider {
    override suspend fun currentFix(): LocationOutcome {
        val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (permission != PackageManager.PERMISSION_GRANTED) return LocationOutcome.PermissionDenied
        val manager = context.getSystemService<LocationManager>()
        if (manager == null || !LocationManagerCompat.isLocationEnabled(manager)) return LocationOutcome.Disabled
        return requestFix()?.toFix()?.let { LocationOutcome.Found(it) } ?: LocationOutcome.Unavailable
    }

    @SuppressLint("MissingPermission") // Checked by the caller; a revocation in between fails the task.
    private suspend fun requestFix(): Location? = suspendCancellableCoroutine { continuation ->
        val cancellation = CancellationTokenSource()
        continuation.invokeOnCancellation { cancellation.cancel() }
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
            .setMaxUpdateAgeMillis(0)
            .setDurationMillis(TIMEOUT_MILLIS)
            .build()
        LocationServices.getFusedLocationProviderClient(context)
            .getCurrentLocation(request, cancellation.token)
            .addOnCompleteListener { task ->
                if (!task.isSuccessful) Log.w(TAG, "location failed: ${task.exception?.javaClass?.simpleName}")
                if (continuation.isActive) continuation.resume(if (task.isSuccessful) task.result else null)
            }
    }

    companion object {
        private const val TAG = "FusedLocationProvider"
        private const val TIMEOUT_MILLIS = 20_000L
    }
}

/** Null unless every number makes sense: some providers, above all fake ones, send NaN or values out of range. */
internal fun Location.toFix(): LocationFix? {
    val isUsable = hasAccuracy() && accuracy.isFinite() && accuracy >= 0 &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0
    if (!isUsable) return null
    return LocationFix(
        point = GeoPoint(latitude, longitude),
        accuracyMeters = accuracy.toDouble(),
        capturedAt = Instant.ofEpochMilli(time),
        isMock = LocationCompat.isMock(this),
    )
}
