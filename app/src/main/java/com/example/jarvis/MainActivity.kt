package com.example.jarvis

import android.content.ActivityNotFoundException
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Midnight = Color(0xFF080D14)
private val Panel = Color(0xFF111A24)
private val Cyan = Color(0xFF54E5D2)
private val Muted = Color(0xFF91A2B5)

class MainActivity : ComponentActivity() {
    private var speechEngine: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        speechEngine = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                speechEngine?.language = Locale.forLanguageTag("en-IN")
            }
        }

        setContent {
            MaterialTheme {
                JarvisScreen(
                    initialHandsFree = getSharedPreferences(
                        JarvisListeningService.PREFERENCES,
                        MODE_PRIVATE,
                    ).getBoolean(JarvisListeningService.PREF_ENABLED, false),
                    initialAssistantName = getSharedPreferences(
                        JarvisListeningService.PREFERENCES,
                        MODE_PRIVATE,
                    ).getString(JarvisListeningService.PREF_NAME, "Boss") ?: "Boss",
                    initialSpeechLanguage = getSharedPreferences(
                        JarvisListeningService.PREFERENCES,
                        MODE_PRIVATE,
                    ).getString(JarvisListeningService.PREF_LANGUAGE, "en-IN") ?: "en-IN",
                    onHandsFreeToggle = { enabled, language ->
                        if (!enabled) {
                            stopService(Intent(this, JarvisListeningService::class.java))
                            getSharedPreferences(JarvisListeningService.PREFERENCES, MODE_PRIVATE)
                                .edit()
                                .putBoolean(JarvisListeningService.PREF_ENABLED, false)
                                .apply()
                            true
                        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                            !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
                        ) {
                            Toast.makeText(
                                this,
                                "Hands-free needs Android 12+ with on-device speech recognition.",
                                Toast.LENGTH_LONG,
                            ).show()
                            false
                        } else {
                            try {
                                val serviceIntent = Intent(this, JarvisListeningService::class.java)
                                    .setAction(JarvisListeningService.ACTION_START)
                                    .putExtra(JarvisListeningService.EXTRA_LANGUAGE, language)
                                startForegroundService(serviceIntent)
                                true
                            } catch (_: SecurityException) {
                                Toast.makeText(this, "Microphone permission is required.", Toast.LENGTH_SHORT).show()
                                false
                            } catch (_: IllegalStateException) {
                                Toast.makeText(this, "Open Jarvis to start hands-free listening.", Toast.LENGTH_SHORT).show()
                                false
                            }
                        }
                    },
                    onSpeak = { message, language ->
                        speechEngine?.let { engine ->
                            val status = engine.setLanguage(Locale.forLanguageTag(language))
                            if (status < TextToSpeech.LANG_AVAILABLE) {
                                engine.setLanguage(Locale.forLanguageTag("en-IN"))
                            }
                            engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis-reply")
                        }
                    },
                    onPerformAction = { action -> performAssistantAction(action) },
                    onToast = { message ->
                        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        speechEngine?.stop()
        speechEngine?.shutdown()
        speechEngine = null
        super.onDestroy()
    }
}

private data class ConversationLine(val message: String, val fromJarvis: Boolean)

@Composable
private fun JarvisScreen(
    initialHandsFree: Boolean,
    initialAssistantName: String,
    initialSpeechLanguage: String,
    onHandsFreeToggle: (Boolean, String) -> Boolean,
    onSpeak: (String, String) -> Unit,
    onPerformAction: (AssistantAction) -> String,
    onToast: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var handsFree by remember { mutableStateOf(initialHandsFree) }
    var assistantName by remember { mutableStateOf(initialAssistantName) }
    var showNameDialog by remember { mutableStateOf(false) }
    var speechLanguage by remember { mutableStateOf(initialSpeechLanguage) }
    val conversation = remember {
        mutableStateListOf(
            ConversationLine(wakeGreeting(initialAssistantName, initialSpeechLanguage), true),
        )
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val conversationListState = rememberLazyListState()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        val microphoneGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        val notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            permissions[Manifest.permission.POST_NOTIFICATIONS] == true
        if (microphoneGranted && notificationsGranted) {
            handsFree = onHandsFreeToggle(true, speechLanguage)
        } else {
            onToast("Allow microphone and notifications to use hands-free mode.")
        }
    }

    fun toggleHandsFree() {
        if (handsFree) {
            handsFree = onHandsFreeToggle(false, speechLanguage)
            return
        }
        val permissions = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            handsFree = onHandsFreeToggle(true, speechLanguage)
        } else {
            permissionLauncher.launch(permissions.toTypedArray())
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        listening = false
        val spokenText = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spokenText.isNullOrBlank()) {
            input = spokenText
            handleCommand(
                spokenText,
                conversation,
                onSpeak,
                onPerformAction,
                speechLanguage,
                assistantName,
            )
            input = ""
        }
    }

    fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLanguage)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Jarvis")
        }
        try {
            listening = true
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            listening = false
            onToast("Speech recognition is not available on this device.")
        }
    }

    fun send() {
        val command = input.trim()
        if (command.isNotEmpty()) {
            keyboard?.hide()
            handleCommand(command, conversation, onSpeak, onPerformAction, speechLanguage, assistantName)
            input = ""
        }
    }

    LaunchedEffect(conversation.size) {
        if (conversation.isNotEmpty()) {
            conversationListState.animateScrollToItem(conversation.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B1420), Midnight, Midnight),
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 22.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Header(
            speechLanguage = speechLanguage,
            handsFree = handsFree,
            assistantName = assistantName,
            onToggleLanguage = {
                speechLanguage = if (speechLanguage == "en-IN") "hi-IN" else "en-IN"
                context.getSharedPreferences(JarvisListeningService.PREFERENCES, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putString(JarvisListeningService.PREF_LANGUAGE, speechLanguage)
                    .apply()
                if (handsFree) onHandsFreeToggle(true, speechLanguage)
            },
            onToggleHandsFree = ::toggleHandsFree,
            onEditName = { showNameDialog = true },
        )
        if (showNameDialog) {
            NameDialog(
                currentName = assistantName,
                onDismiss = { showNameDialog = false },
                onSave = { name ->
                    assistantName = name
                    context.getSharedPreferences(
                        JarvisListeningService.PREFERENCES,
                        android.content.Context.MODE_PRIVATE,
                    ).edit().putString(JarvisListeningService.PREF_NAME, name).apply()
                    showNameDialog = false
                },
            )
        }
        Spacer(Modifier.height(14.dp))
        OrbitalCore(listening = listening)
        Text(
            text = when {
                listening -> "I'M LISTENING"
                handsFree -> "SAY “JARVIS” TO START"
                else -> "READY WHEN YOU ARE"
            },
            color = if (listening || handsFree) Cyan else Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.4.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("QUICK ACTIONS", color = Muted, fontSize = 10.sp, letterSpacing = 1.8.sp)
            Text("Tap to launch", color = Muted.copy(alpha = 0.65f), fontSize = 10.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickAction("Search", Icons.Default.Search, Modifier.weight(1f)) {
                input = "search "
            }
            QuickAction("Alarm", Icons.Default.Alarm, Modifier.weight(1f)) {
                input = "set an alarm for "
            }
            QuickAction("Directions", Icons.Default.Map, Modifier.weight(1f)) {
                input = "directions to "
            }
            QuickAction("Weather", Icons.Default.WbSunny, Modifier.weight(1f)) {
                handleCommand("weather", conversation, onSpeak, onPerformAction, speechLanguage, assistantName)
            }
        }

        Spacer(Modifier.height(22.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("CONVERSATION", color = Muted, fontSize = 10.sp, letterSpacing = 1.8.sp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(5.dp).clip(CircleShape).background(Cyan))
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            state = conversationListState,
        ) {
            items(conversation) { line ->
                MessageBubble(line)
            }
        }
        Composer(
            input = input,
            onInputChange = { input = it },
            onSend = ::send,
            onListen = ::listen,
            listening = listening,
        )
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun Header(
    speechLanguage: String,
    handsFree: Boolean,
    assistantName: String,
    onToggleLanguage: () -> Unit,
    onToggleHandsFree: () -> Unit,
    onEditName: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Cyan.copy(alpha = 0.12f))
                    .border(1.dp, Cyan.copy(alpha = 0.28f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("J", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Light)
            }
            Spacer(Modifier.width(11.dp))
            Column {
                Text("JARVIS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 2.sp)
                Text("PERSONAL ASSISTANT", color = Muted, fontSize = 8.sp, letterSpacing = 1.4.sp)
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = if (speechLanguage == "hi-IN") "HI" else "EN",
                    color = Cyan,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable(onClick = onToggleLanguage)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Text(
                    text = assistantName,
                    color = Color.White,
                    fontSize = 9.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable(onClick = onEditName)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (handsFree) Cyan.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f))
                    .clickable(onClick = onToggleHandsFree)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(6.dp).clip(CircleShape).background(if (handsFree) Cyan else Muted),
                )
                Spacer(Modifier.width(5.dp))
                Text(if (handsFree) "HANDS-FREE ON" else "HANDS-FREE", color = if (handsFree) Cyan else Muted, fontSize = 8.sp)
            }
        }
    }
}

@Composable
private fun NameDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What should Jarvis call you?") },
        text = {
            BasicTextField(
                value = name,
                onValueChange = { name = it.take(24) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                decorationBox = { innerTextField ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(Panel, RoundedCornerShape(10.dp))
                            .padding(14.dp),
                    ) {
                        if (name.isBlank()) Text("Your name", color = Muted)
                        innerTextField()
                    }
                },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim().ifBlank { "Boss" }) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        containerColor = Panel,
    )
}

