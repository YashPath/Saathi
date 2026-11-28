package com.yashpathak.saathi

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.MimeTypeMap
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

// Brand colours: deep green, warm cream, saffron accent
internal val Ink = Color(0xFF1C2B25)
internal val Green = Color(0xFF2E6B4F)
internal val Cream = Color(0xFFFAF6EE)
internal val Sand = Color(0xFFF0E6D4)
internal val Paper = Color(0xFFFFFDF8)
internal val Accent = Color(0xFFB8611A)
internal val Muted = Color(0xFF5F6B65)
internal val Danger = Color(0xFFB3261E)

private val SaathiColors = lightColorScheme(
    primary = Green, onPrimary = Color.White, secondary = Accent, background = Cream, surface = Cream,
    surfaceVariant = Sand, onSurface = Ink, onBackground = Ink, error = Danger,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(this)
        val api = Api(store)
        setContent {
            MaterialTheme(colorScheme = SaathiColors) {
                var loggedIn by remember { mutableStateOf(store.token != null) }
                if (loggedIn) Home(store, api) { loggedIn = false } else AuthScreen(store, api) { loggedIn = true }
            }
        }
    }
}

// --- roles: names, icons and the quick actions each role sees ---------------------------------

data class RoleInfo(val key: String, val title: String, val hindi: String, val icon: ImageVector)

val ROLES = listOf(
    RoleInfo("shopkeeper", "Shopkeeper", "Dukaandaar", Icons.Default.Storefront),
    RoleInfo("professor", "Professor", "Teacher", Icons.Default.School),
    RoleInfo("student", "Student", "Vidyarthi", Icons.Default.Person),
)

fun roleInfo(key: String) = ROLES.firstOrNull { it.key == key } ?: ROLES[0]

/** A one-tap action. `send = true` sends at once; otherwise the example is put in the box to edit. */
data class QuickAction(val label: String, val icon: ImageVector, val text: String, val send: Boolean)

fun quickActions(role: String): List<QuickAction> = when (role) {
    "shopkeeper" -> listOf(
        QuickAction("Udhaar likho", Icons.Default.CurrencyRupee, "Sharma ji ka 500 udhaar likh do", false),
        QuickAction("Payment mila", Icons.Default.Payments, "Sharma ne 500 de diye", false),
        QuickAction("Bill banao", Icons.Default.Receipt, "2 maggi ka bill banao", false),
        QuickAction("Aaj ka hisaab", Icons.Default.BarChart, "aaj ka hisaab", true),
        QuickAction("Kiska baaki hai?", Icons.Default.Groups, "kis kis ka paisa baaki hai?", true),
        QuickAction("Stock dekho", Icons.Default.Inventory2, "stock dikhao", true),
    )
    "professor" -> listOf(
        QuickAction("Attendance", Icons.Default.EventAvailable, "CSE-3 attendance: 2 absent", false),
        QuickAction("Kam attendance", Icons.Default.Warning, "kiski attendance 75% se kam hai?", true),
        QuickAction("Marks", Icons.Default.Grade, "CSE-3 quiz 1 out of 10: roll 1 ko 8, roll 2 ko 6", false),
        QuickAction("Assignment", Icons.Default.Task, "CSE-3 assignment: DBMS project, due 5 December", false),
        QuickAction("Class banao", Icons.Default.Groups, "CSE-3 class banao", false),
        QuickAction("Students add", Icons.Default.PersonAdd, "CSE-3 me students add karo: 1 Ravi 9811100001, 2 Neha", false),
    )
    else -> listOf(
        QuickAction("Meri attendance", Icons.Default.EventAvailable, "meri attendance kitni hai?", true),
        QuickAction("Doubt poocho", Icons.Default.QuestionAnswer, "photosynthesis kya hai?", false),
        QuickAction("Class join", Icons.Default.Groups, "join CSE-3", false),
    )
}

// --- login and sign-up --------------------------------------------------------------------------

