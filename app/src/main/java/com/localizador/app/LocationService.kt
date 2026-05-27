package com.localizador.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import com.google.android.gms.maps.model.LatLng

class LocationService : Service() {

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationRequest: LocationRequest
    private lateinit var locationCallback: LocationCallback

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 30000L
        ).apply {
            setMinUpdateIntervalMillis(15000L)
            setWaitForAccurateLocation(true)
        }.build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                for (location in locationResult.locations) {
                    onLocationChanged(location)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = createNotification()
        startForeground(1, notification)

        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION)
            == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
        }

        return START_STICKY
    }

    private fun onLocationChanged(location: Location) {
        LocationState.userLocation = LatLng(location.latitude, location.longitude)

        if (LocationState.autoShareEnabled) {
            val prefs = getSharedPreferences("localizador", Context.MODE_PRIVATE)
            val myNumber = prefs.getString("my_number", "") ?: ""
            val targets = if (LocationState.selectedContactNumber != null)
                listOfNotNull(LocationState.selectedContactNumber)
            else
                LocationState.contacts.keys.toList()
            for (num in targets) {
                try {
                    val passphrase = SmsCodec.resolvePassphrase(myNumber, num)
                    val sms = SmsCodec.encode(location.latitude, location.longitude, null, passphrase)
                    if (sms.isNotBlank()) {
                        @Suppress("DEPRECATION")
                        SmsManager.getDefault().sendTextMessage(num, null, sms, null, null)
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun createNotification(): Notification {
        val channelId = "localizador_location"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Localizador", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Localizador Ativo")
            .setContentText("Compartilhando localização em tempo real")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        try { fusedLocationClient.removeLocationUpdates(locationCallback) } catch (_: Exception) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
