package com.thraitha.granthalu.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moksha.music.R
import com.thraitha.granthalu.model.BookChunk
import com.thraitha.granthalu.model.BookReference
import com.thraitha.granthalu.model.BookSummary
import com.thraitha.granthalu.model.BookmarkEntry
import com.thraitha.granthalu.model.ChatMessage
import com.thraitha.granthalu.model.PlaybackState
import com.thraitha.granthalu.model.TocEntry

private const val TELUGU_CHARS_PER_SEC = 12.5f

private fun estimateBookSeconds(totalChars: Int, totalChunks: Int, rate: Float): Int {
    val chars = if (totalChars > 0) totalChars else totalChunks.coerceAtLeast(1) * 900
    return (chars / TELUGU_CHARS_PER_SEC / rate.coerceAtLeast(0.5f)).toInt().coerceAtLeast(10)
}

private fun formatDurationTe(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    return when {
        h > 0 && m > 0 -> "~${h}గం ${m}నిమి"
        h > 0 -> "~${h}గం"
        m > 0 -> "~${m} నిమి"
        else -> "~${s.coerceAtLeast(1)} సె"
    }
}

private fun formatClock(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, sec)
    } else {
        String.format("%d:%02d", m, sec)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    vm: MainViewModel,
    onRequestAudioAndStartVoice: () -> Unit,
    onPickUploadFile: () -> Unit,
    onBackToMusic: (() -> Unit)? = null,
    isDarkTheme: Boolean = true,
    onToggleTheme: (() -> Unit)? = null
) {
    val accents = LocalGranthaluAccents.current
    val tab by vm.currentTab.collectAsState()
    val health by vm.health.collectAsState()
    val banner by vm.bannerMessage.collectAsState()
    val playback by vm.playbackState.collectAsState()
    val runMode by vm.runMode.collectAsState()
    val apiKey by vm.geminiApiKey.collectAsState()
    val sarvamKey by vm.sarvamApiKey.collectAsState()
    val aiProvider by vm.aiProvider.collectAsState()
    val baseUrl by vm.baseUrl.collectAsState()
    val voiceEngine by vm.voiceEngine.collectAsState()
    val geminiVoice by vm.geminiVoice.collectAsState()
    val sarvamVoice by vm.sarvamVoice.collectAsState()
    val sleepSec by vm.sleepRemainingSec.collectAsState()

    var showSettings by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(accents.bgTop, MaterialTheme.colorScheme.background)
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column {
                    TopAppBar(
                        navigationIcon = {
                            if (onBackToMusic != null) {
                                IconButton(
                                    onClick = onBackToMusic,
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(1.dp, accents.border, CircleShape)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back to Moksha Music",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(start = if (onBackToMusic != null) 4.dp else 0.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.app_logo),
                                    contentDescription = "Moksha Music",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, accents.gold.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                )
                                Column {
                                    Text(
                                        text = "త్రైత గ్రంథాలయ AI",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val subtitle = health?.let {
                                        val mode = when {
                                            sarvamKey.isNotBlank() && apiKey.isNotBlank() -> "Sarvam + Gemini సిద్ధం"
                                            sarvamKey.isNotBlank() -> "Sarvam AI సిద్ధం"
                                            it.geminiConfigured -> "Gemini AI సిద్ధం"
                                            else -> "ఆఫ్‌లైన్ శోధన"
                                        }
                                        "${it.booksCount} గ్రంథాలు • $mode"
                                    } ?: "గ్రంథాలు లోడ్ అవుతున్నాయి..."
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accents.green,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        actions = {
                            if (onToggleTheme != null) {
                                IconButton(
                                    onClick = onToggleTheme,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(1.dp, accents.border, CircleShape)
                                ) {
                                    Icon(
                                        if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                        contentDescription = "థీమ్ మార్చు",
                                        tint = accents.gold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            IconButton(
                                onClick = { showSettings = true },
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, accents.border, CircleShape)
                            ) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription = "సెట్టింగ్‌లు",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    )
                    HorizontalDivider(color = accents.border, thickness = 1.dp)
                }
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Transparent)
                        .navigationBarsPadding()
                ) {
                    if (playback.isActive) {
                        StickyAudioBar(
                            state = playback,
                            sleepRemainingSec = sleepSec,
                            onTogglePause = { vm.togglePlayPause() },
                            onPrev = { vm.prevAudioChunk() },
                            onNext = { vm.nextAudioChunk() },
                            onSeekChunk = { vm.seekAudioChunk(it) },
                            onOpenSleep = { showSleepDialog = true },
                            onStop = { vm.stopAudio() },
                            onRateChange = { vm.setSpeechRate(it) }
                        )
                    }
                    MokshaBottomNav(
                        currentTab = tab,
                        onSelectTab = { vm.selectTab(it) }
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (banner != null) {
                    Surface(
                        color = accents.goldSoft,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accents.gold.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = banner.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = accents.gold,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { vm.clearBanner() }, modifier = Modifier.size(24.dp)) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "మూసివేయి",
                                    tint = accents.gold,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                when (tab) {
                    AppTab.ASK -> AskTab(
                        vm = vm,
                        onVoiceClick = {
                            if (vm.isListening.value) vm.stopVoiceInput() else onRequestAudioAndStartVoice()
                        }
                    )
                    AppTab.LIBRARY -> LibraryTab(
                        vm = vm,
                        onUploadClick = onPickUploadFile
                    )
                    AppTab.READER -> ReaderTab(vm = vm)
                }
            }
        }
    }

    if (showSettings) {
        ServerSettingsDialog(
            currentRunMode = runMode,
            currentApiKey = apiKey,
            currentSarvamKey = sarvamKey,
            currentAiProvider = aiProvider,
            currentUrl = baseUrl,
            currentVoiceEngine = voiceEngine,
            currentGeminiVoice = geminiVoice,
            currentSarvamVoice = sarvamVoice,
            appPackageName = vm.appPackageName,
            appSha1 = vm.appSha1Display,
            onDismiss = { showSettings = false },
            onSave = { mode, key, url, engine, voice, sKey, sVoice, aiProv ->
                vm.saveSettings(mode, key, url, engine, voice, sKey, sVoice, aiProv)
                showSettings = false
            }
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showSleepDialog = false },
            title = { Text("🌙 స్లీప్ టైమర్", fontWeight = FontWeight.Bold, color = accents.gold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15 to "15 నిమిషాలు", 30 to "30 నిమిషాలు", 60 to "60 నిమిషాలు", 0 to "టైమర్ ఆపివేయి").forEach { (mins, label) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (mins == 0) accents.danger.copy(alpha = 0.45f) else accents.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.startSleepTimer(mins)
                                    showSleepDialog = false
                                }
                        ) {
                            Text(
                                text = label,
                                color = if (mins == 0) accents.danger else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) {
                    Text("మూసివేయి", color = accents.green, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun MokshaBottomNav(
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val accents = LocalGranthaluAccents.current
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(color = accents.border, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                NavTabItem(
                    label = "ప్రశ్నలు",
                    icon = Icons.Filled.AutoAwesome,
                    selected = currentTab == AppTab.ASK,
                    inactiveColor = accents.tabAsk,
                    onClick = { onSelectTab(AppTab.ASK) },
                    modifier = Modifier.weight(1f)
                )
                NavTabItem(
                    label = "గ్రంథాలు",
                    icon = Icons.AutoMirrored.Filled.LibraryBooks,
                    selected = currentTab == AppTab.LIBRARY,
                    inactiveColor = accents.tabLibrary,
                    onClick = { onSelectTab(AppTab.LIBRARY) },
                    modifier = Modifier.weight(1f)
                )
                NavTabItem(
                    label = "పఠనం",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    selected = currentTab == AppTab.READER,
                    inactiveColor = accents.tabReader,
                    onClick = { onSelectTab(AppTab.READER) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun NavTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    inactiveColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalGranthaluAccents.current
    val tint = if (selected) accents.green else inactiveColor
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accents.greenSoft else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 7.dp, horizontal = 8.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
private fun AskTab(
    vm: MainViewModel,
    onVoiceClick: () -> Unit
) {
    val accents = LocalGranthaluAccents.current
    val messages by vm.messages.collectAsState()
    val input by vm.questionInput.collectAsState()
    val isAsking by vm.isAsking.collectAsState()
    val isListening by vm.isListening.collectAsState()
    val autoSpeak by vm.autoSpeak.collectAsState()
    val wisdom by vm.dailyWisdom.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val topicPills = listOf(
        "ఆత్మ–జీవాత్మ–పరమాత్మ" to "ఆత్మ, జీవాత్మ, పరమాత్మ తేడా ఏమిటి?",
        "కర్మ సిద్ధాంతం" to "కర్మ సిద్ధాంతము గురించి భగవద్గీత ఏమి చెబుతోంది?",
        "మనస్సు–బుద్ధి" to "మనస్సు, బుద్ధి, చిత్తం, అహం గురించి వివరించండి",
        "పునర్జన్మ" to "పునర్జన్మ రహస్యం గురించి త్రైత సిద్ధాంతం ఏమి చెబుతోంది?",
        "ధర్మం–అధర్మం" to "ధర్మం మరియు అధర్మం మధ్య తేడా ఏమిటి?",
        "యజ్ఞములు" to "యజ్ఞములు అనగానేమి? నిజమైన యజ్ఞం ఏది?",
        "భక్తి–మోక్షం" to "భక్తి మరియు మోక్షం పొందే మార్గం ఏమిటి?",
        "ధ్యానం & యోగము" to "ధ్యానం మరియు యోగము గురించి గ్రంథాలు ఏమి చెబుతున్నాయి?"
    )

    val sampleQuestions = listOf(
        "ప్రబోధ పుస్తకం బిగ్గరగా చదివి వినిపించు",
        "బుద్ధి మరియు మనస్సు గురించి ఏ గ్రంథంలో ఉంది?"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accents.surfaceAlt)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "వాయిస్ సమాధానం",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                    checked = autoSpeak,
                    onCheckedChange = { vm.toggleAutoSpeak() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = accents.green
                    )
                )
            }
            TextButton(onClick = { vm.clearChat() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = accents.gold, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text("కొత్తది", color = accents.gold, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
        HorizontalDivider(color = accents.border, thickness = 1.dp)

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (wisdom != null) {
                item {
                    val w = wisdom!!
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accents.goldSoft,
                        border = BorderStroke(1.dp, accents.gold.copy(alpha = 0.38f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("✨ నేటి జ్ఞాన వాక్యం", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = accents.gold)
                                Text(w.bookTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(w.quote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = accents.green,
                                    modifier = Modifier.clickable { vm.speakPlainText(w.quote, "నేటి జ్ఞాన వాక్యం") }
                                ) {
                                    Text("▶ వినండి", color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, accents.border),
                                    modifier = Modifier.clickable { vm.openBookById(w.bookId, w.chunkIndex, false) }
                                ) {
                                    Text("📖 చదవండి", color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, accents.border),
                                    modifier = Modifier.clickable { vm.shareText("నేటి జ్ఞాన వాక్యం", "✨ ${w.bookTitle}:\n\n\"${w.quote}\"") }
                                ) {
                                    Text("📤 షేర్", color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    topicPills.forEach { (label, query) ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accents.goldSoft,
                            border = BorderStroke(1.dp, accents.gold.copy(alpha = 0.35f)),
                            modifier = Modifier.clickable { vm.sendQuestion(query) }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accents.gold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (messages.size <= 1) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sampleQuestions.forEach { sample ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, accents.border),
                                modifier = Modifier.clickable { vm.sendQuestion(sample) }
                            ) {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                ChatBubble(
                    msg = msg,
                    onSpeak = { vm.speakMessage(msg) },
                    onShare = { vm.shareText("త్రైత గ్రంథాలయ AI", msg.text) },
                    onReferenceClick = { vm.openReference(it) }
                )
            }

            if (isAsking) {
                item {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = accents.green
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "99 గ్రంథాలలో వెతుకుతున్నాను...",
                            style = MaterialTheme.typography.bodySmall,
                            color = accents.green
                        )
                    }
                }
            }
        }

        Surface(
            color = accents.surfaceAlt,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                HorizontalDivider(color = accents.border, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onVoiceClick,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isListening) accents.danger else accents.goldSoft)
                            .border(
                                1.dp,
                                if (isListening) accents.danger else accents.gold.copy(alpha = 0.45f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = "తెలుగు వాయిస్",
                            tint = if (isListening) Color.White else accents.gold
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    OutlinedTextField(
                        value = input,
                        onValueChange = { vm.updateQuestionInput(it) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accents.green,
                            unfocusedBorderColor = accents.border,
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background
                        ),
                        placeholder = {
                            Text(
                                if (isListening) "తెలుగులో మాట్లాడండి..." else "తెలుగు లేదా Tanglish (buddi)...",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 13.sp
                            )
                        },
                        maxLines = 3
                    )

                    Spacer(Modifier.width(8.dp))

                    IconButton(
                        onClick = { vm.sendQuestion() },
                        enabled = input.isNotBlank() && !isAsking,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (input.isNotBlank() && !isAsking) accents.green
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "పంపు",
                            tint = if (input.isNotBlank() && !isAsking) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    msg: ChatMessage,
    onSpeak: () -> Unit,
    onShare: () -> Unit,
    onReferenceClick: (BookReference) -> Unit
) {
    val accents = LocalGranthaluAccents.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(
                    if (msg.isUser) RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
                    else RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
                )
                .background(
                    if (msg.isUser) {
                        Brush.linearGradient(listOf(accents.green, MaterialTheme.colorScheme.primary))
                    } else {
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.surfaceVariant
                            )
                        )
                    }
                )
                .border(
                    width = if (msg.isUser) 0.dp else 1.dp,
                    color = if (msg.isUser) Color.Transparent else accents.border,
                    shape = if (msg.isUser) RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
                    else RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
                )
                .padding(13.dp)
        ) {
            Column {
                Text(
                    text = msg.text,
                    color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (msg.isUser) FontWeight.SemiBold else FontWeight.Normal,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 23.sp
                )
                if (!msg.isUser) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accents.greenSoft,
                            border = BorderStroke(1.dp, accents.green.copy(alpha = 0.45f)),
                            modifier = Modifier.clickable { onSpeak() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = accents.green,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "వినండి",
                                    color = accents.green,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, accents.border),
                            modifier = Modifier.clickable { onShare() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Share,
                                    contentDescription = "షేర్",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "షేర్",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (msg.references.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "గ్రంథ రిఫరెన్సులు (${msg.references.size}):",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accents.gold
            )
            Spacer(Modifier.height(4.dp))
            msg.references.forEach { ref ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accents.surfaceAlt,
                    border = BorderStroke(1.dp, accents.border),
                    modifier = Modifier
                        .fillMaxWidth(0.96f)
                        .padding(vertical = 3.dp)
                        .clickable { onReferenceClick(ref) }
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(86.dp)
                                .background(accents.gold)
                        )
                        Column(modifier = Modifier.padding(10.dp).weight(1f)) {
                            val bookPrefix = ref.bookNumber?.let { "$it) " } ?: ""
                            val loc = listOfNotNull(
                                ref.heading.takeIf { it.isNotBlank() },
                                ref.pageLabel.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            Text(
                                text = "$bookPrefix${ref.bookTitle}",
                                style = MaterialTheme.typography.labelLarge,
                                color = accents.green,
                                fontWeight = FontWeight.Bold
                            )
                            if (loc.isNotBlank()) {
                                Text(
                                    text = loc,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accents.gold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = ref.excerpt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 19.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryTab(
    vm: MainViewModel,
    onUploadClick: () -> Unit
) {
    val accents = LocalGranthaluAccents.current
    val books by vm.books.collectAsState()
    val bookmarks by vm.bookmarks.collectAsState()
    val lastRead by vm.lastRead.collectAsState()
    val activeBook by vm.activeBook.collectAsState()
    val query by vm.libraryQuery.collectAsState()
    val isUploading by vm.isUploading.collectAsState()
    val playback by vm.playbackState.collectAsState()
    var showBookmarksOnly by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.searchLibrary(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accents.green,
                    unfocusedBorderColor = accents.border,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = accents.green) },
                placeholder = { Text("పుస్తకం పేరు వెతకండి...") },
                singleLine = true
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (!showBookmarksOnly) accents.greenSoft else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (!showBookmarksOnly) accents.green else accents.border),
                    modifier = Modifier.weight(1f).clickable { showBookmarksOnly = false }
                ) {
                    Text(
                        text = "📚 అన్నీ (${books.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (!showBookmarksOnly) accents.green else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (showBookmarksOnly) accents.goldSoft else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (showBookmarksOnly) accents.gold else accents.border),
                    modifier = Modifier.weight(1f).clickable { showBookmarksOnly = true }
                ) {
                    Text(
                        text = "⭐ బుక్‌మార్క్‌లు (${bookmarks.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (showBookmarksOnly) accents.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp)
                    )
                }
            }

            if (isUploading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = accents.green
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!showBookmarksOnly && lastRead != null) {
                    item {
                        val lr = lastRead!!
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = accents.greenSoft,
                            border = BorderStroke(1.dp, accents.green.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { vm.openBookById(lr.bookId, lr.chunkIndex, false) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("📖 చివరిగా చదివిన చోటు", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accents.green)
                                    Text(lr.bookTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("భాగం ${lr.chunkIndex + 1} / ${lr.totalChunks}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("కొనసాగించు →", color = accents.green, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }

                if (showBookmarksOnly) {
                    if (bookmarks.isEmpty()) {
                        item {
                            Text(
                                "ఇంకా బుక్‌మార్క్‌లు ఏవీ సేవ్ చేయలేదు. పుస్తక పఠనంలో ⭐ నొక్కండి.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        items(bookmarks, key = { "${it.bookId}_${it.chunkIndex}" }) { bm ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, accents.gold.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.openBookById(bm.bookId, bm.chunkIndex, false) }
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "${bm.bookTitle} • భాగం ${bm.chunkIndex + 1}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = accents.green,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        bm.excerpt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(books, key = { it.id }) { book ->
                        BookCard(
                            book = book,
                            speechRate = playback.speechRate,
                            isSelected = activeBook?.id == book.id,
                            onRead = { vm.openBook(book, startChunk = 0, autoPlay = false) },
                            onListen = { vm.openBook(book, startChunk = 0, autoPlay = true) }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onUploadClick,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            containerColor = accents.green,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = "PDF అప్‌లోడ్")
                Spacer(Modifier.width(6.dp))
                Text("PDF / TXT", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BookCard(
    book: BookSummary,
    speechRate: Float,
    isSelected: Boolean,
    onRead: () -> Unit,
    onListen: () -> Unit
) {
    val accents = LocalGranthaluAccents.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accents.greenSoft else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accents.green else accents.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onRead() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val prefix = book.bookNumber?.let { "$it) " } ?: ""
                Text(
                    text = "$prefix${book.titleTe}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                val est = formatDurationTe(estimateBookSeconds(book.totalChars, book.totalChunks, speechRate))
                Text(
                    text = "${book.totalChunks} భాగాలు • $est",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onListen,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accents.greenSoft)
                    .border(1.dp, accents.green.copy(alpha = 0.45f), CircleShape)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "బిగ్గరగా చదువు",
                    tint = accents.green,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun ReaderTab(vm: MainViewModel) {
    val accents = LocalGranthaluAccents.current
    val activeBook by vm.activeBook.collectAsState()
    val chunks by vm.readerChunks.collectAsState()
    val toc by vm.readerToc.collectAsState()
    val highlighted by vm.highlightedChunkIndex.collectAsState()
    val isLoading by vm.isLoadingReader.collectAsState()
    val fontSp by vm.readerFontSp.collectAsState()
    val playback by vm.playbackState.collectAsState()

    var showToc by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val book = activeBook
    if (book == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(
                    "చదవడానికి లేదా వినడానికి 'గ్రంథాలు' నుండి ఒక పుస్తకాన్ని ఎంచుకోండి.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { vm.selectTab(AppTab.LIBRARY) },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accents.green, contentColor = Color.Black)
                ) {
                    Text("గ్రంథాలయం తెరువు", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    val focusIdx = if (playback.isBookMode && playback.bookId == book.id) {
        playback.currentChunkIndex
    } else {
        highlighted
    }

    LaunchedEffect(focusIdx, chunks.size) {
        if (focusIdx != null) {
            val pos = chunks.indexOfFirst { it.chunkIndex == focusIdx }
            if (pos >= 0) {
                listState.animateScrollToItem(pos)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = accents.surfaceAlt, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = book.titleTe,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val est = formatDurationTe(estimateBookSeconds(book.totalChars, book.totalChunks, playback.speechRate))
                        Text(
                            text = "మొత్తం ${book.totalChunks} భాగాలు • వినడానికి $est",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SmallToolPill(text = "A-", onClick = { vm.adjustFontSize(-2) })
                    SmallToolPill(text = "A+", onClick = { vm.adjustFontSize(2) })
                    if (toc.isNotEmpty()) {
                        IconButton(
                            onClick = { showToc = true },
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, accents.border, RoundedCornerShape(10.dp))
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.List,
                                contentDescription = "సూచిక",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val startIdx = focusIdx ?: chunks.firstOrNull()?.chunkIndex ?: 0
                            vm.playFromChunk(startIdx)
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accents.green, contentColor = MaterialTheme.colorScheme.onPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("వినండి", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider(color = accents.border, thickness = 1.dp)
            }
        }

        if (isLoading && chunks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = accents.green)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(chunks, key = { it.chunkIndex }) { chunk ->
                    val isCurrent = chunk.chunkIndex == focusIdx
                    val isBm = vm.bookmarks.collectAsState().value.any { it.bookId == book.id && it.chunkIndex == chunk.chunkIndex }
                    ChunkCard(
                        chunk = chunk,
                        fontSp = fontSp,
                        isHighlighted = isCurrent,
                        isBookmarked = isBm,
                        onToggleBookmark = { vm.toggleBookmark(book, chunk) },
                        onShare = {
                            vm.shareText(
                                book.titleTe,
                                "📖 ${book.titleTe} (భాగం ${chunk.chunkIndex + 1})\n\n${chunk.content.take(500)}"
                            )
                        },
                        onPlayFromHere = { vm.playFromChunk(chunk.chunkIndex) }
                    )
                }
                val lastIdx = chunks.lastOrNull()?.chunkIndex ?: -1
                if (lastIdx + 1 < book.totalChunks) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            OutlinedButton(
                                onClick = { vm.loadMoreChunksAfter() },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, accents.green)
                            ) {
                                Text(
                                    if (isLoading) "లోడ్ అవుతోంది..." else "తర్వాతి భాగాలు లోడ్ చేయి",
                                    color = accents.green,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showToc) {
        TocDialog(
            toc = toc,
            onDismiss = { showToc = false },
            onSelect = { entry ->
                showToc = false
                vm.loadChunksFrom(entry.startChunk)
            }
        )
    }
}

@Composable
private fun SmallToolPill(text: String, onClick: () -> Unit) {
    val accents = LocalGranthaluAccents.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, accents.border),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun ChunkCard(
    chunk: BookChunk,
    fontSp: Int,
    isHighlighted: Boolean,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onShare: () -> Unit,
    onPlayFromHere: () -> Unit
) {
    val accents = LocalGranthaluAccents.current
    val bgBrush = if (isHighlighted) {
        Brush.linearGradient(listOf(accents.goldSoft, accents.greenSoft))
    } else {
        Brush.linearGradient(listOf(accents.surfaceAlt, accents.surfaceAlt))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgBrush)
            .border(
                width = if (isHighlighted) 1.5.dp else 1.dp,
                color = if (isHighlighted) accents.gold else accents.border,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val label = listOfNotNull(
                    "భాగం ${chunk.chunkIndex + 1}",
                    chunk.heading.takeIf { it.isNotBlank() },
                    chunk.pageLabel.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = accents.gold,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onToggleBookmark, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "బుక్‌మార్క్",
                            tint = if (isBookmarked) accents.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "షేర్",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accents.greenSoft,
                        border = BorderStroke(1.dp, accents.green.copy(alpha = 0.4f)),
                        modifier = Modifier.clickable { onPlayFromHere() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "ఇక్కడి నుండి చదువు",
                                tint = accents.green,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                "ఇక్కడి నుండి",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = accents.green
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = chunk.content,
                fontSize = fontSp.sp,
                lineHeight = (fontSp + 12).sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun AnimatedEqBars(isPlaying: Boolean, color: Color) {
    val infinite = rememberInfiniteTransition(label = "eq")
    val h1 by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val h2 by infinite.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val h3 by infinite.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(380, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b3"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(14.dp)
    ) {
        listOf(h1, h2, h3).forEach { frac ->
            val targetFrac = if (isPlaying) frac else 0.25f
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((14f * targetFrac).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun StickyAudioBar(
    state: PlaybackState,
    sleepRemainingSec: Int,
    onTogglePause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeekChunk: (Int) -> Unit,
    onOpenSleep: () -> Unit,
    onStop: () -> Unit,
    onRateChange: (Float) -> Unit
) {
    val accents = LocalGranthaluAccents.current
    val totalSec = estimateBookSeconds(state.bookTotalChars, state.totalChunks, state.speechRate)
    val baseFrac = if (state.isBookMode && state.totalChunks > 0) {
        (state.currentChunkIndex.toFloat() / state.totalChunks.toFloat()).coerceIn(0f, 1f)
    } else 0f
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableStateOf(baseFrac) }
    val shownFrac = if (dragging) dragFrac else baseFrac
    val curSec = (shownFrac * totalSec).toInt()
    val previewChunk = if (state.totalChunks > 0) {
        (shownFrac * state.totalChunks).toInt().coerceIn(0, state.totalChunks - 1)
    } else 0

    Surface(
        color = accents.playerBg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accents.green.copy(alpha = 0.45f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (state.isBookMode && state.totalChunks > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatClock(curSec),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = shownFrac,
                        onValueChange = { f ->
                            dragging = true
                            dragFrac = f
                        },
                        onValueChangeFinished = {
                            dragging = false
                            val target = (dragFrac * state.totalChunks).toInt().coerceIn(0, state.totalChunks - 1)
                            onSeekChunk(target)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = accents.green,
                            activeTrackColor = accents.green,
                            inactiveTrackColor = accents.border
                        ),
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                    Text(
                        text = formatClock(totalSec),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.app_logo),
                    contentDescription = "Moksha Audio",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, accents.gold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        AnimatedEqBars(isPlaying = state.isPlaying, color = accents.green)
                        Text(
                            text = state.bookTitle.ifBlank { "తెలుగు ఆడియో" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val info = when {
                        dragging -> "${formatClock(curSec)} • భాగం ${previewChunk + 1} / ${state.totalChunks} కు వెళ్ళండి"
                        state.statusNote.isNotBlank() -> state.statusNote
                        state.isBookMode -> "భాగం ${state.currentChunkIndex + 1} / ${state.totalChunks} • మొత్తం ${formatDurationTe(totalSec)}"
                        else -> "AI సమాధానం వినిపిస్తోంది"
                    }
                    Text(
                        text = info,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.statusNote.isNotBlank() && !dragging) accents.gold else accents.green,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.isBookMode) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (sleepRemainingSec > 0) accents.goldSoft else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (sleepRemainingSec > 0) accents.gold else accents.border),
                        modifier = Modifier.clickable { onOpenSleep() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Bedtime,
                                contentDescription = "స్లీప్ టైమర్",
                                tint = if (sleepRemainingSec > 0) accents.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            if (sleepRemainingSec > 0) {
                                Spacer(Modifier.width(3.dp))
                                Text(formatClock(sleepRemainingSec), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accents.gold)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.isBookMode) {
                    IconButton(
                        onClick = onPrev,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, accents.border, CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "మునుపటి",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                }

                IconButton(
                    onClick = onTogglePause,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (state.isPlaying) accents.green else accents.danger)
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "పాజ్" else "ప్లే",
                        tint = if (state.isPlaying) MaterialTheme.colorScheme.onPrimary else Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                if (state.isBookMode) {
                    Spacer(Modifier.width(16.dp))
                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, accents.border, CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = "తర్వాతి",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.width(16.dp))
                IconButton(
                    onClick = onStop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, accents.danger.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        Icons.Filled.Stop,
                        contentDescription = "ఆపు",
                        tint = accents.danger,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (state.isBookMode) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    listOf(0.85f, 1.0f, 1.25f, 1.5f).forEach { rate ->
                        val active = kotlin.math.abs(state.speechRate - rate) < 0.05f
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) accents.green else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) accents.green else accents.border),
                            modifier = Modifier.clickable { onRateChange(rate) }
                        ) {
                            Text(
                                text = "${rate}x",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TocDialog(
    toc: List<TocEntry>,
    onDismiss: () -> Unit,
    onSelect: (TocEntry) -> Unit
) {
    val accents = LocalGranthaluAccents.current
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text("విషయ సూచిక", fontWeight = FontWeight.Bold, color = accents.gold) },
        text = {
            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(toc) { item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, accents.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item) }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text(
                                text = item.heading.ifBlank { "భాగం ${item.startChunk + 1}" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "భాగం ${item.startChunk + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accents.green
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("మూసివేయి", color = accents.green, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerSettingsDialog(
    currentRunMode: String,
    currentApiKey: String,
    currentSarvamKey: String,
    currentAiProvider: String,
    currentUrl: String,
    currentVoiceEngine: String,
    currentGeminiVoice: String,
    currentSarvamVoice: String,
    appPackageName: String,
    appSha1: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String) -> Unit
) {
    val accents = LocalGranthaluAccents.current
    val clipboard = LocalClipboardManager.current
    var draftKey by remember { mutableStateOf(currentApiKey) }
    var draftSarvamKey by remember { mutableStateOf(currentSarvamKey) }
    var draftAiProv by remember { mutableStateOf(currentAiProvider) }
    var draftEngine by remember { mutableStateOf(currentVoiceEngine) }
    var draftVoice by remember { mutableStateOf(currentGeminiVoice) }
    var draftSarvamVoice by remember { mutableStateOf(currentSarvamVoice) }
    var shaCopied by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }

    val sarvamVoices = listOf(
        "tarun_te_narration" to "Tarun • తెలుగు కథన (పురుష)",
        "kavitha_te_narration" to "Kavitha • తెలుగు కథన (మహిళ)",
        "kavitha_te_conversation" to "Kavitha • సహజ సంభాషణ",
        "pooja_te_conversation" to "Pooja • మృదు సంభాషణ"
    )
    val geminiVoices = listOf(
        "Kore" to "Kore • ప్రశాంత మహిళ",
        "Aoede" to "Aoede • మృదు మహిళ",
        "Puck" to "Puck • స్పష్ట పురుష",
        "Charon" to "Charon • గంభీర పురుష",
        "Zephyr" to "Zephyr • సహజ స్వరం"
    )
    val aiProviders = listOf(
        "auto" to "⚡ Auto (Sarvam వేగం)",
        "sarvam" to "🇮🇳 Sarvam 105B",
        "gemini" to "✨ Gemini AI"
    )

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        onDismissRequest = onDismiss,
        title = {
            Text(
                "⚙ API Keys & వాయిస్ సెట్టింగ్‌లు",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Text(
                    "🇮🇳 Sarvam AI API Key (అసలు తెలుగు AI & వాయిస్):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accents.gold
                )
                OutlinedTextField(
                    value = draftSarvamKey,
                    onValueChange = { draftSarvamKey = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accents.green,
                        unfocusedBorderColor = accents.border,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background
                    ),
                    placeholder = { Text("sk_...") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "✨ Gemini API Key (బ్యాకప్ AI & స్టూడియో వాయిస్):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accents.gold
                )
                OutlinedTextField(
                    value = draftKey,
                    onValueChange = { draftKey = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accents.green,
                        unfocusedBorderColor = accents.border,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background
                    ),
                    placeholder = { Text("AIza... లేదా AQ....") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "AI సమాధాన ఇంజిన్ (Q&A):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accents.gold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    aiProviders.forEach { (id, label) ->
                        val active = draftAiProv == id
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) accents.green else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) accents.green else accents.border),
                            modifier = Modifier.clickable { draftAiProv = id }
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Text(
                    "తెలుగు వాయిస్ ఇంజిన్ ఎంచుకోండి:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accents.gold
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceOptionCard(
                        title = "🇮🇳 Sarvam AI (Bulbul v4)",
                        subtitle = "అసలు తెలుగు కథన స్వరం • అత్యంత వేగవంతం (~1.2s)",
                        selected = draftEngine == "sarvam",
                        onClick = { draftEngine = "sarvam" }
                    )
                    VoiceOptionCard(
                        title = "✨ Gemini AI తెలుగు వాయిస్",
                        subtitle = "Gemini Neural TTS (సహజ స్టూడియో స్వరం)",
                        selected = draftEngine == "server",
                        onClick = { draftEngine = "server" }
                    )
                    VoiceOptionCard(
                        title = "📱 ఫోన్ వాయిస్ (TTS)",
                        subtitle = "పరికరం Offline Text-to-Speech",
                        selected = draftEngine == "device",
                        onClick = { draftEngine = "device" }
                    )
                }

                if (draftEngine == "sarvam") {
                    Text("Sarvam తెలుగు స్వరం:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = accents.gold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sarvamVoices.forEach { (id, label) ->
                            val active = draftSarvamVoice == id
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) accents.green else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (active) accents.green else accents.border),
                                modifier = Modifier.clickable { draftSarvamVoice = id }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                } else if (draftEngine == "server") {
                    Text("Gemini AI తెలుగు స్వరం:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = accents.gold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        geminiVoices.forEach { (id, label) ->
                            val active = draftVoice == id
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) accents.green else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (active) accents.green else accents.border),
                                modifier = Modifier.clickable { draftVoice = id }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, accents.gold.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Google Cloud Android App Restriction:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accents.gold
                        )
                        Text("Package: $appPackageName", style = MaterialTheme.typography.bodySmall)
                        Text("SHA-1: $appSha1", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(appSha1))
                                    shaCopied = true
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) {
                                Text(
                                    if (shaCopied) "SHA-1 కాపీ అయింది ✓" else "SHA-1 కాపీ చేయి",
                                    color = accents.green,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(
                                onClick = { showGuide = !showGuide },
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) {
                                Text(
                                    if (showGuide) "గైడ్ మూసివేయి ▲" else "📖 సెటప్ గైడ్ ▼",
                                    color = accents.gold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (showGuide) {
                            Text(
                                "1) Sarvam AI: dashboard.sarvam.ai లో API Key పొంది పై బాక్స్‌లో పేస్ట్ చేయండి (వేగవంతమైన తెలుగు Q&A + వాయిస్).\n" +
                                    "2) Gemini AI: aistudio.google.com/apikey లో Key పొంది పేస్ట్ చేసి, Google Cloud లో పై Package + SHA-1 Restriction పెట్టవచ్చు.\n" +
                                    "3) వాయిస్ ఇంజిన్ ఎంచుకొని 'సేవ్ చేయి ✓' నొక్కండి.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave("standalone", draftKey, currentUrl, draftEngine, draftVoice, draftSarvamKey, draftSarvamVoice, draftAiProv)
                },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accents.green, contentColor = MaterialTheme.colorScheme.onPrimary)
            ) {
                Text("సేవ్ చేయి ✓", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("రద్దు", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun VoiceOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accents = LocalGranthaluAccents.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accents.greenSoft else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accents.green else accents.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) accents.green else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