@Composable
fun AuthScreen(store: Store, api: Api, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var signUp by remember { mutableStateOf(false) }
    var server by remember { mutableStateOf(store.server) }
    var showServer by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("shopkeeper") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var slow by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val ready = phone.filter(Char::isDigit).length >= 10 && pin.length == 6 &&
        (!signUp || (if (role == "student") code.length == 6 else name.isNotBlank()))

    fun submit() {
        store.server = server
        busy = true; slow = false; error = null
        scope.launch {
            val timer = launch { delay(6_000); slow = true }
            try {
                if (signUp) api.register(phone, pin, role, name, code) else api.login(phone, pin)
                onDone()
            } catch (e: ApiError) {
                error = e.message
            } finally {
                timer.cancel(); busy = false; slow = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Cream).verticalScroll(rememberScrollState()).imePadding()) {
        // header
        Column(
            Modifier.fillMaxWidth().background(Ink).statusBarsPadding().padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Accent), contentAlignment = Alignment.Center) {
                Text("S", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text("Saathi", color = Cream, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text("Aapka AI saathi, dukaan aur class dono ke liye.\nHindi, English ya Hinglish mein bolo ya likho.",
                color = Cream.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge)
        }

        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Log in / New account switch
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Sand).padding(4.dp)) {
                listOf(false to "Log in", true to "Naya account").forEach { (value, label) ->
                    val on = signUp == value
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Paper else Color.Transparent)
                            .clickable { signUp = value; error = null }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(label, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) Ink else Muted) }
                }
            }

            if (signUp) {
                Text("Aap kaun hain?", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ROLES.forEach { r ->
                        val on = role == r.key
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Green.copy(alpha = 0.1f) else Paper)
                                .border(if (on) 2.dp else 1.dp, if (on) Green else Sand, RoundedCornerShape(14.dp))
                                .clickable { role = r.key }.padding(vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(r.icon, null, tint = if (on) Green else Muted, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(r.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(r.hindi, color = Muted, fontSize = 12.sp)
                        }
                    }
                }
                if (role == "student") {
                    Field(code, { code = it.filter(Char::isDigit).take(6) }, "Professor se mila 6-digit setup code",
                        Icons.Default.Key, KeyboardType.NumberPassword)
                } else {
                    Field(name, { name = it }, if (role == "shopkeeper") "Dukaan ka naam" else "Aapka naam", Icons.Default.Badge)
                }
            }

            Field(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(13) }, "Mobile number", Icons.Default.Phone,
                KeyboardType.Phone)
            Field(pin, { pin = it.filter(Char::isDigit).take(6) }, if (signUp) "Naya 6-digit PIN banao" else "6-digit PIN",
                Icons.Default.Lock, KeyboardType.NumberPassword, secret = true)

            error?.let {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Danger.copy(alpha = 0.08f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ErrorOutline, null, tint = Danger)
                    Spacer(Modifier.width(8.dp))
                    Text(it, color = Danger)
                }
            }

            Button(onClick = { submit() }, enabled = ready && !busy, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp)) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Ek second…", fontSize = 17.sp)
                } else Text(if (signUp) "Account banao" else "Log in", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            if (slow) Text("Server jag raha hai, pehli baar 1 minute tak lag sakta hai…", color = Muted,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

            TextButton(onClick = { showServer = !showServer }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Icon(Icons.Default.Settings, null, modifier = Modifier.size(16.dp), tint = Muted)
                Spacer(Modifier.width(6.dp))
                Text("Server settings", color = Muted)
            }
            if (showServer) {
                Field(server, { server = it }, "Server address", Icons.Default.Dns, KeyboardType.Uri)
                TextButton(onClick = { server = DEFAULT_SERVER }) { Text("Default server use karo") }
            }
        }
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, icon: ImageVector,
          keyboard: KeyboardType = KeyboardType.Text, secret: Boolean = false) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, leadingIcon = { Icon(icon, null, tint = Muted) }, singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Paper, unfocusedContainerColor = Paper,
            unfocusedBorderColor = Sand),
        modifier = Modifier.fillMaxWidth(),
    )
}

// --- home with tabs -----------------------------------------------------------------------------

