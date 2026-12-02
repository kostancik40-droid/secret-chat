package com.secretchat.app

import android.os.Bundle
import android.Manifest
import android.media.MediaRecorder
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.File
import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.MediaStore
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.ui.PlayerView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.exoplayer.ExoPlayer
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF030611)
private val Panel = Color(0x8F18213D)
private val Panel2 = Color(0x752B315B)
private val Blue = Color(0xFF438BFF)
private val Violet = Color(0xFF9B5CFF)
private val Muted = Color(0xFF929AB2)
private val White = Color(0xFFF4F6FF)
private val Neon = Brush.linearGradient(listOf(Blue, Violet))

class MainActivity : ComponentActivity() {
    private val presenceHandler = Handler(Looper.getMainLooper())
    private val presenceHeartbeat = object : Runnable {
        override fun run() { updateMyPresence(true); presenceHandler.postDelayed(this, 45_000L) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val configured = initializeFirebase()
        setContent { SecretChatApp(configured) }
    }
    override fun onStart() {
        super.onStart(); presenceHandler.removeCallbacks(presenceHeartbeat)
        updateMyPresence(true); presenceHandler.postDelayed(presenceHeartbeat, 45_000L)
    }
    override fun onStop() {
        presenceHandler.removeCallbacks(presenceHeartbeat); updateMyPresence(false); super.onStop()
    }
    private fun updateMyPresence(online: Boolean) {
        if (FirebaseApp.getApps(this).isEmpty()) return
        try {
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
            FirebaseFirestore.getInstance().collection("users").document(uid)
                .set(mapOf("isOnline" to online, "lastSeen" to System.currentTimeMillis()), com.google.firebase.firestore.SetOptions.merge())
        } catch (_: Exception) { }
    }

    private fun initializeFirebase(): Boolean {
        if (FirebaseApp.getApps(this).isNotEmpty()) return true
        val valuesPresent = listOf(
            BuildConfig.FIREBASE_API_KEY,
            BuildConfig.FIREBASE_APP_ID,
            BuildConfig.FIREBASE_PROJECT_ID,
            BuildConfig.FIREBASE_SENDER_ID
        ).all { it.isNotBlank() && !it.startsWith("YOUR_") }
        if (!valuesPresent) return false
        return try {
            val options = FirebaseOptions.Builder()
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                .build()
            FirebaseApp.initializeApp(this, options)
            true
        } catch (_: Exception) {
            false
        }
    }
}

data class ChatItem(
    val id: String,
    val otherUid: String,
    val name: String,
    val username: String,
    val lastMessage: String,
    val avatarUrl: String,
    val updatedAt: Long,
    val pinned: Boolean = false,
    val unreadCount: Int = 0
)

data class ChatMessage(
    val id: String,
    val senderId: String,
    val text: String,
    val createdAt: Long,
    val type: String = "text",
    val mediaUrl: String = "",
    val readAt: Long = 0L,
    val delivered: Boolean = false,
    val durationMs: Long = 0L,
    val replyToId: String = "",
    val replyToText: String = "",
    val reactions: Map<String, List<String>> = emptyMap(),
    val pinnedBy: List<String> = emptyList()
)

@Composable
fun SecretChatApp(firebaseReady: Boolean) {
    var user by remember { mutableStateOf(if (firebaseReady) FirebaseAuth.getInstance().currentUser else null) }
    var page by remember { mutableStateOf("chats") }
    var selectedChat by remember { mutableStateOf<ChatItem?>(null) }
    var notice by remember { mutableStateOf("") }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue,
            secondary = Violet,
            background = Bg,
            surface = Panel,
            onBackground = White,
            onSurface = White
        )
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF030611))) {
            AnimatedAmbientBackground(Modifier.matchParentSize())
            if (!firebaseReady) {
                SetupRequiredScreen()
            } else if (user == null) {
                AuthScreen(onSignedIn = { user = FirebaseAuth.getInstance().currentUser })
            } else if (selectedChat != null) {
                ConversationScreen(
                    chat = selectedChat!!,
                    onBack = { selectedChat = null },
                    currentUid = user!!.uid
                )
            } else {
                MainShell(
                    userName = user!!.displayName ?: "Пользователь",
                    page = page,
                    onPage = { page = it },
                    onOpenChat = { selectedChat = it },
                    onLogout = {
                        FirebaseAuth.getInstance().signOut()
                        user = null
                    }
                )
            }
            if (notice.isNotBlank()) {
                LaunchedEffect(notice) {
                    kotlinx.coroutines.delay(2500)
                    notice = ""
                }
            }
        }
    }
}


@Composable
fun AnimatedAmbientBackground(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "cosmic-storm")
    val drift by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse),
        label = "nebula-drift"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.18f, targetValue = 0.82f,
        animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing), RepeatMode.Reverse),
        label = "lightning-pulse"
    )
    val shimmer by transition.animateFloat(
        initialValue = 0.72f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Reverse),
        label = "nebula-shimmer"
    )
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(brush = Brush.verticalGradient(listOf(Color(0xFF030611), Color(0xFF080B20), Color(0xFF100B29), Color(0xFF030611))))
        fun nebula(x: Float, y: Float, radius: Float, colors: List<Color>) {
            val center = Offset(w * x, h * y)
            drawCircle(Brush.radialGradient(colors, center, radius), radius, center)
        }
        // Огромные мягкие облака космической туманности
        nebula(0.10f + drift * 0.08f, 0.18f, size.minDimension * 0.78f,
            listOf(Color(0xAA315CEB).copy(alpha = 0.30f * shimmer), Color(0x553C35B8), Color.Transparent))
        nebula(0.92f - drift * 0.10f, 0.40f, size.minDimension * 0.92f,
            listOf(Color(0x995E35D9).copy(alpha = 0.34f * shimmer), Color(0x55452A9A), Color.Transparent))
        nebula(0.44f, 0.88f - drift * 0.06f, size.minDimension * 0.78f,
            listOf(Color(0x885B38D5).copy(alpha = 0.24f), Color(0x443C58C8), Color.Transparent))
        // Слои облачных завихрений
        for (i in 0..7) {
            val x = ((i * 0.173f + drift * 0.12f) % 1.15f) - 0.06f
            val y = 0.12f + (i % 4) * 0.235f
            val radius = size.minDimension * (0.20f + (i % 3) * 0.055f)
            val tint = if (i % 2 == 0) Color(0xFF527BFF) else Color(0xFF9A55F5)
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.095f * shimmer), tint.copy(alpha = 0.025f), Color.Transparent),
                Offset(w * x, h * y), radius), radius, Offset(w * x, h * y))
        }
        // Звёздная пыль
        val stars = listOf(
            0.06f to 0.08f, 0.19f to 0.15f, 0.32f to 0.06f, 0.48f to 0.19f,
            0.66f to 0.09f, 0.82f to 0.16f, 0.94f to 0.07f, 0.12f to 0.39f,
            0.29f to 0.32f, 0.73f to 0.34f, 0.89f to 0.48f, 0.05f to 0.64f,
            0.24f to 0.76f, 0.53f to 0.61f, 0.79f to 0.72f, 0.96f to 0.84f,
            0.14f to 0.92f, 0.39f to 0.96f, 0.61f to 0.88f, 0.88f to 0.96f
        )
        stars.forEachIndexed { index, p ->
            val alpha = 0.28f + ((index % 4) * 0.16f) * shimmer
            drawCircle(Color(0xFFDCE7FF).copy(alpha = alpha), if (index % 5 == 0) 2.2f else 1.15f,
                Offset(w * p.first, h * p.second))
        }
        // Далёкие вспышки молний в облаках
        val flash = pulse * pulse
        val bolt = listOf(
            Offset(w * 0.77f, h * 0.19f), Offset(w * 0.72f, h * 0.25f),
            Offset(w * 0.76f, h * 0.29f), Offset(w * 0.68f, h * 0.37f),
            Offset(w * 0.72f, h * 0.40f), Offset(w * 0.64f, h * 0.49f)
        )
        for (i in 0 until bolt.lastIndex) {
            drawLine(Color(0xFF8FCBFF).copy(alpha = flash * 0.42f), bolt[i], bolt[i + 1], strokeWidth = 2.2f)
            drawLine(Color.White.copy(alpha = flash * 0.72f), bolt[i], bolt[i + 1], strokeWidth = 0.7f)
        }
        drawCircle(Brush.radialGradient(listOf(Color(0x6683AFFF).copy(alpha = flash), Color.Transparent),
            bolt[2], size.minDimension * 0.24f), size.minDimension * 0.24f, bolt[2])
    }
}

