package com.localizador.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telephony.SmsManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

enum class AppScreen { MAP, CONTACTS }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LocatorTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainScreen()
                }
            }
        }
    }
}

fun createMarkerBitmap(emoji: String, bgColor: Color): BitmapDescriptor {
    val size = 96
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = bgColor.toArgb() }
    canvas.drawCircle(size / 2f, size / 2f, size / 2f - 2f, bgPaint)
    val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 6f
    }
    canvas.drawCircle(size / 2f, size / 2f, size / 2f - 4f, borderPaint)
    val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size * 0.45f
        textAlign = android.graphics.Paint.Align.CENTER
    }
    canvas.drawText(emoji, size / 2f, size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
    return BitmapDescriptorFactory.fromBitmap(bmp)
}

private val avatarEmojis = listOf("📍", "😊", "❤️", "⭐", "🏠", "🚗", "✈️", "🐾", "💎", "🌟")
private val markerColorOptions = listOf(
    Color(0xFF1565C0) to "Azul",    Color(0xFFD63B2F) to "Vermelho",
    Color(0xFF2E7D32) to "Verde",   Color(0xFFE65100) to "Laranja",
    Color(0xFF6A1B9A) to "Roxo",    Color(0xFFAD1457) to "Rosa",
    Color(0xFF00695C) to "Teal",    Color(0xFF4E342E) to "Marrom",
)

@Composable
private fun EmojiRow(selected: String, highlightColor: Color, onSelect: (String) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        avatarEmojis.forEach { emoji ->
            val sel = emoji == selected
            Box(
                modifier = Modifier.size(42.dp).clip(CircleShape)
                    .background(if (sel) highlightColor else MaterialTheme.colorScheme.surfaceVariant)
                    .border(if (sel) 2.dp else 0.dp, MaterialTheme.colorScheme.secondary, CircleShape)
                    .clickable { onSelect(emoji) },
                contentAlignment = Alignment.Center
            ) { Text(emoji, fontSize = 20.sp) }
        }
    }
}

@Composable
private fun ColorRow(selected: Color, onSelect: (Color) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        markerColorOptions.forEach { (color, _) ->
            val sel = color == selected
            Box(
                modifier = Modifier.size(34.dp).clip(CircleShape).background(color)
                    .then(if (sel) Modifier.border(3.dp, Color.White, CircleShape) else Modifier.border(2.dp, Color(0x22000000), CircleShape))
                    .clickable { onSelect(color) }
            )
        }
    }
}