@Composable
fun Home(store: Store, api: Api, onSignedOut: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<QuickAction?>(null) }  // a Home tile that opens the chat
    val signOut = { store.signOut(); onSignedOut() }
    Scaffold(
        containerColor = Cream,
        bottomBar = {
            NavigationBar(containerColor = Paper, tonalElevation = 2.dp) {
                val colors = NavigationBarItemDefaults.colors(selectedIconColor = Green, selectedTextColor = Green,
                    indicatorColor = Green.copy(alpha = 0.12f))
                NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Default.Home, null) }, label = { Text("Home") }, colors = colors)
                NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.AutoMirrored.Filled.Chat, null) }, label = { Text("Chat") }, colors = colors)
                NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Default.Insights, null) }, label = { Text("Dashboard") }, colors = colors)
                NavigationBarItem(tab == 3, { tab = 3 }, { Icon(Icons.Default.Person, null) }, label = { Text("Account") }, colors = colors)
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad)) {
            when (tab) {
                0 -> HomeScreen(store, api, onAction = { pending = it; tab = 1 }, onExpired = signOut)
                1 -> ChatScreen(store, api, signOut, pending) { pending = null }
                2 -> DashboardScreen(store)
                else -> AccountScreen(store, api, signOut)
            }
        }
    }
}