@Composable
fun SetupRequiredScreen() {
    Box(Modifier.fillMaxSize().background(Color.Transparent), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LogoMark(76)
            Text("SECRET CHAT", fontSize = 30.sp, fontWeight = FontWeight.Black, color = White)
            Text("ТВОЁ ПРОСТРАНСТВО. ТВОИ ПРАВИЛА.", color = Violet, fontSize = 10.sp, letterSpacing = 2.sp)
            Text(
                "Приложение собрано, но для настоящих онлайн-аккаунтов нужно подключить Firebase. Открой README_SETUP.md в архиве и выполни настройку проекта Firebase.",
                color = Muted, fontSize = 14.sp, lineHeight = 21.sp
            )
            Surface(color = Panel, shape = RoundedCornerShape(16.dp)) {
                Text("Следующий шаг: подключить Firebase", Modifier.padding(16.dp), color = Blue, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun AuthScreen(onSignedIn: () -> Unit) {
    var isRegister by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize().background(Color.Transparent), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LogoMark(64)
            Text("SECRET CHAT", fontSize = 29.sp, fontWeight = FontWeight.Black, color = White)
            Text(if (isRegister) "Создай свой закрытый мир" else "С возвращением", color = Muted)
            if (isRegister) {
                NeonField(name, { name = it }, "Твоё имя", Icons.Default.Person)
                NeonField(username, { username = it.lowercase().replace(" ", "") }, "Имя пользователя", Icons.Default.AlternateEmail)
            }
            NeonField(email, { email = it }, "Электронная почта", Icons.Default.Email, keyboard = KeyboardType.Email)
            NeonField(password, { password = it }, "Пароль (минимум 6 символов)", Icons.Default.Lock, password = true)
            if (error.isNotBlank()) Text(error, color = Color(0xFFFF6B86), fontSize = 13.sp)
            GradientButton(if (busy) "Подожди..." else if (isRegister) "СОЗДАТЬ АККАУНТ" else "ВОЙТИ") {
                if (busy) return@GradientButton
                if (email.isBlank() || password.length < 6 || (isRegister && (name.isBlank() || username.length < 3))) {
                    error = "Проверь поля. Имя пользователя — от 3 символов, пароль — от 6."
                    return@GradientButton
                }
                busy = true
                error = ""
                val auth = FirebaseAuth.getInstance()
                if (isRegister) {
                    auth.createUserWithEmailAndPassword(email.trim(), password)
                        .addOnSuccessListener { result ->
                            val uid = result.user?.uid ?: return@addOnSuccessListener
                            val data = hashMapOf(
                                "uid" to uid,
                                "name" to name.trim(),
                                "username" to username.trim(),
                                "usernameLower" to username.trim().lowercase(),
                                "email" to email.trim(),
                                "createdAt" to System.currentTimeMillis()
                            )
                            FirebaseFirestore.getInstance().collection("users").document(uid).set(data)
                                .addOnSuccessListener { busy = false; onSignedIn() }
                                .addOnFailureListener { busy = false; error = it.localizedMessage ?: "Не удалось создать профиль" }
                        }
                        .addOnFailureListener { busy = false; error = it.localizedMessage ?: "Ошибка регистрации" }
                } else {
                    auth.signInWithEmailAndPassword(email.trim(), password)
                        .addOnSuccessListener { busy = false; onSignedIn() }
                        .addOnFailureListener { busy = false; error = it.localizedMessage ?: "Не удалось войти" }
                }
            }
            TextButton(onClick = { isRegister = !isRegister; error = "" }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (isRegister) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться", color = Blue)
            }
        }
    }
}


@Composable
fun MainShell(
    userName: String,
    page: String,
    onPage: (String) -> Unit,
    onOpenChat: (ChatItem) -> Unit,
    onLogout: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Color.Transparent).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogoMark(42)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("SECRET CHAT", color = White, fontWeight = FontWeight.Black, fontSize = 19.sp, letterSpacing = 1.1.sp)
                Text(if (page == "profile") "ТВОЙ ПРОФИЛЬ" else "ТВОЁ ЛИЧНОЕ ПРОСТРАНСТВО",
                    color = Muted, fontSize = 9.sp, letterSpacing = 1.4.sp)
            }
            Surface(
                onClick = { onPage("profile") },
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.08f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, contentDescription = "Профиль", tint = if (page == "profile") Violet else White)
                }
            }
        }

        Surface(
            onClick = { if (page != "search") onPage("search") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(52.dp),
            shape = RoundedCornerShape(19.dp),
            color = Color.White.copy(alpha = 0.075f),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.13f))
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, null, tint = Violet, modifier = Modifier.size(21.dp))
                Spacer(Modifier.width(11.dp))
                Text(if (page == "search") "Поиск пользователей" else "Найти человека по username…",
                    color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Icon(Icons.Default.Tune, null, tint = Muted, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(15.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (page) {
                "chats" -> ChatsPage(onOpenChat)
                "search" -> SearchPage(onOpenChat)
                "profile" -> ProfilePage(userName, onLogout)
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(25.dp))
                .background(Color(0x9910182F))
                .then(Modifier.padding(6.dp)),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val destinations = listOf(
                Triple("chats", "Чаты", Icons.Default.Forum),
                Triple("profile", "Профиль", Icons.Default.Person)
            )
            destinations.forEach { (destination, label, icon) ->
                val selected = page == destination
                Surface(
                    onClick = { onPage(destination) },
                    modifier = Modifier.weight(1f).height(49.dp),
                    shape = RoundedCornerShape(19.dp),
                    color = if (selected) Color(0xFF5742A0).copy(alpha = 0.72f) else Color.Transparent,
                    border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)) else null
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = if (selected) White else Muted, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = if (selected) White else Muted, fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsPage(onOpenChat: (ChatItem) -> Unit) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    var chats by remember { mutableStateOf<List<ChatItem>>(emptyList()) }
    var unreadCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    val unreadListeners = remember { mutableMapOf<String, ListenerRegistration>() }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }

    DisposableEffect(uid) {
        val registration: ListenerRegistration = FirebaseFirestore.getInstance().collection("chats")
            .whereArrayContains("members", uid)
            .addSnapshotListener { snapshot, exception ->
                if (exception != null) { error = exception.localizedMessage ?: "Ошибка загрузки"; loading = false }
                else {
                    val docs = snapshot?.documents.orEmpty()
                    val visibleChatIds = docs.filter { doc ->
                        val hiddenFor = doc.get("hiddenFor") as? List<*> ?: emptyList<Any>()
                        !hiddenFor.contains(uid)
                    }.map { it.id }.toSet()
                    (unreadListeners.keys - visibleChatIds).forEach { id -> unreadListeners.remove(id)?.remove() }
                    visibleChatIds.forEach { chatId ->
                        if (unreadListeners[chatId] == null) {
                            unreadListeners[chatId] = FirebaseFirestore.getInstance().collection("chats")
                                .document(chatId).collection("messages")
                                .addSnapshotListener { messageSnapshot, messageError ->
                                    if (messageError == null && messageSnapshot != null) {
                                        val count = messageSnapshot.documents.count { message ->
                                            message.getString("senderId") != uid && (message.getLong("readAt") ?: 0L) == 0L
                                        }
                                        unreadCounts = unreadCounts + (chatId to count)
                                        chats = chats.map { item -> if (item.id == chatId) item.copy(unreadCount = count) else item }
                                    }
                                }
                        }
                    }
                    chats = docs.mapNotNull { doc ->
                        val members = doc.get("members") as? List<*> ?: return@mapNotNull null
                        val other = members.filterIsInstance<String>().firstOrNull { it != uid } ?: return@mapNotNull null
                        val names = doc.get("memberNames") as? Map<*, *>
                        val avatars = doc.get("memberAvatars") as? Map<*, *>
                        val hiddenFor = doc.get("hiddenFor") as? List<*> ?: emptyList<Any>()
                        if (hiddenFor.contains(uid)) return@mapNotNull null
                        val pinnedBy = doc.get("pinnedBy") as? List<*> ?: emptyList<Any>()
                        ChatItem(
                            doc.id, other,
                            names?.get(other) as? String ?: "Пользователь",
                            "", doc.getString("lastMessage") ?: "Начните общение",
                            avatars?.get(other) as? String ?: "",
                            doc.getLong("updatedAt") ?: 0L,
                            pinnedBy.contains(uid),
                            unreadCounts[doc.id] ?: 0
                        )
                    }.sortedWith(compareByDescending<ChatItem> { it.pinned }.thenByDescending { it.updatedAt })
                    loading = false
                }
            }
        onDispose {
            registration.remove()
            unreadListeners.values.forEach { it.remove() }
            unreadListeners.clear()
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ТВОИ ДИАЛОГИ", color = Violet, fontSize = 9.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Сообщения", color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            }
            Surface(color = Color.White.copy(alpha = 0.07f), shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))) {
                Text("${chats.size}", color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp))
            }
        }
        when {
            loading -> CircularProgressIndicator(color = Violet, modifier = Modifier.align(Alignment.CenterHorizontally))
            error.isNotBlank() -> Text(error, color = Color(0xFFFF718D))
            chats.isEmpty() -> EmptyState("Пока здесь тихо", "Найди пользователя и начни первый разговор", Icons.Default.Forum)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(11.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(chats, key = { it.id }) { chat ->
                    var menuOpen by remember(chat.id) { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(Color(0xA82D3D70), Color(0x7F39265F), Color(0x88202B4D))))
                            .combinedClickable(onClick = { onOpenChat(chat) }, onLongClick = { menuOpen = true })
                            .padding(15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(58.dp).clip(CircleShape).background(Neon).padding(2.dp)) {
                            ProfileAvatar(chat.name, chat.avatarUrl, 54)
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text(chat.name, color = White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(chat.lastMessage, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                        }
                        if (chat.unreadCount > 0) {
                            Surface(color = Color(0xFFFF5577), shape = CircleShape, modifier = Modifier.padding(end = 7.dp)) {
                                Text(if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(), color = White,
                                    fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                            }
                        }
                        if (chat.pinned) Icon(Icons.Default.PushPin, "Закреплён", tint = Violet, modifier = Modifier.size(16.dp))
                        Icon(Icons.Default.ChevronRight, null, tint = Violet)
                    }
                    if (menuOpen) {
                        AlertDialog(
                            onDismissRequest = { menuOpen = false },
                            title = { Text("Управление чатом", color = White) },
                            text = {
                                Column {
                                    TextButton(onClick = {
                                        val ref = FirebaseFirestore.getInstance().collection("chats").document(chat.id)
                                        ref.update("pinnedBy", if (chat.pinned) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid))
                                        menuOpen = false
                                    }, modifier = Modifier.fillMaxWidth()) {
                                        Text(if (chat.pinned) "Открепить чат" else "Закрепить чат", color = Violet)
                                    }
                                    TextButton(onClick = {
                                        val ref = FirebaseFirestore.getInstance().collection("chats").document(chat.id)
                                        ref.collection("messages").get().addOnSuccessListener { snap ->
                                            snap.documents.chunked(450).forEach { group ->
                                                val batch = FirebaseFirestore.getInstance().batch()
                                                group.forEach { batch.delete(it.reference) }
                                                batch.commit()
                                            }
                                            ref.update("lastMessage", "История очищена", "updatedAt", System.currentTimeMillis())
                                        }
                                        menuOpen = false
                                    }, modifier = Modifier.fillMaxWidth()) { Text("Очистить историю", color = Color(0xFFFFC56B)) }
                                    TextButton(onClick = {
                                        FirebaseFirestore.getInstance().collection("chats").document(chat.id)
                                            .update("hiddenFor", FieldValue.arrayUnion(uid))
                                        menuOpen = false
                                    }, modifier = Modifier.fillMaxWidth()) { Text("Удалить чат", color = Color(0xFFFF718D)) }
                                }
                            },
                            confirmButton = { TextButton(onClick = { menuOpen = false }) { Text("Закрыть", color = Muted) } },
                            containerColor = Panel2
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SearchPage(onOpenChat: (ChatItem) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: ""

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Text("ПОИСК ЛЮДЕЙ", color = Violet, fontSize = 9.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text("Найти человека", color = White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Введи username и начни новый диалог", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        NeonField(query, { query = it }, "@username", Icons.Default.Search)
        Spacer(Modifier.height(10.dp))
        GradientButton(if (loading) "Ищем..." else "НАЙТИ") {
            if (query.trim().length < 2) { error = "Введи минимум 2 символа"; return@GradientButton }
            loading = true; error = ""
            FirebaseFirestore.getInstance().collection("users")
                .orderBy("usernameLower")
                .startAt(query.trim().lowercase())
                .endAt(query.trim().lowercase() + "\uf8ff")
                .limit(20).get()
                .addOnSuccessListener { snap ->
                    results = snap.documents.mapNotNull { it.data }.filter { it["uid"] != uid }
                    loading = false
                }
                .addOnFailureListener { error = it.localizedMessage ?: "Ошибка поиска"; loading = false }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF6B86), modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(14.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(results) { item ->
                val otherUid = item["uid"] as? String ?: ""
                val name = item["name"] as? String ?: "Пользователь"
                val username = item["username"] as? String ?: ""
                val avatarUrl = item["avatarUrl"] as? String ?: ""
                val description = item["description"] as? String ?: ""
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(name, avatarUrl, 48)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = White, fontWeight = FontWeight.SemiBold)
                        Text("@$username", color = Muted, fontSize = 12.sp)
                        if (description.isNotBlank()) Text(description, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = {
                        val currentName = FirebaseAuth.getInstance().currentUser?.displayName ?: "Пользователь"
                        val ids = listOf(uid, otherUid).sorted()
                        val chatId = ids.joinToString("_")
                        val data = hashMapOf(
                            "members" to ids,
                            "memberNames" to mapOf(uid to currentName, otherUid to name),
                            "memberAvatars" to mapOf(uid to "", otherUid to avatarUrl),
                            "lastMessage" to "Диалог создан",
                            "updatedAt" to System.currentTimeMillis()
                        )
                        FirebaseFirestore.getInstance().collection("chats").document(chatId).set(data, com.google.firebase.firestore.SetOptions.merge())
                            .addOnSuccessListener {
                                onOpenChat(ChatItem(chatId, otherUid, name, username, "Диалог создан", avatarUrl, System.currentTimeMillis()))
                            }
                    }) { Text("Написать", color = Blue) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationScreen(chat: ChatItem, onBack: () -> Unit, currentUid: String) {
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    val messageListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var uploadingMedia by remember { mutableStateOf(false) }
    var audioPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var playingAudioId by remember { mutableStateOf("") }
    var audioProgress by remember { mutableStateOf(0f) }
    var showStickers by remember { mutableStateOf(false) }
    var customStickers by remember { mutableStateOf<List<String>>(emptyList()) }
    var stickerCropUri by remember { mutableStateOf<Uri?>(null) }
    var showPeerProfile by remember { mutableStateOf(false) }
    var selectedPhotoUrl by remember { mutableStateOf<String?>(null) }
    var selectedVideoUrl by remember { mutableStateOf<String?>(null) }
    var showMediaGallery by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessageId by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var peerTyping by remember { mutableStateOf(false) }
    var peerOnline by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var chatTheme by remember { mutableStateOf("blue") }
    val context = LocalContext.current
    val db = remember { FirebaseFirestore.getInstance() }

    fun toggleMessageReaction(messageId: String, emoji: String) {
        val messageRef = db.collection("chats").document(chat.id)
            .collection("messages").document(messageId)
        db.runTransaction { transaction ->
            val snapshot = transaction.get(messageRef)
            val stored = snapshot.get("reactions") as? Map<*, *> ?: emptyMap<Any, Any>()
            val updated = mutableMapOf<String, Any>()
            stored.forEach { (key, value) ->
                if (key is String) {
                    val members = (value as? List<*>)?.filterIsInstance<String>().orEmpty()
                    if (members.isNotEmpty()) updated[key] = members
                }
            }
            val members = (updated[emoji] as? List<*>)?.filterIsInstance<String>().orEmpty().toMutableList()
            if (currentUid in members) members.remove(currentUid) else members.add(currentUid)
            if (members.isEmpty()) updated.remove(emoji) else updated[emoji] = members
            transaction.update(messageRef, "reactions", updated)
            null
        }.addOnFailureListener { exception ->
            error = "Не удалось сохранить реакцию: " + (exception.localizedMessage ?: "ошибка базы данных")
        }
    }

    val chatRef = remember(chat.id) { db.collection("chats").document(chat.id) }
    val myBubbleColor = when (chatTheme) {
        "violet" -> Color(0xFF553A83); "rose" -> Color(0xFF743B59); "emerald" -> Color(0xFF245B50)
        else -> Color(0xFF273B70)
    }
    val headerColors = when (chatTheme) {
        "violet" -> listOf(Color(0xFF513477), Color(0xFF30234F))
        "rose" -> listOf(Color(0xFF743B59), Color(0xFF42243B))
        "emerald" -> listOf(Color(0xFF245B50), Color(0xFF173B39))
        else -> listOf(Color(0xFF263B78), Color(0xFF472B70))
    }
    LaunchedEffect(draft) {
        if (draft.isNotBlank()) { kotlinx.coroutines.delay(450); chatRef.update("typing.$currentUid", true) }
        else chatRef.update("typing.$currentUid", false)
    }
    DisposableEffect(chat.id, currentUid) {
        val registration = chatRef.addSnapshotListener { snap, exception ->
            if (exception == null && snap != null) {
                val typing = snap.get("typing") as? Map<*, *> ?: emptyMap<Any, Any>()
                peerTyping = typing[chat.otherUid] == true
                val themes = snap.get("themeByUser") as? Map<*, *> ?: emptyMap<Any, Any>()
                chatTheme = themes[currentUid] as? String ?: "blue"
            }
        }
        onDispose { registration.remove(); chatRef.update("typing.$currentUid", false) }
    }
    DisposableEffect(currentUid) {
        val registration = db.collection("users").document(currentUid).collection("stickers")
            .addSnapshotListener { snapshot, exception ->
                if (exception == null) customStickers = snapshot?.documents.orEmpty()
                    .mapNotNull { it.getString("url") }.filter { it.isNotBlank() }
            }
        onDispose { registration.remove() }
    }
    DisposableEffect(chat.otherUid) {
        val registration = db.collection("users").document(chat.otherUid).addSnapshotListener { snap, exception ->
            if (exception == null && snap != null) {
                val lastSeen = snap.getLong("lastSeen") ?: 0L
                peerOnline = snap.getBoolean("isOnline") == true && System.currentTimeMillis() - lastSeen < 120_000L
            }
        }
        onDispose { registration.remove() }
    }
    LaunchedEffect(messages.lastOrNull()?.id) {
        val newest = messages.lastOrNull()
        if (newest != null && newest.senderId == currentUid) {
            messageListState.animateScrollToItem(messages.lastIndex)
        }
    }
    LaunchedEffect(playingAudioId) {
        while (playingAudioId.isNotBlank()) {
            val player = audioPlayer
            if (player != null && player.duration > 0L) {
                audioProgress = (player.currentPosition.toFloat() / player.duration.toFloat()).coerceIn(0f, 1f)
            }
            kotlinx.coroutines.delay(120)
        }
        audioProgress = 0f
    }

    DisposableEffect(chat.id) {
        val registration = db.collection("chats").document(chat.id).collection("messages")
            .orderBy("createdAt")
            .addSnapshotListener { snapshot, exception ->
                if (exception == null) {
                    val docs = snapshot?.documents.orEmpty()
                    messages = docs.map { doc ->
                        val serverTime = doc.getTimestamp("createdAt")?.toDate()?.time
                        val messageTime = serverTime ?: doc.getLong("createdAtLocal") ?: doc.getLong("createdAt") ?: 0L
                        val reactionMap: Map<String, List<String>> =
                            (doc.get("reactions") as? Map<*, *>)?.entries
                                ?.filter { it.key is String }
                                ?.associate { entry ->
                                    (entry.key as String) to ((entry.value as? List<*>)?.filterIsInstance<String>() ?: emptyList<String>())
                                } ?: emptyMap()
                        ChatMessage(
                            doc.id,
                            doc.getString("senderId") ?: "",
                            doc.getString("text") ?: "",
                            messageTime,
                            doc.getString("type") ?: "text",
                            doc.getString("mediaUrl") ?: "",
                            doc.getLong("readAt") ?: 0L,
                            doc.getBoolean("delivered") ?: false,
                            doc.getLong("durationMs") ?: 0L,
                            doc.getString("replyToId") ?: "",
                            doc.getString("replyToText") ?: "",
                            reactionMap,
                            (doc.get("pinnedBy") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                        )
                    }.sortedBy { it.createdAt }
                    docs.filter { it.getString("senderId") != currentUid && (it.getLong("readAt") ?: 0L) == 0L }
                        .forEach { doc ->
                            doc.reference.update("readAt", System.currentTimeMillis())
                        }
                } else error = exception.localizedMessage ?: "Не удалось загрузить сообщения"
            }
        onDispose {
            registration.remove()
            audioPlayer?.release()
            audioPlayer = null
            playingAudioId = ""
        }
    }

    val sendMedia: (Uri, String) -> Unit = { uri, mediaType ->
        if (!uploadingMedia) {
            uploadingMedia = true
            error = "Отправляем файл..."
            uploadChatMedia(context, uri, currentUid, mediaType) { url, failure ->
                uploadingMedia = false
                if (url != null) {
                    val now = System.currentTimeMillis()
                    val label = when (mediaType) { "video" -> "Видеокружок"; "photo" -> "Фотография"; else -> "Голосовое сообщение" }
                    val ref = db.collection("chats").document(chat.id)
                    ref.collection("messages").add(hashMapOf(
                        "senderId" to currentUid, "text" to label, "type" to mediaType,
                        "mediaUrl" to url,
                        "durationMs" to if (mediaType == "audio") {
                            try {
                                val retriever = MediaMetadataRetriever()
                                retriever.setDataSource(context, uri)
                                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                retriever.release()
                                duration
                            } catch (_: Exception) { 0L }
                        } else 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "createdAtLocal" to now, "delivered" to false, "readAt" to 0L,
                        "replyToId" to (replyTarget?.id ?: ""),
                        "replyToText" to (replyTarget?.text?.take(90) ?: label)
                    )).addOnSuccessListener { doc ->
                        doc.update("delivered", true)
                        ref.update("lastMessage", label, "updatedAt", now)
                        error = ""
                    }.addOnFailureListener { error = it.localizedMessage ?: "Не удалось отправить медиа" }
                } else error = failure ?: "Ошибка загрузки файла"
            }
        }
    }
    val stickerPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) stickerCropUri = uri
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) sendMedia(uri, "photo")
    }
    val videoRecordLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && uri != null) {
            sendMedia(uri, "video")
        } else if (result.resultCode == android.app.Activity.RESULT_OK) {
            error = "Камера не вернула видео. Попробуй выбрать ролик из галереи."
        }
    }
    val recordPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            try {
                val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
                val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
                newRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                newRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                newRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                newRecorder.setOutputFile(file.absolutePath)
                newRecorder.prepare()
                newRecorder.start()
                recorder = newRecorder
                recordingFile = file
                recording = true
                error = "Идёт запись голосового..."
            } catch (e: Exception) { error = e.localizedMessage ?: "Не удалось начать запись" }
        } else error = "Разреши доступ к микрофону для записи голосовых"
    }
    val pinnedMessage = messages.lastOrNull { it.pinnedBy.isNotEmpty() }
    Column(Modifier.fillMaxSize().background(Color.Transparent)) {
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(headerColors.map { it.copy(alpha = 0.72f) }))
                .padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.ArrowBack, null, tint = White, modifier = Modifier.size(21.dp)) }
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { showPeerProfile = true }.padding(vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(chat.name, chat.avatarUrl, 34)
                Spacer(Modifier.width(9.dp))
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(chat.name, color = White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(when { peerTyping -> "Печатает…"; peerOnline -> "В сети"; else -> "Не в сети" },
                        color = if (peerTyping) Color(0xFF69E6B1) else Color(0xFFB7B7FF), fontSize = 10.sp)
                }
            }
            IconButton(onClick = { showMediaGallery = true }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.Collections, "Медиа чата", tint = Color(0xFF9BCBFF), modifier = Modifier.size(20.dp)) }
            IconButton(onClick = { showThemePicker = true }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.Palette, "Оформление чата", tint = Color(0xFFE0D7FF), modifier = Modifier.size(20.dp)) }
        }
        pinnedMessage?.let { pinned ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color(0x883A4D82))
                    .clickable {
                        val index = messages.indexOfFirst { it.id == pinned.id }
                        if (index >= 0) coroutineScope.launch { messageListState.animateScrollToItem(index) }
                    }
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.PushPin, null, tint = Color(0xFF9BCBFF), modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("ЗАКРЕПЛЁННОЕ СООБЩЕНИЕ", color = Color(0xFF9BCBFF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(pinned.text.ifBlank { when (pinned.type) { "photo" -> "Фотография"; "video" -> "Видео"; "audio" -> "Голосовое сообщение"; else -> "Вложение" } },
                        color = White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.ChevronRight, null, tint = Muted, modifier = Modifier.size(18.dp))
            }
        }
        LazyColumn(
            state = messageListState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 9.dp),
            reverseLayout = false,
            contentPadding = PaddingValues(horizontal = 1.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                val mine = message.senderId == currentUid
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Column(
                        Modifier.widthIn(max = 310.dp).clip(RoundedCornerShape(
                            topStart = 17.dp, topEnd = 17.dp,
                            bottomEnd = if (mine) 5.dp else 17.dp,
                            bottomStart = if (mine) 17.dp else 5.dp
                        ))
                            .background(
                                if (mine) Brush.linearGradient(listOf(Color(0xC34D78D8), Color(0xB65D4FC4)))
                                else Brush.linearGradient(listOf(Color(0xA82A3A61), Color(0xA84C3D78)))
                            )
                            .pointerInput(message.id) {
                                var dragDistance = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { dragDistance = 0f },
                                    onHorizontalDrag = { _, amount -> if (amount > 0f) dragDistance += amount },
                                    onDragEnd = {
                                        if (dragDistance > 72f) replyTarget = message
                                        dragDistance = 0f
                                    },
                                    onDragCancel = { dragDistance = 0f }
                                )
                            }
                            .combinedClickable(
                                onClick = {},
                                onDoubleClick = { toggleMessageReaction(message.id, "❤️") },
                                onLongClick = { selectedMessage = message }
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        if (message.replyToText.isNotBlank()) Text("↪ ${message.replyToText}", color = Color(0xFFC6B7FF), fontSize = 11.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
                        when (message.type) {
                            "audio" -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable {
                                if (playingAudioId == message.id) {
                                    audioPlayer?.pause()
                                    audioPlayer?.seekTo(0)
                                    playingAudioId = ""
                                } else {
                                    audioPlayer?.release()
                                    playingAudioId = message.id
                                    try {
                                        val player = ExoPlayer.Builder(context).build()
                                        audioPlayer = player
                                        player.setAudioAttributes(
                                            Media3AudioAttributes.Builder()
                                                .setUsage(C.USAGE_MEDIA)
                                                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                                                .build(),
                                            true
                                        )
                                        player.setMediaItem(MediaItem.fromUri(message.mediaUrl))
                                        player.addListener(object : Player.Listener {
                                            override fun onPlaybackStateChanged(state: Int) {
                                                if (state == Player.STATE_ENDED && audioPlayer === player) {
                                                    player.release()
                                                    audioPlayer = null
                                                    playingAudioId = ""
                                                }
                                            }
                                            override fun onPlayerError(errorValue: androidx.media3.common.PlaybackException) {
                                                if (audioPlayer === player) {
                                                    player.release()
                                                    audioPlayer = null
                                                    playingAudioId = ""
                                                }
                                                error = "Не удалось воспроизвести голосовое: ${errorValue.errorCodeName}"
                                            }
                                        })
                                        player.prepare()
                                        player.play()
                                        error = ""
                                    } catch (e: Exception) {
                                        audioPlayer?.release()
                                        audioPlayer = null
                                        playingAudioId = ""
                                        error = e.localizedMessage ?: "Не удалось запустить голосовое сообщение"
                                    }
                                }
                            }) {
                                Icon(if (playingAudioId == message.id) Icons.Default.Stop else Icons.Default.PlayArrow, null, tint = White)
                                Column(Modifier.width(180.dp)) {
                                    Text(if (playingAudioId == message.id) "Слушаем" else "Голосовое", color = White, fontSize = 12.sp)
                                    Canvas(Modifier.fillMaxWidth().height(25.dp)) {
                                        val heights = listOf(0.35f,0.65f,0.9f,0.48f,0.72f,1f,0.55f,0.82f,0.42f,0.68f,0.95f,0.5f,0.78f,0.38f,0.62f,0.88f,0.46f,0.72f,0.98f,0.52f)
                                        val gap = size.width / (heights.size * 1.7f)
                                        heights.forEachIndexed { index, h ->
                                            val x = index * gap * 1.7f + gap / 2f
                                            val barHeight = size.height * h
                                            drawLine(
                                                color = if (playingAudioId == message.id && index.toFloat() / heights.size <= audioProgress) Blue else Color(0xFF9B91C7),
                                                start = Offset(x, (size.height - barHeight) / 2f),
                                                end = Offset(x, (size.height + barHeight) / 2f),
                                                strokeWidth = gap,
                                                cap = androidx.compose.ui.graphics.StrokeCap.Round
                                            )
                                        }
                                    }
                                    Text(formatVoiceDuration(message.durationMs), color = Muted, fontSize = 10.sp)
                                }
                            }
                            "sticker" -> AsyncImage(
                                model = message.mediaUrl,
                                contentDescription = "Стикер",
                                modifier = Modifier.size(132.dp),
                                contentScale = ContentScale.Fit
                            )
                            "photo" -> AsyncImage(
                                model = message.mediaUrl,
                                contentDescription = "Фотография",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.width(230.dp).heightIn(min = 150.dp, max = 300.dp)
                                    .clip(RoundedCornerShape(14.dp)).clickable { selectedPhotoUrl = message.mediaUrl },
                                onError = { error = "Не удалось загрузить фото. Проверь доступ к хранилищу." }
                            )
                            "video" -> VideoCircleMessage(message.mediaUrl)
                            else -> Text(message.text, color = White, fontSize = 14.sp)
                        }
                        val visibleReactions = message.reactions.filterValues { it.isNotEmpty() }
                        if (visibleReactions.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 6.dp)) {
                            visibleReactions.forEach { (emoji, users) -> Surface(color = Color(0x553F72FF), shape = RoundedCornerShape(12.dp)) {
                                Text("$emoji ${users.size}", color = White, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                            } }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.End).padding(top = 4.dp)) {
                            Text(formatTime(message.createdAt), color = Muted, fontSize = 9.sp)
                            if (mine) {
                                Spacer(Modifier.width(4.dp))
                                Text(if (message.readAt > 0L) "✓✓" else if (message.delivered) "✓" else "…",
                                    color = if (message.readAt > 0L) Color(0xFF59C7FF) else Muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = if (error.contains("Отправляем") || error.contains("запись")) Violet else Color(0xFFFF8297), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
        if (editingMessageId.isNotBlank()) Row(
            Modifier.fillMaxWidth().background(Color(0xAA252B50)).padding(horizontal = 11.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("РЕДАКТИРОВАНИЕ СООБЩЕНИЯ", color = Violet, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text("Измени текст и нажми отправить", color = White, fontSize = 12.sp)
            }
            IconButton(onClick = { editingMessageId = ""; draft = "" }) {
                Icon(Icons.Default.Close, null, tint = Muted)
            }
        }
        if (replyTarget != null) Row(Modifier.fillMaxWidth().background(Color(0xAA252B50)).padding(horizontal = 11.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ОТВЕТ НА СООБЩЕНИЕ", color = Violet, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(replyTarget?.text?.ifBlank { "Медиафайл" } ?: "", color = White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { replyTarget = null }) { Icon(Icons.Default.Close, null, tint = Muted) }
        }
        if (stickerCropUri != null) {
            CropStickerDialog(
                uri = stickerCropUri!!,
                onCancel = { stickerCropUri = null },
                onSave = { croppedUri ->
                    stickerCropUri = null
                    uploadingMedia = true
                    error = "Сохраняем стикер..."
                    uploadChatMedia(context, croppedUri, currentUid, "sticker") { url, failure ->
                        uploadingMedia = false
                        if (url != null) {
                            db.collection("users").document(currentUid).collection("stickers").add(
                                hashMapOf("url" to url, "createdAt" to FieldValue.serverTimestamp())
                            ).addOnSuccessListener { error = "Стикер добавлен!" }
                                .addOnFailureListener { error = it.localizedMessage ?: "Не удалось сохранить стикер" }
                        } else error = failure ?: "Не удалось загрузить стикер"
                    }
                }
            )
        }
        if (showStickers) {
            StickerPicker(
                onSelect = { stickerUrl ->
                    val now = System.currentTimeMillis()
                    val chatRef = db.collection("chats").document(chat.id)
                    chatRef.collection("messages").add(hashMapOf(
                        "senderId" to currentUid, "text" to "Стикер", "type" to "sticker",
                        "mediaUrl" to stickerUrl, "createdAt" to FieldValue.serverTimestamp(),
                        "createdAtLocal" to now, "delivered" to true, "readAt" to 0L,
                        "replyToId" to (replyTarget?.id ?: ""), "replyToText" to (replyTarget?.text?.take(90) ?: "")
                    )).addOnSuccessListener {
                        chatRef.update("lastMessage", "Стикер", "updatedAt", now)
                        replyTarget = null
                    }.addOnFailureListener { error = it.localizedMessage ?: "Не удалось отправить стикер" }
                    showStickers = false
                },
                onClose = { showStickers = false },
                customStickers = customStickers,
                onAdd = { stickerPhotoPicker.launch("image/*") }
            )
        }
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Color(0xC51A2341), Color(0xC52D2450), Color(0xC51A2341))))
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showStickers = !showStickers }, enabled = !uploadingMedia && !recording, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.EmojiEmotions, "Стикеры", tint = if (showStickers) Color(0xFF91C9FF) else Color(0xFFC5A8FF), modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { photoPicker.launch("image/*") }, enabled = !uploadingMedia && !recording, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.AttachFile, "Прикрепить фотографию", tint = Color(0xFFC5A8FF), modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = {
                if (!uploadingMedia && !recording) {
                    val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                        putExtra(MediaStore.EXTRA_DURATION_LIMIT, 60)
                        putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
                    }
                    try { videoRecordLauncher.launch(intent) }
                    catch (_: Exception) { error = "Не удалось открыть камеру" }
                }
            }, enabled = !uploadingMedia && !recording, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Videocam, "Записать видеокружок", tint = Color(0xFFC5A8FF), modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = {
                if (recording) {
                    try {
                        recorder?.stop()
                        recorder?.release()
                        recorder = null
                        recording = false
                        val file = recordingFile
                        if (file != null && file.exists()) sendMedia(Uri.fromFile(file), "audio")
                    } catch (e: Exception) {
                        recorder?.release(); recorder = null; recording = false
                        error = "Запись слишком короткая или не удалась"
                    }
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    recordPermission.launch(Manifest.permission.RECORD_AUDIO)
                } else recordPermission.launch(Manifest.permission.RECORD_AUDIO)
            }, enabled = !uploadingMedia, modifier = Modifier.size(36.dp)) {
                Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, if (recording) "Остановить запись" else "Записать голосовое", tint = if (recording) Color(0xFFFF637D) else Color(0xFFC5A8FF), modifier = Modifier.size(19.dp))
            }
            OutlinedTextField(
                value = draft, onValueChange = { draft = it },
                modifier = Modifier.weight(1f).height(56.dp),
                placeholder = { Text(if (editingMessageId.isNotBlank()) "Изменить сообщение..." else "Сообщение...", color = Muted, fontSize = 14.sp) },
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = White, unfocusedTextColor = White,
                    focusedBorderColor = Color(0xFF9C8BFF), unfocusedBorderColor = Color(0x667F91C9),
                    focusedContainerColor = Color(0x442E3A66), unfocusedContainerColor = Color(0x332D365B),
                    cursorColor = Color(0xFF9EDBFF)
                ),
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    val text = draft.trim()
                    if (text.isNotEmpty() && editingMessageId.isNotBlank()) {
                        val messageId = editingMessageId
                        db.collection("chats").document(chat.id).collection("messages")
                            .document(messageId).update("text", text, "edited", true, "editedAt", System.currentTimeMillis())
                            .addOnSuccessListener {
                                messages = messages.map { if (it.id == messageId) it.copy(text = text) else it }
                                val latest = messages.maxByOrNull { it.createdAt }
                                if (latest?.id == messageId) {
                                    db.collection("chats").document(chat.id).update("lastMessage", text, "updatedAt", System.currentTimeMillis())
                                }
                                draft = ""
                                editingMessageId = ""
                                error = ""
                            }
                            .addOnFailureListener { exception ->
                                error = exception.localizedMessage ?: "Не удалось изменить сообщение"
                            }
                    } else if (text.isNotEmpty()) {
                        val now = System.currentTimeMillis()
                        val chatRef = db.collection("chats").document(chat.id)
                        val messageRef = chatRef.collection("messages").document()
                        val replyText = replyTarget?.text?.take(90) ?: ""
                        val optimisticMessage = ChatMessage(
                            id = messageRef.id,
                            senderId = currentUid,
                            text = text,
                            createdAt = now,
                            type = "text",
                            delivered = false,
                            replyToId = replyTarget?.id ?: "",
                            replyToText = replyText
                        )

                        // Сразу показываем сообщение в интерфейсе, не ждём ответа Firestore.
                        messages = (messages.filterNot { it.id == optimisticMessage.id } + optimisticMessage)
                            .sortedBy { it.createdAt }
                        draft = ""
                        replyTarget = null
                        error = ""
                        chatRef.update("typing.$currentUid", false)
                        val messageData = hashMapOf(
                            "senderId" to currentUid, "text" to text, "type" to "text",
                            "createdAt" to FieldValue.serverTimestamp(), "createdAtLocal" to now,
                            "delivered" to false, "readAt" to 0L,
                            "replyToId" to optimisticMessage.replyToId,
                            "replyToText" to replyText
                        )
                        messageRef.set(messageData)
                            .addOnSuccessListener {
                                messageRef.update("delivered", true)
                                chatRef.update("lastMessage", text, "updatedAt", now)
                            }
                            .addOnFailureListener { exception ->
                                messages = messages.filterNot { it.id == optimisticMessage.id }
                                if (draft.isBlank()) draft = text
                                error = exception.localizedMessage ?: "Не удалось отправить сообщение"
                            }
                    }
                },
                modifier = Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF62B8FF), Color(0xFF9165F5))))
            ) { Icon(Icons.Default.Send, null, tint = White, modifier = Modifier.size(19.dp)) }
        }
    }
    if (showMediaGallery) {
        val mediaItems = messages.filter { it.type == "photo" || it.type == "video" }.asReversed()
        Dialog(onDismissRequest = { showMediaGallery = false }) {
            Surface(color = Panel2, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp)) {
                Column(Modifier.padding(15.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("МЕДИА ДИАЛОГА", color = Color(0xFF9BCBFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                            Text("Фото и видео", color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { showMediaGallery = false }) { Icon(Icons.Default.Close, "Закрыть", tint = Muted) }
                    }
                    if (mediaItems.isEmpty()) {
                        Text("Здесь пока нет фотографий и видео", color = Muted, modifier = Modifier.padding(vertical = 28.dp))
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 510.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(mediaItems, key = { it.id }) { media ->
                                Box(
                                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF263354))
                                        .clickable {
                                            showMediaGallery = false
                                            if (media.type == "photo") selectedPhotoUrl = media.mediaUrl else selectedVideoUrl = media.mediaUrl
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (media.type == "photo") {
                                        AsyncImage(model = media.mediaUrl, contentDescription = "Фото из переписки", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    } else {
                                        Icon(Icons.Default.PlayCircleFilled, "Открыть видео", tint = White, modifier = Modifier.size(42.dp))
                                        Text("ВИДЕО", color = White, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (selectedVideoUrl != null) {
        Dialog(onDismissRequest = { selectedVideoUrl = null }) {
            Surface(color = Panel2, shape = RoundedCornerShape(20.dp), modifier = Modifier.padding(8.dp)) {
                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Просмотр видео", color = White, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = { selectedVideoUrl = null }) { Icon(Icons.Default.Close, null, tint = Muted) }
                    }
                    VideoCircleMessage(selectedVideoUrl!!)
                }
            }
        }
    }
    if (showPeerProfile) PublicProfileDialog(chat.otherUid, chat.name, chat.avatarUrl) { showPeerProfile = false }
    if (showThemePicker) AlertDialog(onDismissRequest = { showThemePicker = false }, containerColor = Panel2,
        title = { Text("Оформление чата", color = White) }, text = { Column {
            listOf("blue" to "Сине-фиолетовый", "violet" to "Фиолетовый", "rose" to "Розовый", "emerald" to "Изумрудный").forEach { (value, label) ->
                TextButton(onClick = { chatTheme = value; chatRef.update("themeByUser.$currentUid", value); showThemePicker = false }, modifier = Modifier.fillMaxWidth()) {
                    Text(label, color = if (chatTheme == value) Violet else White)
                }
            }
        } }, confirmButton = { TextButton(onClick = { showThemePicker = false }) { Text("Закрыть", color = Muted) } })
    if (selectedMessage != null) {
        val target = selectedMessage!!
        val mine = target.senderId == currentUid
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            containerColor = Panel2,
            title = { Text("Действия с сообщением", color = White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Быстрая реакция", color = Muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf("❤️", "😂", "🔥", "👍", "😮", "😢").forEach { emoji ->
                            TextButton(onClick = { toggleMessageReaction(target.id, emoji); selectedMessage = null }) { Text(emoji, fontSize = 20.sp) }
                        }
                    }
                    TextButton(
                        onClick = {
                            val messageRef = db.collection("chats").document(chat.id)
                                .collection("messages").document(target.id)
                            val update = if (currentUid in target.pinnedBy) FieldValue.arrayRemove(currentUid)
                                else FieldValue.arrayUnion(currentUid)
                            messageRef.update("pinnedBy", update)
                                .addOnFailureListener { exception -> error = exception.localizedMessage ?: "Не удалось закрепить сообщение" }
                            selectedMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PushPin, null, tint = Color(0xFF9BCBFF))
                        Spacer(Modifier.width(8.dp))
                        Text(if (currentUid in target.pinnedBy) "Открепить сообщение" else "Закрепить сообщение", color = White)
                    }
                    if (mine) {
                        Divider(color = Color.White.copy(alpha = 0.10f))
                        if (target.type == "text") TextButton(
                            onClick = { draft = target.text; editingMessageId = target.id; replyTarget = null; selectedMessage = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Edit, null, tint = Violet)
                            Spacer(Modifier.width(8.dp))
                            Text("Изменить сообщение", color = White)
                        }
                        TextButton(
                            onClick = {
                                db.collection("chats").document(chat.id).collection("messages").document(target.id).delete()
                                    .addOnSuccessListener {
                                        messages = messages.filterNot { it.id == target.id }
                                        if (editingMessageId == target.id) { editingMessageId = ""; draft = "" }
                                    }
                                    .addOnFailureListener { exception -> error = exception.localizedMessage ?: "Не удалось удалить сообщение" }
                                selectedMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Delete, null, tint = Color(0xFFFF718A))
                            Spacer(Modifier.width(8.dp))
                            Text("Удалить сообщение", color = Color(0xFFFF718A))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { replyTarget = target; selectedMessage = null }) { Text("Ответить", color = Violet) } },
            dismissButton = { TextButton(onClick = { selectedMessage = null }) { Text("Закрыть", color = Muted) } }
        )
    }
    if (selectedPhotoUrl != null) FullScreenPhotoDialog(selectedPhotoUrl!!) { selectedPhotoUrl = null }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FullScreenPhotoDialog(url: String, onDismiss: () -> Unit) {
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale > 1f) offset + pan else Offset.Zero
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = url,
                contentDescription = "Фотография на весь экран",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .transformable(transformState)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(18.dp)
                    .size(46.dp).clip(CircleShape).background(Color(0x990B1020))
            ) { Icon(Icons.Default.Close, "Закрыть фотографию", tint = White) }
            Text(
                "Сведи или разведи пальцы, чтобы изменить масштаб",
                color = Color(0xFFCCCCCC),
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)
            )
        }
    }
}

@Composable
fun PublicProfileDialog(userId: String, fallbackName: String, fallbackAvatar: String, onDismiss: () -> Unit) {
    var name by remember(userId) { mutableStateOf(fallbackName) }
    var username by remember(userId) { mutableStateOf("") }
    var birthday by remember(userId) { mutableStateOf("") }
    var description by remember(userId) { mutableStateOf("") }
    var avatar by remember(userId) { mutableStateOf(fallbackAvatar) }
    var loading by remember(userId) { mutableStateOf(true) }
    LaunchedEffect(userId) {
        FirebaseFirestore.getInstance().collection("users").document(userId).get()
            .addOnSuccessListener { doc ->
                name = doc.getString("name") ?: fallbackName
                username = doc.getString("username") ?: ""
                birthday = doc.getString("birthday") ?: ""
                description = doc.getString("description") ?: ""
                avatar = doc.getString("avatarUrl") ?: fallbackAvatar
                loading = false
            }
            .addOnFailureListener { loading = false }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть", color = Violet) } },
        containerColor = Panel2,
        title = { Text("Профиль", color = White) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                ProfileAvatar(name, avatar, 82)
                Spacer(Modifier.height(10.dp))
                Text(name, color = White, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                Text("@${username.ifBlank { "username" }}", color = Violet)
                Spacer(Modifier.height(12.dp))
                if (loading) CircularProgressIndicator(color = Violet)
                else {
                    if (birthday.isNotBlank()) Text("День рождения: $birthday", color = Muted, fontSize = 13.sp)
                    if (description.isNotBlank()) Text(description, color = White, modifier = Modifier.padding(top = 10.dp))
                    if (birthday.isBlank() && description.isBlank()) Text("Пользователь пока ничего не указал.", color = Muted)
                }
            }
        }
    )
}

private fun formatVoiceDuration(durationMs: Long): String {
    val seconds = (durationMs.coerceAtLeast(0L) / 1000L).toInt()
    return "%d:%02d".format(seconds / 60, seconds % 60)
}


@Composable
fun CropStickerDialog(uri: Uri, onCancel: () -> Unit, onSave: (Uri) -> Unit) {
    val context = LocalContext.current
    var source by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableStateOf(1f) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(uri) {
        source = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
        loading = false
    }
    val preview = remember(source, zoom, offsetX, offsetY) {
        source?.let { bitmap ->
            val size = (minOf(bitmap.width, bitmap.height) / zoom).toInt().coerceAtLeast(1)
            val left = (((bitmap.width - size) / 2f) * (offsetX + 1f)).toInt().coerceIn(0, bitmap.width - size)
            val top = (((bitmap.height - size) / 2f) * (offsetY + 1f)).toInt().coerceIn(0, bitmap.height - size)
            Bitmap.createBitmap(bitmap, left, top, size, size)
        }
    }
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(22.dp)).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("СОЗДАТЬ СТИКЕР", color = White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(14.dp))
            if (loading) {
                Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Violet)
                }
            } else if (preview != null) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = "Предпросмотр обрезки стикера",
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Fit
                )
                Spacer(Modifier.height(10.dp))
                Text("Масштаб", color = Muted, fontSize = 12.sp)
                Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 1f..3f)
                Text("По горизонтали", color = Muted, fontSize = 12.sp)
                Slider(value = offsetX, onValueChange = { offsetX = it }, valueRange = -1f..1f)
                Text("По вертикали", color = Muted, fontSize = 12.sp)
                Slider(value = offsetY, onValueChange = { offsetY = it }, valueRange = -1f..1f)
            } else {
                Text("Не удалось открыть изображение", color = Color(0xFFFF8297))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Отмена") }
                Button(
                    onClick = {
                        val bitmap = preview
                        if (bitmap != null) {
                            val file = File(context.cacheDir, "sticker_${System.currentTimeMillis()}.jpg")
                            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                            onSave(Uri.fromFile(file))
                        }
                    },
                    enabled = preview != null && !loading,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Violet)
                ) { Text("Сохранить") }
            }
        }
    }
}