@Composable
fun ConfigDialog(
    myEmoji: String, myColor: Color,
    myNumber: String,
    onSave: (String, Color, String) -> Unit,
    onDismiss: () -> Unit
) {
    var lMe by remember { mutableStateOf(myEmoji) }
    var lMC by remember { mutableStateOf(myColor) }
    var lNum by remember { mutableStateOf(myNumber) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurar", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Seu marcador", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                Text("Ícone", style = MaterialTheme.typography.labelMedium); EmojiRow(lMe, lMC) { lMe = it }
                Text("Cor", style = MaterialTheme.typography.labelMedium); ColorRow(lMC) { lMC = it }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Seu número", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                OutlinedTextField(
                    value = lNum,
                    onValueChange = { lNum = it },
                    label = { Text("Seu número (ex: +5511999999999)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = { Button(onClick = { onSave(lMe, lMC, lNum) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun IncomingNotification(
    message: String?,
    contact: Contact?,
    autoDismissMs: Long = 5000L,
    onDismiss: () -> Unit,
    onTap: () -> Unit
) {
    LaunchedEffect(message) {
        if (!message.isNullOrBlank()) {
            delay(autoDismissMs)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = !message.isNullOrBlank() && contact != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut()
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
            elevation = CardDefaults.cardElevation(10.dp),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onTap)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(Color(contact?.colorArgb ?: 0xFF1565C0.toInt())),
                    contentAlignment = Alignment.Center
                ) { Text(contact?.emoji ?: "📍", fontSize = 16.sp) }
                Column {
                    Text(contact?.number ?: "", fontSize = 11.sp, color = Color(0xFF999999))
                    Text(message ?: "", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    isSent: Boolean,
    emoji: String,
    emojiColor: Color
) {
    val bubbleColor = if (isSent) Color(0xFF1A1A1A) else Color(0xFFF0F0F0)
    val textColor = if (isSent) Color.White else Color(0xFF1A1A1A)
    val sdf = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val time = sdf.format(Date(message.timestamp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isSent) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isSent) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(emojiColor),
                contentAlignment = Alignment.Center) { Text(emoji, fontSize = 14.sp) }
            Spacer(Modifier.width(6.dp))
        }

        Column(horizontalAlignment = if (isSent) Alignment.End else Alignment.Start) {
            Box(
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .clip(RoundedCornerShape(
                        topStart = 16.dp, topEnd = 16.dp,
                        bottomStart = if (isSent) 16.dp else 4.dp,
                        bottomEnd = if (isSent) 4.dp else 16.dp
                    ))
                    .background(bubbleColor)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (message.lat != null && message.lng != null) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.LocationOn, null,
                                tint = if (isSent) Color(0xFF90CAF9) else Color(0xFF1565C0),
                                modifier = Modifier.size(14.dp))
                            Text(
                                "${String.format("%.4f", message.lat)}, ${String.format("%.4f", message.lng)}",
                                fontSize = 11.sp,
                                color = if (isSent) Color(0xFF90CAF9) else Color(0xFF666666)
                            )
                        }
                    }
                    if (!message.text.isNullOrBlank()) {
                        Text(message.text, color = textColor, fontSize = 15.sp)
                    }
                }
            }
            Text(time, fontSize = 10.sp, color = Color(0xFF999999),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        }

        if (isSent) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(28.dp).clip(CircleShape).background(emojiColor),
                contentAlignment = Alignment.Center) { Text(emoji, fontSize = 14.sp) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickMessageSheet(
    contacts: List<Contact>,
    selectedContactNumber: String?,
    hasLocation: Boolean,
    onSend: (text: String, includeLocation: Boolean, targetNumber: String) -> Unit,
    onClose: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var attachLocation by remember { mutableStateOf(false) }
    var selectedNum by remember { mutableStateOf(selectedContactNumber ?: contacts.firstOrNull()?.number ?: "") }
    var showPicker by remember { mutableStateOf(false) }
    val currentContact = contacts.find { it.number == selectedNum }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                .clickable { showPicker = true },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val cc = currentContact
            if (cc != null) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(cc.colorArgb)),
                    contentAlignment = Alignment.Center) { Text(cc.emoji, fontSize = 14.sp) }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Enviar para:", fontSize = 11.sp, color = Color(0xFF888888))
                Text(currentContact?.number ?: "Selecione um contato", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            if (contacts.size > 1) {
                Icon(Icons.Default.UnfoldMore, null, tint = Color(0xFF888888), modifier = Modifier.size(18.dp))
            }
        }

        if (showPicker && contacts.size > 1) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F5F5))
            ) {
                Column {
                    contacts.forEach { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedNum = c.number; showPicker = false }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(Color(c.colorArgb)),
                                contentAlignment = Alignment.Center) { Text(c.emoji, fontSize = 12.sp) }
                            Text(c.number, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (c.number == selectedNum) {
                                Icon(Icons.Default.Check, null, tint = Color(0xFF1A1A1A), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconToggleButton(
                checked = attachLocation,
                onCheckedChange = { attachLocation = it && hasLocation }
            ) {
                Icon(
                    if (attachLocation) Icons.Default.LocationOn else Icons.Default.LocationOff,
                    contentDescription = "Localização",
                    tint = if (attachLocation) Color(0xFF1565C0) else Color(0xFFAAAAAA)
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Mensagem...") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp)
            )

            val canSend = (inputText.isNotBlank() || attachLocation) && selectedNum.isNotBlank()
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape)
                    .background(if (canSend) Color(0xFF1A1A1A) else Color(0xFFDDDDDD))
                    .clickable(enabled = canSend) {
                        onSend(inputText.trim(), attachLocation, selectedNum)
                        inputText = ""
                        attachLocation = false
                        onClose()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun ContactListItem(
    contact: Contact,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val lastMsg = contact.messages.lastOrNull()
    val timeStr = if (lastMsg != null) {
        SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(lastMsg.timestamp))
    } else ""

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFFF5F5F5) else Color.White
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(Color(contact.colorArgb)),
                contentAlignment = Alignment.Center
            ) { Text(contact.emoji, fontSize = 22.sp) }

            Column(modifier = Modifier.weight(1f)) {
                Text(contact.number, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (lastMsg != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (lastMsg.direction == ChatMessage.Direction.SENT) "Você: " else "→ " +
                            (lastMsg.text ?: "📍 Localização"),
                        fontSize = 12.sp, color = Color(0xFF888888), maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Spacer(Modifier.height(2.dp))
                    Text("Nenhuma mensagem ainda", fontSize = 12.sp, color = Color(0xFFCCCCCC))
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                if (timeStr.isNotEmpty()) {
                    Text(timeStr, fontSize = 10.sp, color = Color(0xFFAAAAAA))
                }
                if (contact.lastLocation != null) {
                    Spacer(Modifier.height(4.dp))
                    Icon(Icons.Default.LocationOn, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
private fun ContactListScreen(
    contacts: List<Contact>,
    selectedNumber: String?,
    padding: PaddingValues,
    onSelectContact: (String) -> Unit,
    onAddClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(Color.White).padding(padding)) {
        if (contacts.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Person, null, tint = Color(0xFFDDDDDD), modifier = Modifier.size(48.dp))
                    Text("Nenhum contato", color = Color(0xFFAAAAAA), fontSize = 16.sp)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onAddClick) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Adicionar contato")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(contacts) { contact ->
                    ContactListItem(
                        contact = contact,
                        isSelected = contact.number == selectedNumber,
                        onClick = { onSelectContact(contact.number) }
                    )
                }
            }
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                OutlinedButton(onClick = onAddClick, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Adicionar contato")
                }
            }
        }
    }
}

@Composable
private fun ChatDetailScreen(
    messages: List<ChatMessage>,
    contact: Contact?,
    padding: PaddingValues,
    hasLocation: Boolean,
    onSend: (text: String, includeLocation: Boolean) -> Unit,
    onBack: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var attachLocation by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(Color.White).padding(padding)) {
        if (contact != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBack)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color(0xFF1A1A1A))
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(Color(contact.colorArgb)),
                    contentAlignment = Alignment.Center
                ) { Text(contact.emoji, fontSize = 16.sp) }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(contact.number, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (contact.lastLocation != null) {
                        Text("📍 Online", fontSize = 11.sp, color = Color(0xFF4CAF50))
                    }
                }
            }
            HorizontalDivider()
        }

        if (messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Chat, null, tint = Color(0xFFDDDDDD), modifier = Modifier.size(40.dp))
                    Text("Nenhuma mensagem ainda", color = Color(0xFFAAAAAA))
                }
            }
        } else {
            val contactEmoji = contact?.emoji ?: "📍"
            val contactColor = Color(contact?.colorArgb ?: 0xFF1565C0.toInt())
            LazyColumn(
                modifier = Modifier.weight(1f),
                reverseLayout = true,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages.reversed()) { msg ->
                    val isSent = msg.direction == ChatMessage.Direction.SENT
                    ChatBubble(
                        message = msg,
                        isSent = isSent,
                        emoji = if (isSent) "👤" else contactEmoji,
                        emojiColor = if (isSent) Color(0xFF1A1A1A) else contactColor
                    )
                }
            }
        }

        Column(
            Modifier.fillMaxWidth().background(Color.White)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconToggleButton(
                    checked = attachLocation,
                    onCheckedChange = { attachLocation = it && hasLocation }
                ) {
                    Icon(
                        if (attachLocation) Icons.Default.LocationOn else Icons.Default.LocationOff,
                        contentDescription = "Localização",
                        tint = if (attachLocation) Color(0xFF1565C0) else Color(0xFFAAAAAA)
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Mensagem...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp)
                )

                val canSend = inputText.isNotBlank() || attachLocation
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape)
                        .background(if (canSend) Color(0xFF1A1A1A) else Color(0xFFDDDDDD))
                        .clickable(enabled = canSend) {
                            onSend(inputText.trim(), attachLocation)
                            inputText = ""
                            attachLocation = false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

private suspend fun fetchOsrmRoute(start: LatLng, end: LatLng): List<LatLng> = withContext(Dispatchers.IO) {
    try {
        val urlStr = "https://router.project-osrm.org/route/v1/driving/" +
                "${start.longitude},${start.latitude};${end.longitude},${end.latitude}" +
                "?geometries=geojson&overview=full"
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        val reader = BufferedReader(InputStreamReader(conn.inputStream))
        val response = reader.readText()
        reader.close()

        val json = JSONObject(response)
        val routes = json.getJSONArray("routes")
        if (routes.length() == 0) return@withContext emptyList()
        val geometry = routes.getJSONObject(0).getJSONObject("geometry")
        val coords = geometry.getJSONArray("coordinates")
        val points = mutableListOf<LatLng>()
        for (i in 0 until coords.length()) {
            val pair = coords.getJSONArray(i)
            points.add(LatLng(pair.getDouble(1), pair.getDouble(0)))
        }
        points
    } catch (_: Exception) {
        emptyList()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapContent(
    padding: PaddingValues,
    userLocation: LatLng,
    contacts: List<Contact>,
    selectedContactNumber: String?,
    incomingMessage: String?,
    onDismissMessage: () -> Unit,
    onSendViaSheet: (text: String, includeLocation: Boolean, targetNumber: String) -> Unit
) {
    val hasUserLocation = userLocation.latitude != 0.0 || userLocation.longitude != 0.0
    var mapLoaded by remember { mutableStateOf(false) }
    val cameraPositionState = rememberCameraPositionState()
    var showSheet by remember { mutableStateOf(false) }
    var routePoints by remember { mutableStateOf<List<LatLng>>(emptyList()) }

    val selectedContact = selectedContactNumber?.let { num ->
        contacts.find { it.number == num }
    }
    val partnerLoc = selectedContact?.lastLocation
    val hasBoth = hasUserLocation && partnerLoc != null

    val myMarkerIcon: BitmapDescriptor? = remember(mapLoaded) {
        if (!mapLoaded) null else createMarkerBitmap("📍", Color(0xFF1A1A1A))
    }

    LaunchedEffect(userLocation, partnerLoc) {
        if (hasBoth) {
            cameraPositionState.animate(CameraUpdateFactory.newLatLngBounds(
                LatLngBounds.Builder().include(userLocation).include(partnerLoc!!).build(), 140
            ))
        } else if (hasUserLocation) {
            cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(userLocation, 16f))
        }
    }

    LaunchedEffect(userLocation, partnerLoc) {
        if (hasBoth && partnerLoc != null) {
            routePoints = fetchOsrmRoute(userLocation, partnerLoc)
        }
    }

    val hasIncoming = !incomingMessage.isNullOrBlank() && selectedContact != null
    val mapContext = LocalContext.current

    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            onMapLoaded = { mapLoaded = true }
        ) {
            if (hasUserLocation) {
                Marker(
                    state = remember(userLocation) { MarkerState(userLocation) },
                    title = "Você",
                    snippet = "Minha localização",
                    icon = myMarkerIcon
                )
            }
            contacts.forEach { c ->
                val loc = c.lastLocation ?: return@forEach
                val isSelected = c.number == selectedContactNumber
                val icon = remember(c.emoji, c.colorArgb, mapLoaded) {
                    if (!mapLoaded) null else createMarkerBitmap(c.emoji, Color(c.colorArgb))
                }
                Marker(
                    state = remember(loc, c.number) { MarkerState(loc) },
                    title = c.number,
                    snippet = "Última localização recebida",
                    icon = icon,
                    zIndex = if (isSelected) 2f else 1f
                )
            }
            if (routePoints.size >= 2) {
                Polyline(points = routePoints, color = Color(0xFF1A1A1A), width = 5f)
            } else if (hasBoth && partnerLoc != null) {
                Polyline(points = listOf(userLocation, partnerLoc), color = Color(0xFF1A1A1A), width = 5f)
            }
        }

        if (hasIncoming) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                    .fillMaxWidth()
            ) {
                IncomingNotification(
                    message = incomingMessage,
                    contact = selectedContact,
                    onDismiss = onDismissMessage,
                    onTap = { showSheet = true }
                )
            }
        }

        if (hasBoth && partnerLoc != null) {
            val pLoc = partnerLoc
            val distKm = haversineKm(userLocation.latitude, userLocation.longitude, pLoc.latitude, pLoc.longitude)
            val distText = if (distKm < 1.0) "${(distKm * 1000).toInt()}m" else String.format("%.1fkm", distKm)
            val walkMin = (distKm / 5.0 * 60).toInt()
            val driveMin = (distKm / 40.0 * 60).toInt()

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 90.dp)
                    .shadow(8.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White)
                    .clickable {
                        val uri = Uri.parse("https://www.google.com/maps/dir/${userLocation.latitude},${userLocation.longitude}/${pLoc.latitude},${pLoc.longitude}")
                        mapContext.startActivity(Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                    }
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(selectedContact.emoji, fontSize = 16.sp)
                    Text(distText, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1A1A1A))
                    Box(Modifier.size(width = 1.dp, height = 14.dp).background(Color(0xFFDDDDDD)))
                    Text("🚶 ${walkMin}min", fontSize = 13.sp, color = Color(0xFF666666))
                    Box(Modifier.size(width = 1.dp, height = 14.dp).background(Color(0xFFDDDDDD)))
                    Text("🚗 ${driveMin}min", fontSize = 13.sp, color = Color(0xFF666666))
                }
            }
        }

        FloatingActionButton(
            onClick = { showSheet = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 24.dp)
                .size(56.dp),
            containerColor = Color(0xFF1A1A1A),
            contentColor = Color.White,
            shape = CircleShape,
            elevation = FloatingActionButtonDefaults.elevation(8.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.Chat, null, modifier = Modifier.size(24.dp))
        }
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            QuickMessageSheet(
                contacts = contacts,
                selectedContactNumber = selectedContactNumber,
                hasLocation = hasUserLocation,
                onSend = { text, includeLocation, target ->
                    onSendViaSheet(text, includeLocation, target)
                    showSheet = false
                },
                onClose = { showSheet = false }
            )
        }
    }
}

private fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val R = 6371.0; val dLat = (lat2 - lat1) * PI / 180.0; val dLng = (lng2 - lng1) * PI / 180.0
    val a = sin(dLat / 2).pow(2) + cos(lat1 * PI / 180.0) * cos(lat2 * PI / 180.0) * sin(dLng / 2).pow(2)
    return R * 2 * atan2(sqrt(a), sqrt(1 - a))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("localizador", Context.MODE_PRIVATE) }

    var showConfig by remember { mutableStateOf(false) }
    var myEmoji by remember { mutableStateOf(prefs.getString("my_emoji", "📍") ?: "📍") }
    var myColorInt by remember { mutableStateOf(prefs.getInt("my_color", Color(0xFF1565C0).toArgb())) }
    var currentScreen by remember { mutableStateOf(AppScreen.MAP) }
    var myNumber by remember { mutableStateOf(prefs.getString("my_number", "") ?: "") }
    var chatMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var partnerMessage by remember { mutableStateOf<String?>(null) }
    var showAddContact by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ -> }
    val smsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var selectedContactNumber by remember { mutableStateOf<String?>(null) }

    var chattingWith by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("localizador_chat", "Chat", NotificationManager.IMPORTANCE_HIGH)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val noNotif = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (noNotif) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val noLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
        val noSms = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED
        val noRcv = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED
        if (noLoc || noRcv) locationPermissionLauncher.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.RECEIVE_SMS
        ))
        if (noSms) smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
        ContextCompat.startForegroundService(context, Intent(context, LocationService::class.java))
        myNumber = prefs.getString("my_number", "") ?: ""
        LocationState.myNumber = myNumber

        val savedContacts = prefs.getString("saved_contacts", "") ?: ""
        if (savedContacts.isNotBlank()) {
            savedContacts.split("|").forEach { entry ->
                val parts = entry.split(",")
                if (parts.size >= 3) {
                    val num = parts[0]
                    if (num.isNotBlank()) {
                        val c = LocationState.getOrCreateContact(num)
                        c.emoji = parts[1].ifBlank { "📍" }
                        c.colorArgb = parts[2].toIntOrNull() ?: 0xFF1565C0.toInt()
                    }
                }
            }
        }
        val oldPartner = prefs.getString("partner_number", "") ?: ""
        if (oldPartner.isNotBlank() && !LocationState.contacts.containsKey(oldPartner)) {
            val c = LocationState.getOrCreateContact(oldPartner)
            c.emoji = prefs.getString("partner_emoji", "❤️") ?: "❤️"
            c.colorArgb = prefs.getInt("partner_color", 0xFFD63B2F.toInt())
        }

        if (LocationState.contacts.isNotEmpty()) {
            selectedContactNumber = LocationState.contacts.keys.first()
            LocationState.selectedContactNumber = selectedContactNumber
        }
        val data = LocationState.contacts.values.joinToString("|") { c ->
            "${c.number},${c.emoji},${c.colorArgb}"
        }
        prefs.edit().putString("saved_contacts", data).apply()
    }

    var userLocation by remember { mutableStateOf(LatLng(0.0, 0.0)) }
    var partnerLocation by remember { mutableStateOf<LatLng?>(null) }

    fun sendSms(text: String?, lat: Double?, lng: Double?, targetNumber: String) {
        if (targetNumber.isBlank()) return
        val passphrase = SmsCodec.resolvePassphrase(myNumber, targetNumber)
        val sms = SmsCodec.encode(lat, lng, text, passphrase)
        if (sms.isBlank()) return
        @Suppress("DEPRECATION")
        SmsManager.getDefault().sendTextMessage(targetNumber, null, sms, null, null)
        val contact = LocationState.getOrCreateContact(targetNumber)
        contact.messages.add(ChatMessage(
            direction = ChatMessage.Direction.SENT,
            text = text, lat = lat, lng = lng
        ))
    }

    fun saveContactsPrefs() {
        val data = LocationState.contacts.values.joinToString("|") { c ->
            "${c.number},${c.emoji},${c.colorArgb}"
        }
        prefs.edit().putString("saved_contacts", data).apply()
    }

    LaunchedEffect(Unit) {
        while (true) {
            LocationState.userLocation?.let { userLocation = it }
            val selNum = selectedContactNumber
            if (selNum != null) {
                LocationState.contacts[selNum]?.lastLocation?.let { partnerLocation = it }
            }
            partnerMessage = LocationState.partnerMessage
            contacts = LocationState.contactList
            if (selectedContactNumber == null && contacts.isNotEmpty()) {
                selectedContactNumber = contacts.first().number
                LocationState.selectedContactNumber = selectedContactNumber
            }
            val msgTarget = chattingWith ?: selectedContactNumber
            if (msgTarget != null) {
                val c = LocationState.contacts[msgTarget]
                chatMessages = c?.messages?.toList() ?: emptyList()
            }
            if (chattingWith != null && !LocationState.contacts.containsKey(chattingWith)) {
                chattingWith = null
            }
            delay(1000)
        }
    }

    val hasUserLocation = userLocation.latitude != 0.0 || userLocation.longitude != 0.0

    fun handleSaveConfig(e1: String, c1: Color, num: String) {
        myEmoji = e1; myColorInt = c1.toArgb(); myNumber = num
        prefs.edit().putString("my_emoji", e1).putInt("my_color", c1.toArgb())
            .putString("my_number", num).apply()
        LocationState.myNumber = num
        saveContactsPrefs()
        showConfig = false
    }

    fun handleAddContact(num: String, emoji: String, color: Color) {
        val c = LocationState.getOrCreateContact(num)
        c.emoji = emoji
        c.colorArgb = color.toArgb()
        if (selectedContactNumber == null) {
            selectedContactNumber = num
            LocationState.selectedContactNumber = num
        }
        saveContactsPrefs()
        showAddContact = false
    }

    fun handleRemoveContact(num: String) {
        LocationState.contacts.remove(num)
        if (selectedContactNumber == num) {
            selectedContactNumber = LocationState.contacts.keys.firstOrNull()
            LocationState.selectedContactNumber = selectedContactNumber
        }
        if (chattingWith == num) chattingWith = null
        saveContactsPrefs()
    }

    if (showConfig) {
        ConfigDialog(
            myEmoji = myEmoji, myColor = Color(myColorInt),
            myNumber = myNumber,
            onSave = ::handleSaveConfig,
            onDismiss = { showConfig = false }
        )
    }

    if (showAddContact) {
        AddContactDialog(
            onAdd = ::handleAddContact,
            onDismiss = { showAddContact = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            painter = painterResource(id = R.drawable.logo),
                            contentDescription = null,
                            modifier = Modifier.size(44.dp).clip(CircleShape),
                            tint = Color.Unspecified
                        )
                        Text("Localizador", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color(0xFF1A1A1A))
                    }
                },
                actions = {
                    IconButton(onClick = { showConfig = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Configurações", tint = Color(0xFF1A1A1A))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    titleContentColor = Color(0xFF1A1A1A),
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentScreen == AppScreen.MAP,
                    onClick = { currentScreen = AppScreen.MAP },
                    icon = { Icon(Icons.Default.Map, null) },
                    label = { Text("Mapa") }
                )
                NavigationBarItem(
                    selected = currentScreen == AppScreen.CONTACTS,
                    onClick = { currentScreen = AppScreen.CONTACTS },
                    icon = { Icon(Icons.AutoMirrored.Filled.Chat, null) },
                    label = { Text("Contatos") }
                )
            }
        }
    ) { padding ->
        when (currentScreen) {
            AppScreen.MAP -> MapContent(
                padding = padding,
                userLocation = userLocation,
                contacts = contacts,
                selectedContactNumber = selectedContactNumber,
                incomingMessage = partnerMessage,
                onDismissMessage = { partnerMessage = null; LocationState.partnerMessage = null },
                onSendViaSheet = { text, includeLocation, target ->
                    sendSms(text.ifBlank { null },
                        lat = if (includeLocation) LocationState.userLocation?.latitude else null,
                        lng = if (includeLocation) LocationState.userLocation?.longitude else null,
                        targetNumber = target)
                    if (target != selectedContactNumber) {
                        selectedContactNumber = target
                        LocationState.selectedContactNumber = target
                    }
                },
            )
            AppScreen.CONTACTS -> {
                if (chattingWith != null) {
                    val c = LocationState.contacts[chattingWith]
                    ChatDetailScreen(
                        messages = chatMessages,
                        contact = c,
                        padding = padding,
                        hasLocation = hasUserLocation,
                        onSend = { text, includeLocation ->
                            val t = chattingWith
                            if (t != null) {
                                val loc = if (includeLocation) LocationState.userLocation else null
                                sendSms(text.ifBlank { null }, lat = loc?.latitude, lng = loc?.longitude, targetNumber = t)
                            }
                        },
                        onBack = { chattingWith = null }
                    )
                } else {
                    ContactListScreen(
                        contacts = contacts,
                        selectedNumber = selectedContactNumber,
                        padding = padding,
                        onSelectContact = { num ->
                            selectedContactNumber = num
                            LocationState.selectedContactNumber = num
                            chattingWith = num
                        },
                        onAddClick = { showAddContact = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun AddContactDialog(
    onAdd: (String, String, Color) -> Unit,
    onDismiss: () -> Unit
) {
    var newNum by remember { mutableStateOf("") }
    var newEmoji by remember { mutableStateOf("📍") }
    var newColor by remember { mutableStateOf(Color(0xFF1565C0)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar contato", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = newNum,
                    onValueChange = { newNum = it },
                    label = { Text("Número do contato") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Text("Ícone", style = MaterialTheme.typography.labelMedium)
                EmojiRow(newEmoji, newColor) { newEmoji = it }
                Text("Cor", style = MaterialTheme.typography.labelMedium)
                ColorRow(newColor) { newColor = it }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(newNum, newEmoji, newColor) },
                enabled = newNum.isNotBlank()
            ) { Text("Adicionar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