@Composable
private fun OrbitalCore(listening: Boolean) {
    val transition = rememberInfiniteTransition(label = "orbital")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rotation",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "pulse",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(206.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(190.dp)) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.minDimension * 0.36f
            drawCircle(Cyan.copy(alpha = 0.04f), radius = radius * 1.4f * pulse, center = center)
            drawCircle(Cyan.copy(alpha = 0.10f), radius = radius * 1.16f, center = center, style = Stroke(1.dp.toPx()))
            drawCircle(Cyan.copy(alpha = 0.25f), radius = radius, center = center, style = Stroke(1.dp.toPx()))
            for (index in 0..2) {
                val angle = Math.toRadians((rotation + index * 120.0))
                val point = Offset(
                    center.x + kotlin.math.cos(angle).toFloat() * radius,
                    center.y + kotlin.math.sin(angle).toFloat() * radius,
                )
                drawCircle(Cyan.copy(alpha = 0.85f), radius = 3.dp.toPx(), center = point)
            }
            drawArc(
                color = Cyan.copy(alpha = if (listening) 0.95f else 0.55f),
                startAngle = rotation,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 1.16f, center.y - radius * 1.16f),
                size = androidx.compose.ui.geometry.Size(radius * 2.32f, radius * 2.32f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Box(
            modifier = Modifier
                .size(98.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF18333B), Color(0xFF0B1720), Midnight),
                    ),
                )
                .border(1.dp, Cyan.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("J", color = Cyan, fontSize = 52.sp, fontWeight = FontWeight.ExtraLight)
        }
    }
}