@Composable
fun StickerPicker(
    onSelect: (String) -> Unit,
    onClose: () -> Unit,
    customStickers: List<String> = emptyList(),
    onAdd: () -> Unit = {}
) {
    val stickers = listOf("1f602","1f970","1f525","1f44d","1f389","1f62e","1f622","1f60e","1f618","1f4af","1f917","1f92f")
    Column(Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("СТИКЕРЫ", color = Violet, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Закрыть", color = Muted) }
        }
        Text("МОИ СТИКЕРЫ", color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
            modifier = Modifier.height(170.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(customStickers) { url ->
                Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(64.dp).clickable { onSelect(url) }) {
                    AsyncImage(model = url, contentDescription = "Мой стикер", modifier = Modifier.padding(5.dp))
                }
            }
            items(stickers) { code ->
                val url = "https://cdn.jsdelivr.net/gh/jdecked/twemoji@latest/assets/72x72/$code.png"
                Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(64.dp).clickable { onSelect(url) }) {
                    AsyncImage(model = url, contentDescription = "Стикер", modifier = Modifier.padding(8.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Default.Add, null, tint = Violet)
            Spacer(Modifier.width(8.dp))
            Text("Добавить свой стикер", color = White)
        }
    }
}

@Composable
fun ProfilePage(userName: String, onLogout: () -> Unit) {
    val user = FirebaseAuth.getInstance().currentUser
    val context = LocalContext.current
    val uid = user?.uid ?: return
    val db = remember { FirebaseFirestore.getInstance() }
    var displayName by remember { mutableStateOf(userName) }
    var username by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var birthday by remember { mutableStateOf("") }
    var avatarUrl by remember { mutableStateOf("") }
    var uploading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(uid) {
        db.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                displayName = doc.getString("name") ?: displayName
                username = doc.getString("username") ?: ""
                description = doc.getString("description") ?: ""
                birthday = doc.getString("birthday") ?: ""
                avatarUrl = doc.getString("avatarUrl") ?: ""
            }
            .addOnFailureListener { status = it.localizedMessage ?: "Не удалось загрузить профиль" }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { selectedUri ->
        if (selectedUri != null && !uploading) {
            uploading = true
            status = "Загружаем фотографию..."
            uploadAvatarToSupabase(context, selectedUri, uid) { url, error ->
                uploading = false
                if (url != null) {
                    db.collection("users").document(uid).update("avatarUrl", url)
                        .addOnSuccessListener { avatarUrl = url; status = "Аватарка обновлена!" }
                        .addOnFailureListener { status = it.localizedMessage ?: "Фото загружено, но профиль не обновился" }
                } else status = error ?: "Не удалось загрузить фотографию"
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(20.dp))
        Box(contentAlignment = Alignment.BottomEnd) {
            ProfileAvatar(displayName, avatarUrl, 104)
            Surface(color = Violet, shape = CircleShape, modifier = Modifier.size(36.dp).clickable(enabled = !uploading) { imagePicker.launch("image/*") }) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.CameraAlt, contentDescription = "Изменить фото", tint = White) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(displayName.ifBlank { "Пользователь" }, color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("@${username.ifBlank { "username" }}", color = Violet, fontSize = 13.sp)
        Text(user.email ?: "", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(24.dp))

        Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("РЕДАКТИРОВАНИЕ ПРОФИЛЯ", color = Violet, fontSize = 10.sp, letterSpacing = 2.sp)
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Имя / ник") }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF303750)))
                OutlinedTextField(value = username, onValueChange = { username = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' } }, modifier = Modifier.fillMaxWidth(), label = { Text("Username без @") }, singleLine = true,
                    supportingText = { Text("Латинские буквы, цифры и _", color = Muted) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF303750)))
                OutlinedTextField(value = description, onValueChange = { if (it.length <= 160) description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("О себе") }, minLines = 2, maxLines = 4,
                    supportingText = { Text("${description.length}/160", color = Muted) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF303750)))
                OutlinedTextField(
                    value = birthday,
                    onValueChange = { birthday = it.filter { ch -> ch.isDigit() || ch == '.' }.take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Дата рождения (ДД.ММ.ГГГГ)") },
                    supportingText = { Text("Например: 24.08.2005", color = Muted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF303750))
                )
                OutlinedButton(onClick = { imagePicker.launch("image/*") }, enabled = !uploading, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text(if (uploading) "Загружаем фото..." else "Изменить фотографию")
                }
                GradientButton(if (saving) "СОХРАНЯЕМ..." else "СОХРАНИТЬ ИЗМЕНЕНИЯ") {
                    if (saving || uploading) return@GradientButton
                    val cleanName = displayName.trim()
                    val cleanUsername = username.trim().lowercase()
                    if (cleanName.isBlank()) { status = "Укажи имя профиля"; return@GradientButton }
                    if (cleanUsername.length < 3) { status = "Username должен содержать минимум 3 символа"; return@GradientButton }
                    saving = true
                    status = "Сохраняем профиль..."
                    db.collection("users").whereEqualTo("usernameLower", cleanUsername).limit(2).get()
                        .addOnSuccessListener { matches ->
                            if (matches.documents.any { it.id != uid }) {
                                saving = false
                                status = "Этот username уже занят"
                            } else {
                                val updates = mapOf("name" to cleanName, "username" to cleanUsername, "usernameLower" to cleanUsername, "description" to description.trim(), "birthday" to birthday.trim())
                                db.collection("users").document(uid).update(updates)
                                    .addOnSuccessListener { displayName = cleanName; username = cleanUsername; saving = false; status = "Профиль сохранён!" }
                                    .addOnFailureListener { saving = false; status = it.localizedMessage ?: "Не удалось сохранить профиль" }
                            }
                        }
                        .addOnFailureListener { saving = false; status = it.localizedMessage ?: "Не удалось проверить username" }
                }
            }
        }
        if (status.isNotBlank()) Text(status, color = if (status.contains("не удалось", true) || status.contains("занят", true) || status.contains("должен", true)) Color(0xFFFF6B86) else Violet, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(18.dp))
        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) { Text("ТВОЙ АККАУНТ", color = Violet, fontSize = 10.sp, letterSpacing = 2.sp); Spacer(Modifier.height(8.dp)); Text("ID: ${uid.take(12)}", color = Muted, fontSize = 12.sp) }
        }
        Spacer(Modifier.height(18.dp))
        OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Logout, null); Spacer(Modifier.width(8.dp)); Text("Выйти из аккаунта") }
        Spacer(Modifier.height(20.dp))
    }
}

