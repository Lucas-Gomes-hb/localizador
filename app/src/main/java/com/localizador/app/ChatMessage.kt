package com.localizador.app

data class ChatMessage(
    val id: Long = System.currentTimeMillis(),
    val direction: Direction,
    val text: String?,
    val lat: Double?,
    val lng: Double?,
    val timestamp: Long = System.currentTimeMillis()
) {
    enum class Direction { SENT, RECEIVED }
}