@Composable
private fun QuickAction(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = Panel,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = title, tint = Cyan, modifier = Modifier.size(19.dp))
            Spacer(Modifier.height(5.dp))
            Text(title, color = Color.White.copy(alpha = 0.88f), fontSize = 10.sp)
        }
    }
}

@Composable
private fun MessageBubble(line: ConversationLine) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (line.fromJarvis) Arrangement.Start else Arrangement.End,
    ) {
        Text(
            text = line.message,
            color = if (line.fromJarvis) Color(0xFFD8E1EA) else Color(0xFF08201D),
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomEnd = if (line.fromJarvis) 14.dp else 4.dp,
                        bottomStart = if (line.fromJarvis) 4.dp else 14.dp,
                    ),
                )
                .background(if (line.fromJarvis) Panel else Cyan)
                .padding(horizontal = 13.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun Composer(
    input: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onListen: () -> Unit,
    listening: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .padding(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = input,
            onValueChange = onInputChange,
            modifier = Modifier
                .weight(1f)
                .padding(start = 11.dp, top = 10.dp, bottom = 10.dp),
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            decorationBox = { innerTextField ->
                Box {
                    if (input.isEmpty()) {
                        Text("Ask Jarvis anything...", color = Muted, fontSize = 13.sp)
                    }
                    innerTextField()
                }
            },
        )
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (listening) Cyan.copy(alpha = 0.22f) else Color.Transparent)
                .clickable(onClick = onListen),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Mic, contentDescription = "Use voice", tint = if (listening) Cyan else Muted, modifier = Modifier.size(19.dp))
        }
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Cyan)
                .clickable(onClick = onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.ArrowUpward, contentDescription = "Send", tint = Midnight, modifier = Modifier.size(19.dp))
        }
    }
}