private fun uploadChatMedia(
    context: Context,
    uri: Uri,
    uid: String,
    mediaType: String,
    onComplete: (String?, String?) -> Unit
) {
    Thread {
        var connection: HttpURLConnection? = null
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Не удалось прочитать файл")
            val mime = context.contentResolver.getType(uri) ?: when (mediaType) {
                "video" -> "video/mp4"
                "photo" -> "image/jpeg"
                "sticker" -> "image/jpeg"
                else -> "audio/mp4"
            }
            val ext = when {
                mime.contains("image/png") -> "png"
                mime.contains("image/webp") -> "webp"
                mime.contains("image") -> "jpg"
                mime.contains("webm") -> "webm"
                mime.contains("3gpp") -> "3gp"
                mime.contains("mpeg") -> "mp3"
                mime.contains("wav") -> "wav"
                mime.contains("quicktime") -> "mov"
                mime.contains("video") -> "mp4"
                else -> "m4a"
            }
            val path = "$uid/${mediaType}_${System.currentTimeMillis()}.$ext"
            val encoded = path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val endpoint = BuildConfig.SUPABASE_URL.trimEnd('/') + "/storage/v1/object/chat-media/$encoded"
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 20000; readTimeout = 60000; doOutput = true
                setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer ${BuildConfig.SUPABASE_PUBLISHABLE_KEY}")
                setRequestProperty("Content-Type", mime)
                setRequestProperty("x-upsert", "true")
            }
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val body = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException("Supabase $code: ${body.take(180)}")
            }
            val publicUrl = BuildConfig.SUPABASE_URL.trimEnd('/') + "/storage/v1/object/public/chat-media/$encoded"
            Handler(Looper.getMainLooper()).post { onComplete(publicUrl, null) }
        } catch (e: Exception) {
            Handler(Looper.getMainLooper()).post { onComplete(null, e.localizedMessage ?: "Ошибка загрузки") }
        } finally { connection?.disconnect() }
    }.start()
}

