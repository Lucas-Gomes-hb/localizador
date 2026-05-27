package com.localizador.app

import com.google.android.gms.maps.model.LatLng

object LocationState {
    var userLocation: LatLng? = null
    var partnerLocation: LatLng? = null
    var partnerLocationTime: Long = 0
    var partnerMessage: String? = null
    var autoShareEnabled = false
    var myNumber: String = ""
    var partnerNumber: String = ""
    val chatMessages: MutableList<ChatMessage> = mutableListOf()
}
