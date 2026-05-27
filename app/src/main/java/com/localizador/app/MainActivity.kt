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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.text.style.TextAlign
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
import kotlinx.coroutines.delay
import kotlin.math.*
import java.text.SimpleDateFormat
import java.util.*

enum class AppScreen { MAP, CHAT }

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
    partnerEmoji: String, partnerColor: Color,
    myNumber: String,
    onSave: (String, Color, String, Color, String) -> Unit,
    onDismiss: () -> Unit
) {
    var lMe by remember { mutableStateOf(myEmoji) }
    var lMC by remember { mutableStateOf(myColor) }
    var lPe by remember { mutableStateOf(partnerEmoji) }
    var lPC by remember { mutableStateOf(partnerColor) }
    var lNum by remember { mutableStateOf(myNumber) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurar", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Seu marcador", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                Text("Ícone", style = MaterialTheme.typography.labelMedium); EmojiRow(lMe, lMC) { lMe = it }
                Text("Cor", style = MaterialTheme.typography.labelMedium); ColorRow(lMC) { lMC = it }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Marcador do(a) parceiro(a)", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                Text("Ícone", style = MaterialTheme.typography.labelMedium); EmojiRow(lPe, lPC) { lPe = it }
                Text("Cor", style = MaterialTheme.typography.labelMedium); ColorRow(lPC) { lPC = it }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Seu número", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                Text("Usado para derivar a chave de criptografia automaticamente", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = lNum,
                    onValueChange = { lNum = it },
                    label = { Text("Seu número (ex: +5511999999999)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                if (lNum.isNotBlank()) {
                    Text("Chave derivada dos dois números — SMS sempre criptografados",
                        style = MaterialTheme.typography.labelSmall, color = Color(0xFF2E7D32))
                } else {
                    Text("Informe seu número para ativar a criptografia",
                        style = MaterialTheme.typography.labelSmall, color = Color(0xFFE65100))
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(lMe, lMC, lPe, lPC, lNum) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun MessageNotification(partnerMessage: String?, partnerEmoji: String, partnerColorInt: Int) {
    AnimatedVisibility(
        visible = !partnerMessage.isNullOrBlank(),
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut()
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
            elevation = CardDefaults.cardElevation(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(Color(partnerColorInt)),
                    contentAlignment = Alignment.Center
                ) { Text(partnerEmoji, fontSize = 16.sp) }
                Column {
                    Text("Parceiro(a)", fontSize = 11.sp, color = Color(0xFF999999))
                    Text(partnerMessage ?: "", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    partnerEmoji: String, partnerColorInt: Int,
    myEmoji: String, myColorInt: Int
) {
    val isSent = message.direction == ChatMessage.Direction.SENT
    val bubbleColor = if (isSent) Color(0xFF1A1A1A) else Color(0xFFF0F0F0)
    val textColor = if (isSent) Color.White else Color(0xFF1A1A1A)
    val emoji = if (isSent) myEmoji else partnerEmoji
    val emojiColor = if (isSent) Color(myColorInt) else Color(partnerColorInt)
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

@Composable
private fun ChatScreen(
    padding: PaddingValues,
    messages: List<ChatMessage>,
    partnerEmoji: String, partnerColorInt: Int,
    myEmoji: String, myColorInt: Int,
    hasLocation: Boolean,
    onSend: (text: String, includeLocation: Boolean) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var attachLocation by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
        if (messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Nenhuma mensagem ainda", color = Color(0xFFAAAAAA))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                reverseLayout = true,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages.reversed()) { msg ->
                    ChatBubble(msg, partnerEmoji, partnerColorInt, myEmoji, myColorInt)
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

@Composable
private fun MapContent(
    padding: PaddingValues,
    userLocation: LatLng,
    partnerLocation: LatLng?,
    partnerMessage: String?,
    partnerEmoji: String, partnerColorInt: Int,
    myEmoji: String, myColorInt: Int,
    partnerNumber: String,
    onPartnerNumberChange: (String) -> Unit,
    onSendLocation: (message: String) -> Unit,
    onOpenMaps: () -> Unit
) {
    val hasUserLocation = userLocation.latitude != 0.0 || userLocation.longitude != 0.0
    var myMessage by remember { mutableStateOf("") }
    var autoShare by remember { mutableStateOf(false) }
    var showNumberEdit by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
        Box(modifier = Modifier.weight(1f)) {
            var mapLoaded by remember { mutableStateOf(false) }
            val cameraPositionState = rememberCameraPositionState()
            val hasBoth = hasUserLocation && partnerLocation != null

            val myMarkerIcon: BitmapDescriptor? = remember(myEmoji, myColorInt, mapLoaded) {
                if (!mapLoaded) null else createMarkerBitmap(myEmoji, Color(myColorInt))
            }
            val partnerMarkerIcon: BitmapDescriptor? = remember(partnerEmoji, partnerColorInt, mapLoaded) {
                if (!mapLoaded) null else createMarkerBitmap(partnerEmoji, Color(partnerColorInt))
            }

            LaunchedEffect(userLocation, partnerLocation) {
                if (hasBoth) {
                    cameraPositionState.animate(CameraUpdateFactory.newLatLngBounds(
                        LatLngBounds.Builder().include(userLocation).include(partnerLocation!!).build(), 140
                    ))
                } else if (hasUserLocation) {
                    cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(userLocation, 16f))
                }
            }

            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                onMapLoaded = { mapLoaded = true }
            ) {
                if (hasUserLocation) Marker(
                    state = remember(userLocation) { MarkerState(userLocation) },
                    title = "Você", snippet = "Minha localização", icon = myMarkerIcon
                )
                partnerLocation?.let { loc ->
                    Marker(
                        state = remember(loc) { MarkerState(loc) },
                        title = "Parceiro(a)", snippet = "Última localização recebida", icon = partnerMarkerIcon
                    )
                }
                if (hasBoth) Polyline(points = listOf(userLocation, partnerLocation!!), color = AppRed, width = 6f)
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                    .fillMaxWidth()
            ) {
                MessageNotification(partnerMessage, partnerEmoji, partnerColorInt)
            }

            if (hasBoth) {
                val pLoc = partnerLocation!!
                val distKm = haversineKm(userLocation.latitude, userLocation.longitude, pLoc.latitude, pLoc.longitude)
                val distText = if (distKm < 1.0) "${(distKm * 1000).toInt()}m" else String.format("%.1fkm", distKm)
                val walkMin = (distKm / 5.0 * 60).toInt()
                val driveMin = (distKm / 40.0 * 60).toInt()

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                        .shadow(6.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .clickable(onClick = onOpenMaps)
                        .padding(horizontal = 20.dp, vertical = 11.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📍 $distText", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1A1A1A))
                        Box(modifier = Modifier.size(width = 1.dp, height = 16.dp).background(Color(0xFFDDDDDD)))
                        Text("🚶 ${walkMin}min", fontSize = 13.sp, color = Color(0xFF666666))
                        Box(modifier = Modifier.size(width = 1.dp, height = 16.dp).background(Color(0xFFDDDDDD)))
                        Text("🚗 ${driveMin}min", fontSize = 13.sp, color = Color(0xFF666666))
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(elevation = 16.dp, shape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp))
                .background(Color.White)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 40.dp, height = 4.dp).clip(CircleShape).background(Color(0xFFE0E0E0)))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF5F5F5))
                    .clickable { showNumberEdit = !showNumberEdit }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Phone, null, tint = Color(0xFF888888), modifier = Modifier.size(17.dp))
                    Text(
                        if (partnerNumber.isBlank()) "Adicionar número do parceiro" else partnerNumber,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (partnerNumber.isBlank()) Color(0xFFAAAAAA) else Color(0xFF1A1A1A),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.Edit, null, tint = Color(0xFFAAAAAA), modifier = Modifier.size(15.dp))
            }

            AnimatedVisibility(visible = showNumberEdit, enter = expandVertically(), exit = shrinkVertically()) {
                OutlinedTextField(
                    value = partnerNumber,
                    onValueChange = onPartnerNumberChange,
                    label = { Text("Número (ex: +5511999999999)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF5F5F5))
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                ) {
                    androidx.compose.material3.TextField(
                        value = myMessage,
                        onValueChange = { myMessage = it },
                        placeholder = { Text("Escreva uma mensagem...", color = Color(0xFFAAAAAA)) },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            unfocusedContainerColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val canSend = hasUserLocation && partnerNumber.isNotBlank()
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(if (canSend) Color(0xFF1A1A1A) else Color(0xFFDDDDDD))
                        .clickable(enabled = canSend) { onSendLocation(myMessage); myMessage = "" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Switch(
                        checked = autoShare,
                        onCheckedChange = { autoShare = it; LocationState.autoShareEnabled = it },
                        modifier = Modifier.height(24.dp)
                    )
                    Text("Auto", style = MaterialTheme.typography.bodySmall, color = Color(0xFF888888))
                }
                Text(
                    if (hasUserLocation) "${String.format("%.4f", userLocation.latitude)}, ${String.format("%.4f", userLocation.longitude)}"
                    else "Aguardando GPS...",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFAAAAAA),
                    textAlign = TextAlign.End
                )
            }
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

    var partnerNumber by remember { mutableStateOf(prefs.getString("partner_number", "") ?: "") }
    var showConfig by remember { mutableStateOf(false) }

    var myEmoji by remember { mutableStateOf(prefs.getString("my_emoji", "📍") ?: "📍") }
    var myColorInt by remember { mutableStateOf(prefs.getInt("my_color", Color(0xFF1565C0).toArgb())) }
    var partnerEmoji by remember { mutableStateOf(prefs.getString("partner_emoji", "❤️") ?: "❤️") }
    var partnerColorInt by remember { mutableStateOf(prefs.getInt("partner_color", Color(0xFFD63B2F).toArgb())) }

    var currentScreen by remember { mutableStateOf(AppScreen.MAP) }
    var myNumber by remember { mutableStateOf(prefs.getString("my_number", "") ?: "") }
    var chatMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ -> }
    val smsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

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
        val saved = prefs.getString("partner_number", "") ?: ""
        partnerNumber = saved; LocationState.partnerNumber = saved
        myNumber = prefs.getString("my_number", "") ?: ""
        LocationState.myNumber = myNumber
    }

    var userLocation by remember { mutableStateOf(LatLng(0.0, 0.0)) }
    var partnerLocation by remember { mutableStateOf<LatLng?>(null) }
    var partnerMessage by remember { mutableStateOf<String?>(null) }

    fun sendSms(text: String?, lat: Double?, lng: Double?) {
        if (partnerNumber.isBlank()) return
        val passphrase = SmsCodec.resolvePassphrase(myNumber, partnerNumber)
        val sms = SmsCodec.encode(lat, lng, text, passphrase)
        if (sms.isBlank()) return
        @Suppress("DEPRECATION")
        SmsManager.getDefault().sendTextMessage(partnerNumber, null, sms, null, null)
        LocationState.chatMessages.add(ChatMessage(
            direction = ChatMessage.Direction.SENT,
            text = text, lat = lat, lng = lng
        ))
    }

    LaunchedEffect(Unit) {
        while (true) {
            LocationState.userLocation?.let { userLocation = it }
            LocationState.partnerLocation?.let { partnerLocation = it }
            partnerMessage = LocationState.partnerMessage
            chatMessages = LocationState.chatMessages.toList()
            delay(1000)
        }
    }

    val hasUserLocation = userLocation.latitude != 0.0 || userLocation.longitude != 0.0

    if (showConfig) {
        ConfigDialog(
            myEmoji = myEmoji, myColor = Color(myColorInt),
            partnerEmoji = partnerEmoji, partnerColor = Color(partnerColorInt),
            myNumber = myNumber,
            onSave = { e1, c1, e2, c2, num ->
                myEmoji = e1; myColorInt = c1.toArgb(); partnerEmoji = e2; partnerColorInt = c2.toArgb()
                myNumber = num
                prefs.edit().putString("my_emoji", e1).putInt("my_color", c1.toArgb())
                    .putString("partner_emoji", e2).putInt("partner_color", c2.toArgb())
                    .putString("my_number", num).apply()
                LocationState.myNumber = num
                showConfig = false
            },
            onDismiss = { showConfig = false }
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
                    selected = currentScreen == AppScreen.CHAT,
                    onClick = { currentScreen = AppScreen.CHAT },
                    icon = { Icon(Icons.AutoMirrored.Filled.Chat, null) },
                    label = { Text("Chat") }
                )
            }
        }
    ) { padding ->
        when (currentScreen) {
            AppScreen.MAP -> MapContent(
                padding = padding,
                userLocation = userLocation,
                partnerLocation = partnerLocation,
                partnerMessage = partnerMessage,
                partnerEmoji = partnerEmoji,
                partnerColorInt = partnerColorInt,
                myEmoji = myEmoji,
                myColorInt = myColorInt,
                partnerNumber = partnerNumber,
                onPartnerNumberChange = {
                    partnerNumber = it
                    prefs.edit().putString("partner_number", it).apply()
                    LocationState.partnerNumber = it
                },
                onSendLocation = { msg ->
                    val loc = LocationState.userLocation ?: return@MapContent
                    sendSms(text = msg.ifBlank { null }, lat = loc.latitude, lng = loc.longitude)
                },
                onOpenMaps = {
                    val loc = LocationState.userLocation ?: return@MapContent
                    val partnerLoc = partnerLocation ?: return@MapContent
                    val uri = Uri.parse("https://www.google.com/maps/dir/${loc.latitude},${loc.longitude}/${partnerLoc.latitude},${partnerLoc.longitude}")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                }
            )
            AppScreen.CHAT -> ChatScreen(
                padding = padding,
                messages = chatMessages,
                partnerEmoji = partnerEmoji,
                partnerColorInt = partnerColorInt,
                myEmoji = myEmoji,
                myColorInt = myColorInt,
                hasLocation = hasUserLocation,
                onSend = { text, includeLocation ->
                    val loc = if (includeLocation) LocationState.userLocation else null
                    sendSms(text = text.ifBlank { null }, lat = loc?.latitude, lng = loc?.longitude)
                }
            )
        }
    }
}