@Composable
fun TopBar(title: String, subtitle: String, icon: ImageVector) {
    Row(
        Modifier.fillMaxWidth().background(Ink).statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = Cream, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = Cream.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

// --- chat ---------------------------------------------------------------------------------------

sealed class Item {
    data class Me(val text: String) : Item()
    data class Bot(val text: String, val label: String? = null, val error: Boolean = false) : Item()
    data class Attachment(val file: FileRef) : Item()
    data class Outgoing(val share: Share) : Item()
}

@Composable
fun ChatScreen(store: Store, api: Api, onExpired: () -> Unit, incoming: QuickAction? = null, onUsed: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = remember { mutableStateListOf<Item>() }
    var quick by remember { mutableStateOf(listOf<String>()) }
    var input by remember { mutableStateOf(TextFieldValue("")) }
    var busy by remember { mutableStateOf(false) }
    var slow by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val role = roleInfo(store.role)

    fun fail(e: ApiError) {
        if (e.expired) onExpired() else items.add(Item.Bot(e.message ?: "Kuch gadbad ho gayi. Dobara try karein.", error = true))
    }

    fun show(turn: Turn) {
        turn.heard?.let { items.add(Item.Me("🎙 $it")) }
        items.add(Item.Bot(turn.reply))
        turn.messages.forEach { items.add(Item.Bot(it)) }
        turn.files.forEach { items.add(Item.Attachment(it)) }
        turn.shares.forEach { items.add(Item.Outgoing(it)) }
        quick = turn.quickReplies
    }

    /** Run one request with the "working" indicator and the slow-server hint. */
    fun work(block: suspend () -> Unit) {
        busy = true; slow = false; quick = emptyList()
        scope.launch {
            val timer = launch { delay(8_000); slow = true }
            try { block() } catch (e: ApiError) { fail(e) } finally { timer.cancel(); busy = false; slow = false }
        }
    }

    fun send(text: String) {
        if (text.isBlank() || busy) return
        items.add(Item.Me(text)); input = TextFieldValue("")
        work { show(api.chat(text)) }
    }

    fun useAction(a: QuickAction) {
        if (a.send) send(a.text) else input = TextFieldValue(a.text, TextRange(a.text.length))
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) Toast.makeText(context, "Voice ke liye microphone permission chahiye.", Toast.LENGTH_LONG).show()
    }

    fun toggleRecording() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO); return
        }
        if (!recording) {
            recording = recorder.start()
            if (!recording) Toast.makeText(context, "Microphone shuru nahi ho paya.", Toast.LENGTH_SHORT).show()
            return
        }
        recording = false
        val file = recorder.stop() ?: return
        work { try { show(api.voice(file)) } finally { file.delete() } }
    }

    LaunchedEffect(incoming) { incoming?.let { useAction(it); onUsed() } }

    LaunchedEffect(Unit) {
        try {
            api.history().forEach { (r, text) -> items.add(if (r == "user") Item.Me(text) else Item.Bot(text)) }
        } catch (e: ApiError) { fail(e) }
        loaded = true
        while (true) { // new messages from other people and the evening jobs
            try {
                api.inbox().forEach { n ->
                    n.text?.let { items.add(Item.Bot(it, "Naya message")) }
                    n.filename?.let { f -> items.add(Item.Attachment(FileRef(n.id, f))) }
                }
            } catch (e: ApiError) { if (e.expired) { onExpired(); break } }
            delay(20_000)
        }
    }
    LaunchedEffect(items.size, busy) { if (items.isNotEmpty()) list.animateScrollToItem(items.size - 1 + (if (busy) 1 else 0)) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(store.name.ifBlank { "Saathi" }, "${role.title} · Saathi AI", role.icon)

        if (loaded && items.isEmpty()) {
            Welcome(store, role, Modifier.weight(1f)) { useAction(it) }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!loaded) item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(color = Green) } }
                items(items) { item -> Box(Modifier.animateItem()) {
                    when (item) {
                        is Item.Me -> Bubble(item.text, mine = true)
                        is Item.Bot -> Bubble(item.text, mine = false, label = item.label, error = item.error)
                        is Item.Attachment -> FileCard(item.file) { scope.launch { openFile(context, api, item.file) } }
                        is Item.Outgoing -> ShareCard(item.share, onWhatsApp = { whatsApp(context, item.share) },
                            onSms = { sms(context, item.share) },
                            onFile = item.share.fileId?.let { id -> fun() { scope.launch { openFile(context, api, FileRef(id, "upi_qr.png")) } } })
                    }
                } }
                if (busy) item { Typing(slow) }
            }
        }

        // approval buttons, big and clear
        if (quick.isNotEmpty()) ApprovalBar(quick, enabled = !busy) { send(it) }

        // one-tap actions for this role
        if (quick.isEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickActions(store.role).forEach { a ->
                    AssistChip(onClick = { useAction(a) }, enabled = !busy && !recording,
                        label = { Text(a.label) }, leadingIcon = { Icon(a.icon, null, Modifier.size(18.dp), tint = Green) },
                        shape = RoundedCornerShape(20.dp),
                        colors = AssistChipDefaults.assistChipColors(containerColor = Paper),
                        border = BorderStroke(1.dp, Sand))
                }
            }
        }

        // input row: WhatsApp style, mic when empty, send when there is text
        Row(Modifier.fillMaxWidth().background(Paper).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom) {
            if (recording) {
                Recording(Modifier.weight(1f).height(56.dp))
            } else {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f),
                    placeholder = { Text("Likho ya mic dabao…") }, maxLines = 4, shape = RoundedCornerShape(26.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Cream, unfocusedContainerColor = Cream,
                        unfocusedBorderColor = Sand, focusedBorderColor = Green))
            }
            Spacer(Modifier.width(8.dp))
            val hasText = input.text.isNotBlank()
            FilledIconButton(
                onClick = { if (hasText && !recording) send(input.text.trim()) else toggleRecording() },
                enabled = !busy, modifier = Modifier.size(56.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = if (recording) Danger else Green),
            ) {
                Icon(
                    when { recording -> Icons.Default.Stop; hasText -> Icons.AutoMirrored.Filled.Send; else -> Icons.Default.Mic },
                    contentDescription = when { recording -> "Roko aur bhejo"; hasText -> "Bhejo"; else -> "Bol ke bhejo" },
                    tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
fun Welcome(store: Store, role: RoleInfo, modifier: Modifier, onAction: (QuickAction) -> Unit) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Namaste${store.name.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""}! 🙏",
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(when (role.key) {
            "shopkeeper" -> "Udhaar, payment, stock aur bill, sab bas bolke ya likhke. Neeche se koi kaam chuno:"
            "professor" -> "Attendance, marks, assignments aur notes, sab bas bolke ya likhke. Neeche se koi kaam chuno:"
            else -> "Pehle \"join CSE-3\" likhke class join karo, phir attendance ya doubt poocho:"
        }, color = Muted, style = MaterialTheme.typography.bodyLarge)
        quickActions(role.key).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { a ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Paper).border(1.dp, Sand, RoundedCornerShape(16.dp))
                            .clickable { onAction(a) }.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Green.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center) { Icon(a.icon, null, tint = Green) }
                        Text(a.label, fontWeight = FontWeight.SemiBold)
                        Text("“${a.text}”", color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Accent.copy(alpha = 0.08f)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Mic, null, tint = Accent)
            Spacer(Modifier.width(10.dp))
            Text("Tip: mic dabake seedha bolo, jaise “Gupta ka balance batao”.", color = Ink)
        }
    }
}

