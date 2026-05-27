# Melhorias do Localizador

## Status atual (o que já foi feito nessa sessão)

- `ChatMessage.kt` — criado: data class com Direction (SENT/RECEIVED), texto, lat/lng, timestamp
- `SmsCodec.kt` — criado: criptografia AES-256-GCM com chave compartilhada
  - SMS criptografado começa com `LOC1:` + Base64(IV + ciphertext)
  - Legacy sem criptografia ainda funciona com `LOCALIZADOR:`
  - `encode(lat, lng, message, passphrase)` → string SMS
  - `decode(sms, passphrase)` → Decoded(lat, lng, message)
- `LocationState.kt` — atualizado: adicionado `encryptionKey` e `chatMessages`
- `SmsReceiver.kt` — atualizado: usa SmsCodec, lê chave do SharedPreferences, adiciona à lista de chat
- `LocationService.kt` — atualizado: auto-share usa SmsCodec com criptografia

## O que ainda falta implementar

### 1. MainActivity.kt — bottom navigation + tela de chat

#### Estrutura geral

```
enum class AppScreen { MAP, CHAT }

MainScreen() {
    var currentScreen by remember { ... }  // MAP ou CHAT
    var encryptionKey by remember { ... }  // lido do SharedPreferences "encryption_key"
    var chatMessages by remember { ... }   // polled de LocationState.chatMessages a cada 1s

    // No LaunchedEffect(Unit) já existente, adicionar:
    //   encryptionKey = prefs.getString("encryption_key","") ?: ""
    //   LocationState.encryptionKey = encryptionKey

    // No loop de atualização (delay 1000), adicionar:
    //   chatMessages = LocationState.chatMessages.toList()

    fun sendSms(text: String?, lat: Double?, lng: Double?) {
        val key = encryptionKey.ifBlank { null }
        val sms = SmsCodec.encode(lat, lng, text, key)
        if (sms.isBlank() || partnerNumber.isBlank()) return
        SmsManager.getDefault().sendTextMessage(partnerNumber, null, sms, null, null)
        LocationState.chatMessages.add(ChatMessage(
            direction = ChatMessage.Direction.SENT,
            text = text, lat = lat, lng = lng
        ))
    }

    Scaffold(
        topBar = { /* igual ao atual */ },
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
                    icon = { Icon(Icons.Default.Chat, null) },
                    label = { Text("Chat") }
                )
            }
        }
    ) { padding ->
        when (currentScreen) {
            AppScreen.MAP -> MapContent(padding, ...) // conteúdo atual do Scaffold
            AppScreen.CHAT -> ChatScreen(padding, chatMessages, ...)
        }
    }
}
```

#### MapContent

Mover o conteúdo atual do `Scaffold { padding -> Column(...) }` para uma função `MapContent(padding, ...)`.

Atualizar `sendLocation()` para usar `sendSms()`:
```kotlin
fun sendLocation() {
    val loc = LocationState.userLocation ?: return
    sendSms(text = myMessage.ifBlank { null }, lat = loc.latitude, lng = loc.longitude)
    myMessage = ""
}
```

#### ChatScreen composable

```kotlin
@Composable
fun ChatScreen(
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

        // Lista de mensagens (mais nova embaixo)
        if (messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Nenhuma mensagem ainda", color = Color(0xFFAAAAAA))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                reverseLayout = true,           // index 0 fica embaixo
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages.reversed()) { msg ->
                    ChatBubble(msg, partnerEmoji, partnerColorInt, myEmoji, myColorInt)
                }
            }
        }

        // Área de input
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
                // Botão de anexar localização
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

                // Campo de texto
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Mensagem...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp)
                )

                // Enviar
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
                    Icon(Icons.Default.Send, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
```

#### ChatBubble composable

```kotlin
@Composable
fun ChatBubble(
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
                    // Indicador de localização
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
                    // Texto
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
```

#### ConfigDialog — adicionar chave de criptografia

Adicionar parâmetro `encryptionKey: String` e `onSave: (String, Color, String, Color, String)`.

Dentro do dialog, adicionar seção após os marcadores:

```kotlin
HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
Text("Criptografia", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
Text("Chave compartilhada (deve ser igual nos dois celulares)", style = MaterialTheme.typography.labelMedium)
OutlinedTextField(
    value = lKey,
    onValueChange = { lKey = it },
    label = { Text("Chave secreta") },
    singleLine = true,
    placeholder = { Text("Ex: minha_chave_secreta") },
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp)
)
if (lKey.isNotBlank()) {
    Text("SMS enviados começarão com LOC1: (criptografado)",
        style = MaterialTheme.typography.labelSmall, color = Color(0xFF2E7D32))
} else {
    Text("Sem chave: SMS não serão criptografados",
        style = MaterialTheme.typography.labelSmall, color = Color(0xFFE65100))
}
```

No `onSave` do ConfigDialog, salvar no SharedPreferences:
```kotlin
prefs.edit().putString("encryption_key", encryptionKey).apply()
LocationState.encryptionKey = encryptionKey
```

---

### 2. build.gradle.kts — APK de release para reduzir Play Protect

```kotlin
signingConfigs {
    create("release") {
        val keystoreFile = rootProject.file("keystore.jks")
        if (keystoreFile.exists()) {
            storeFile = keystoreFile
            storePassword = (project.findProperty("KEYSTORE_PASSWORD") as String?) ?: ""
            keyAlias = (project.findProperty("KEY_ALIAS") as String?) ?: "localizador"
            keyPassword = (project.findProperty("KEY_PASSWORD") as String?) ?: ""
        }
    }
}

buildTypes {
    release {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        signingConfig = signingConfigs.getByName("release")
    }
}
```

No `gradle.properties`, adicionar:
```
KEYSTORE_PASSWORD=sua_senha_aqui
KEY_ALIAS=localizador
KEY_PASSWORD=sua_senha_aqui
```

### 3. Gerar keystore (executar uma vez no terminal)

```bash
keytool -genkeypair -v \
  -storetype PKCS12 \
  -keystore keystore.jks \
  -alias localizador \
  -keyalg RSA -keysize 2048 \
  -validity 10000
```

Depois do keystore gerado:
```bash
./gradlew assembleRelease
```

O APK gerado fica em `app/build/outputs/apk/release/app-release.apk`.

---

## Sobre o Play Protect

O Play Protect vai continuar avisando para APKs fora da Play Store que usam `SEND_SMS` + `RECEIVE_SMS` juntos — isso é comportamento esperado do Google. O APK de release (assinado) tem menos chance de ser bloqueado que o debug, mas o aviso pode aparecer mesmo assim.

**Orientação para quem instala:**
1. Tela do Play Protect aparecer → toque em "Mais detalhes"
2. Toque em "Instalar mesmo assim"
3. O app funciona normalmente após isso

Não há forma técnica de contornar completamente o Play Protect para apps sideloaded com permissões de SMS — a única forma seria publicar na Play Store.

---

## Notas de implementação

- As mensagens do chat ficam em memória (`LocationState.chatMessages`) e se perdem quando o app fecha. Persistência no SharedPreferences pode ser adicionada depois.
- A chave de criptografia deve ser idêntica nos dois celulares — caso contrário o decode retorna null e a mensagem é ignorada.
- O formato `LOC1:BASE64` cabe em 1 SMS para mensagens curtas. Mensagens longas são enviadas em múltiplos SMS automaticamente pelo Android.
- O fallback `LOCALIZADOR:` (sem criptografia) continua funcionando para compatibilidade.