private fun uploadAvatarToSupabase(
    context: Context,
    imageUri: Uri,
    uid: String,
    onComplete: (String?, String?) -> Unit
) {
    Thread {
        var connection: HttpURLConnection? = null
        try {
            val bytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Не удалось прочитать выбранное фото")
            val mimeType = context.contentResolver.getType(imageUri) ?: "image/jpeg"
            val extension = when (mimeType.lowercase()) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            val objectPath = "$uid/avatar_${System.currentTimeMillis()}.$extension"
            val encodedPath = objectPath.split("/").joinToString("/") {
                URLEncoder.encode(it, "UTF-8").replace("+", "%20")
            }
            val endpoint = BuildConfig.SUPABASE_URL.trimEnd('/') +
                "/storage/v1/object/chat-media/$encodedPath"
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer ${BuildConfig.SUPABASE_PUBLISHABLE_KEY}")
                setRequestProperty("Content-Type", mimeType)
                setRequestProperty("x-upsert", "true")
            }
            connection.outputStream.use { it.write(bytes) }
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                val response = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException("Supabase ответил $responseCode: ${response.take(220)}")
            }
            val publicUrl = BuildConfig.SUPABASE_URL.trimEnd('/') +
                "/storage/v1/object/public/chat-media/$encodedPath"
            onComplete(publicUrl, null)
        } catch (e: Exception) {
            onComplete(null, e.localizedMessage ?: "Ошибка загрузки фото")
        } finally {
            connection?.disconnect()
        }
    }.start()
}