@Composable
fun ApprovalBar(options: List<String>, enabled: Boolean, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Accent.copy(alpha = 0.08f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Confirm karein: abhi save nahi hua hai", fontWeight = FontWeight.SemiBold, color = Accent)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEach { o ->
                val yes = o.equals("Haan", ignoreCase = true)
                Button(onClick = { onPick(o) }, enabled = enabled, modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (yes) Green else Danger)) {
                    Icon(if (yes) Icons.Default.Check else Icons.Default.Close, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (yes) "Haan" else "Nahi", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun Typing(slow: Boolean) {
    val t = rememberInfiniteTransition(label = "typing")
    val a = t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "dots")
    Column {
        Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Paper).border(1.dp, Sand, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                Box(Modifier.size(8.dp).alpha(if (i == 1) 1.3f - a.value else a.value).clip(CircleShape).background(Green))
                if (i < 2) Spacer(Modifier.width(5.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text("Saathi kaam kar raha hai…", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        if (slow) Text("Server jag raha hai, thoda ruko (1 minute tak)…", color = Muted,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
    }
}

@Composable
fun Recording(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "rec")
    val a = t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse")
    Row(modifier.clip(RoundedCornerShape(26.dp)).background(Danger.copy(alpha = 0.08f)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).alpha(a.value).clip(CircleShape).background(Danger))
        Spacer(Modifier.width(10.dp))
        Text("Bol rahe hain… bhejne ke liye ■ dabao", color = Danger, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Bubble(text: String, mine: Boolean, label: String? = null, error: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom) {
        if (!mine) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(if (error) Danger else Accent), contentAlignment = Alignment.Center) {
                Text(if (error) "!" else "S", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Spacer(Modifier.width(6.dp))
        }
        Column(
            Modifier.widthIn(max = 290.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (mine) 18.dp else 4.dp,
                    bottomEnd = if (mine) 4.dp else 18.dp))
                .background(when { mine -> Green; error -> Danger.copy(alpha = 0.08f); else -> Paper })
                .then(if (mine) Modifier else Modifier.border(1.dp, if (error) Danger.copy(alpha = 0.3f) else Sand,
                    RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            label?.let { Text(it, color = Accent, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelSmall) }
            Text(if (mine || error) AnnotatedString(text) else highlightMoney(text),
                color = if (mine) Color.White else if (error) Danger else Ink, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private val MONEY = Regex("""₹\s?[\d,]+(\.\d+)?|\b[\d,]+(\.\d+)?\s?(rupaye|rupees|rs\.?)""", RegexOption.IGNORE_CASE)

/** Bold green rupee amounts so the important number in a reply stands out. */
fun highlightMoney(text: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    MONEY.findAll(text).forEach { m ->
        append(text.substring(last, m.range.first))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Green)) { append(m.value) }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

@Composable
fun FileCard(file: FileRef, onOpen: () -> Unit) {
    val pdf = file.filename.endsWith(".pdf", ignoreCase = true)
    val excel = file.filename.endsWith(".xlsx", ignoreCase = true)
    Row(Modifier.padding(start = 34.dp).fillMaxWidth(0.85f).clip(RoundedCornerShape(16.dp)).background(Paper)
        .border(1.dp, Sand, RoundedCornerShape(16.dp)).clickable(onClick = onOpen).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background((if (pdf) Danger else Green).copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center) {
            Icon(if (pdf) Icons.Default.PictureAsPdf else if (excel) Icons.Default.TableChart else Icons.Default.Image, null,
                tint = if (pdf) Danger else Green)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(when { pdf -> "Bill (PDF)"; excel -> "Excel sheet"; else -> "File" }, fontWeight = FontWeight.SemiBold)
            Text(file.filename, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Text("Kholo", color = Green, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ShareCard(share: Share, onWhatsApp: () -> Unit, onSms: () -> Unit, onFile: (() -> Unit)?) {
    Column(Modifier.padding(start = 34.dp).fillMaxWidth(0.92f).clip(RoundedCornerShape(16.dp)).background(Paper)
        .border(1.dp, Sand, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.Send, null, tint = Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("+${share.to} ko bhejne ke liye taiyaar", fontWeight = FontWeight.SemiBold, color = Accent)
        }
        if (share.text.isNotBlank()) Text(share.text, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onWhatsApp, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25A244))) { Text("WhatsApp") }
            OutlinedButton(onClick = onSms, shape = RoundedCornerShape(12.dp)) { Text("SMS") }
            onFile?.let { OutlinedButton(onClick = it, shape = RoundedCornerShape(12.dp)) { Text("UPI QR") } }
        }
    }
}

fun whatsApp(context: Context, share: Share) =
    startSafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${share.to}?text=${Uri.encode(share.text)}")))

fun sms(context: Context, share: Share) =
    startSafely(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:+${share.to}")).putExtra("sms_body", share.text))

private fun startSafely(context: Context, intent: Intent) {
    try { context.startActivity(intent) } catch (e: Exception) {
        Toast.makeText(context, "Bhejne ke liye koi app nahi mila.", Toast.LENGTH_SHORT).show()
    }
}

suspend fun openFile(context: Context, api: Api, file: FileRef) {
    try {
        val dir = File(context.cacheDir, "downloads").apply { mkdirs() }
        val local = api.download(file.id, file.filename, dir)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", local)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(local.extension.lowercase()) ?: "*/*"
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(view, file.filename))
    } catch (e: ApiError) {
        Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, "${file.filename} kholne ke liye koi app nahi mila.", Toast.LENGTH_SHORT).show()
    }
}

// --- voice --------------------------------------------------------------------------------------

/** Records AAC audio into the cache; Gemini accepts audio/aac. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    fun start(): Boolean = try {
        val out = File(context.cacheDir, "voice_${System.currentTimeMillis()}.aac")
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioSamplingRate(16_000)
        r.setAudioEncodingBitRate(32_000)
        r.setOutputFile(out.absolutePath)
        r.prepare()
        r.start()
        recorder = r; file = out
        true
    } catch (e: Exception) {
        cancel(); false
    }

    /** Stop and return the recording, or null if it was too short or failed. */
    fun stop(): File? {
        val r = recorder ?: return null
        val out = file
        recorder = null; file = null
        return try { r.stop(); r.release(); out?.takeIf { it.length() > 0 } } catch (e: Exception) { r.release(); out?.delete(); null }
    }

    fun cancel() {
        runCatching { recorder?.release() }
        recorder = null; file?.delete(); file = null
    }
}

// --- dashboard and account ----------------------------------------------------------------------

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DashboardScreen(store: Store) {
    var loading by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Dashboard", "Aapka hisaab ek nazar mein", Icons.Default.Insights)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Green, trackColor = Sand)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true // the page keeps its token in sessionStorage
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) { loading = true }
                        override fun onPageFinished(view: WebView?, url: String?) { loading = false }
                    }
                    loadUrl("${store.server}/dashboard#t=${store.token}")
                }
            },
        )
    }
}

@Composable
fun AccountScreen(store: Store, api: Api, onSignedOut: () -> Unit) {
    val scope = rememberCoroutineScope()
    val role = roleInfo(store.role)
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Account", "Aapki profile", Icons.Default.Person)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper).border(1.dp, Sand, RoundedCornerShape(18.dp))
                .padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) {
                    Text(store.name.take(1).uppercase().ifBlank { "S" }, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(store.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(role.icon, null, tint = Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${role.title} · ${role.hindi}", color = Accent)
                    }
                }
            }

            Text("Saathi se kya bol sakte hain", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper).border(1.dp, Sand, RoundedCornerShape(18.dp))) {
                quickActions(store.role).forEachIndexed { i, a ->
                    if (i > 0) HorizontalDivider(color = Sand)
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(a.icon, null, tint = Green)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(a.label, fontWeight = FontWeight.Medium)
                            Text("“${a.text}”", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Green.copy(alpha = 0.08f)).padding(14.dp)) {
                Icon(Icons.Default.Lock, null, tint = Green)
                Spacer(Modifier.width(10.dp))
                Text("₹5,000 se bade payment, bill cancel aur messages bina aapke “Haan” ke kabhi save nahi hote.", color = Ink)
            }

            OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Danger)) {
                Icon(Icons.AutoMirrored.Filled.Logout, null, tint = Danger)
                Spacer(Modifier.width(8.dp))
                Text("Sabhi phones se log out", color = Danger, fontWeight = FontWeight.SemiBold)
            }
            Text("Server: ${store.server}", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Log out karein?") },
            text = { Text("Is account se sabhi phones aur dashboard links band ho jayenge. Dobara PIN se login kar sakte hain.") },
            confirmButton = { TextButton(onClick = { confirm = false; scope.launch { api.logout(); onSignedOut() } }) { Text("Log out", color = Danger) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Rehne do") } },
        )
    }
}
