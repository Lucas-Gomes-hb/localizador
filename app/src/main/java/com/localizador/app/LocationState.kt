package com.localizador.app

import com.google.android.gms.maps.model.LatLng

data class Contact(
    val number: String,
    var emoji: String = "📍",
    var colorArgb: Int = 0xFF1565C0.toInt(),
    var lastLocation: LatLng? = null,
    var lastLocationTime: Long = 0,
    var lastMessage: String? = null,
    val messages: MutableList<ChatMessage> = mutableListOf()
) {
    val name: String get() = emoji
}

object LocationState {
    var userLocation: LatLng? = null
    var contacts: MutableMap<String, Contact> = mutableMapOf()
    var autoShareEnabled = false
    var myNumber: String = ""
    var selectedContactNumber: String? = null
    var partnerMessage: String? = null

    fun getOrCreateContact(number: String): Contact {
        return contacts.getOrPut(number) { Contact(number = number) }
    }

    fun getSelectedContact(): Contact? = selectedContactNumber?.let { contacts[it] }

    val contactList: List<Contact> get() = contacts.values.toList()

    val partnerLocation: LatLng? get() = selectedContactNumber?.let { contacts[it]?.lastLocation }
    val partnerLocationTime: Long
        get() = selectedContactNumber?.let { contacts[it]?.lastLocationTime } ?: 0

    val chatMessages: MutableList<ChatMessage>
        get() = selectedContactNumber?.let { contacts[it]?.messages } ?: mutableListOf()
}