private fun handleCommand(
    rawCommand: String,
    conversation: MutableList<ConversationLine>,
    onSpeak: (String, String) -> Unit,
    onPerformAction: (AssistantAction) -> String,
    speechLanguage: String,
    assistantName: String,
) {
    val command = rawCommand.trim()
    if (command.isEmpty()) return

    conversation.add(ConversationLine(command, false))
    val parsed = parseAssistantCommand(command)
    val answer = parsed.action?.let(onPerformAction) ?: parsed.reply.orEmpty()
    if (answer.isNotBlank()) {
        val localizedAnswer = commandCompletion(
            localizeAssistantReply(answer, speechLanguage),
            assistantName,
            speechLanguage,
        )
        conversation.add(ConversationLine(localizedAnswer, true))
        onSpeak(localizedAnswer, speechLanguage)
    }
}

internal fun localizeAssistantReply(answer: String, speechLanguage: String): String {
    if (speechLanguage != "hi-IN") return answer
    return when {
        answer.startsWith("The time is ") ->
            "Abhi samay ${answer.removePrefix("The time is ").removeSuffix(".")} hai."
        answer.startsWith("Today is ") ->
            "Aaj ${answer.removePrefix("Today is ").removeSuffix(".")} hai."
        answer.startsWith("The answer is ") ->
            "Jawaab hai ${answer.removePrefix("The answer is ").removeSuffix(".")}."
        answer == "Hello! I'm Jarvis, ready to help." ->
            "Namaste! Main Jarvis hoon. Bataiye, main kya madad kar sakta hoon?"
        answer.startsWith("Opening the dialer") ->
            "Dialer khol raha hoon. Call karne se pehle number jaanch lein."
        answer.startsWith("Opening a message draft") ->
            "Message draft khol raha hoon. Bhejne se pehle message jaanch lein."
        answer.startsWith("Opening your clock app") ->
            "Alarm ya timer set karne ke liye clock app khol raha hoon."
        answer.startsWith("Searching the web for ") ->
            "Web par khoj raha hoon: ${answer.removePrefix("Searching the web for ").removeSuffix(".")}."
        answer.startsWith("Opening directions to ") ->
            "Raasta dikha raha hoon: ${answer.removePrefix("Opening directions to ").removeSuffix(".")}."
        answer.startsWith("Opening ") -> "Khol raha hoon: ${answer.removePrefix("Opening ").removeSuffix(".")}."
        answer.startsWith("I don't have an AI service connected") ->
            "Abhi AI service connect nahi hai, isliye main khule sawaalon ka jawab nahi de sakta. " +
                "Device commands ke liye \"help\" boliye."
        answer.startsWith("Try: time, date") ->
            "Aap time, date, calculation, alarm, timer, call, message, directions, weather, camera, settings " +
                "ya app kholne ke liye keh sakte hain. Call aur message bhejne se pehle aapko confirm karna hoga."
        answer.startsWith("I couldn't find") ->
            "Yeh kaam karne ke liye zaroori app nahi mili."
        else -> answer
    }
}