@Composable
fun NeonField(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false
) {
    OutlinedTextField(
        value = value, onValueChange = onValue, modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(hint, color = Muted, fontSize = 13.sp) },
        leadingIcon = { Icon(icon, null, tint = Violet) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(15.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = White, unfocusedTextColor = White,
            focusedBorderColor = Blue, unfocusedBorderColor = Color(0xFF2A3047),
            cursorColor = Violet
        )
    )
}

@Composable
fun GradientButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(15.dp))
            .background(Neon).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = White, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@Composable
fun LogoMark(size: Int) {
    val transition = rememberInfiniteTransition(label = "logo-pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "logo-scale"
    )
    Box(
        Modifier.size(size.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }
            .clip(RoundedCornerShape((size / 3).dp)).background(Neon),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Forum, null, tint = White, modifier = Modifier.size((size * .52f).dp))
    }
}

@Composable
fun Avatar(name: String, size: Int = 48) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Neon), contentAlignment = Alignment.Center) {
        Text(name.firstOrNull()?.uppercase() ?: "S", color = White, fontWeight = FontWeight.Bold, fontSize = (size / 2.5f).sp)
    }
}

@Composable
fun ProfileAvatar(name: String, avatarUrl: String, size: Int = 48) {
    if (avatarUrl.isNotBlank()) {
        AsyncImage(model = avatarUrl, contentDescription = "Аватар $name", modifier = Modifier.size(size.dp).clip(CircleShape))
    } else Avatar(name, size)
}

@Composable
fun EmptyState(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxWidth().padding(top = 55.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Violet, modifier = Modifier.size(54.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, color = White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(subtitle, color = Muted, fontSize = 13.sp)
    }
}

fun formatTime(time: Long): String =
    if (time <= 0L) "" else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))


@Composable
private fun VideoCircleMessage(url: String) {
    val context = LocalContext.current
    var isPlaying by remember(url) { mutableStateOf(false) }
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }
                override fun onPlayerError(errorValue: androidx.media3.common.PlaybackException) {
                    isPlaying = false
                }
            })
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    Box(
        Modifier.size(190.dp).clip(CircleShape).background(Color(0xFF202943)),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = false
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { it.player = player }
        )
        IconButton(
            onClick = {
                if (player.isPlaying) player.pause() else player.play()
            },
            modifier = Modifier.size(54.dp).clip(CircleShape).background(Color(0x99080A12))
        ) {
            Icon(
                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Пауза видео" else "Воспроизвести видеокружок",
                tint = White,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}
