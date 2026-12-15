package com.thraitha.granthalu.tts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.moksha.music.MainActivity
import com.thraitha.granthalu.data.ApiClient
import com.thraitha.granthalu.data.GeminiDirectClient
import com.thraitha.granthalu.data.LocalLibraryDb
import com.thraitha.granthalu.data.SarvamClient
import com.thraitha.granthalu.model.BookChunk
import com.thraitha.granthalu.model.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

object PlaybackBus {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    internal fun update(transform: (PlaybackState) -> PlaybackState) {
        _state.value = transform(_state.value)
    }
}

class ReadAloudService : Service(), TextToSpeech.OnInitListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingDeviceAction: (() -> Unit)? = null

    private var mediaPlayer: MediaPlayer? = null
    private val audioFileCache = linkedMapOf<String, Deferred<File>>()

    private val apiClient = ApiClient()
    private lateinit var localDb: LocalLibraryDb
    private lateinit var geminiDirect: GeminiDirectClient
    private val sarvamClient = SarvamClient()

    private val loadedChunks = mutableMapOf<Int, BookChunk>()
    private var fetchJob: Job? = null
    private var playJob: Job? = null

    private var runMode: String = "standalone"
    private var apiKey: String = ""
    private var sarvamKey: String = ""
    private var voiceEngine: String = "sarvam"
    private var voiceName: String = "tarun_te_narration"
    private var isBookMode = false
    private var activeBookId: Int? = null
    private var activeBookTitle: String = ""
    private var activeBookTotalChars: Int = 0
    private var activeTotalChunks: Int = 0
    private var currentChunkIdx: Int = 0
    private var speechRate: Float = 1.0f

    private var sentenceQueue: List<String> = emptyList()
    private var sentenceCursor: Int = 0
    private var sessionId: Long = 0L

    override fun onCreate() {
        super.onCreate()
        localDb = LocalLibraryDb(applicationContext)
        geminiDirect = GeminiDirectClient(applicationContext)
        createNotificationChannel()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("te", "IN"))
            ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            if (!ttsReady) {
                tts?.language = Locale.getDefault()
                ttsReady = true
            }
            tts?.setSpeechRate(speechRate)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onError(utteranceId: String?) {
                    handleUtteranceFinished()
                }

                override fun onDone(utteranceId: String?) {
                    handleUtteranceFinished()
                }
            })
            pendingDeviceAction?.invoke()
            pendingDeviceAction = null
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY

        when (action) {
            ACTION_SPEAK_REPLY -> {
                runMode = intent.getStringExtra(EXTRA_RUN_MODE) ?: runMode
                apiKey = intent.getStringExtra(EXTRA_API_KEY) ?: apiKey
                sarvamKey = intent.getStringExtra(EXTRA_SARVAM_KEY) ?: sarvamKey
                apiClient.baseUrl = intent.getStringExtra(EXTRA_BASE_URL) ?: apiClient.baseUrl
                voiceEngine = intent.getStringExtra(EXTRA_VOICE_ENGINE) ?: voiceEngine
                voiceName = intent.getStringExtra(EXTRA_VOICE_NAME) ?: voiceName
                val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "AI సమాధానం"

                ensureForeground(title)
                stopActiveOutputOnly()
                sessionId++
                isBookMode = false
                activeBookId = null
                activeBookTitle = title
                currentChunkIdx = 0
                activeTotalChunks = 1
                sentenceQueue = splitIntoSentences(text)
                sentenceCursor = 0

                PlaybackBus.update {
                    it.copy(
                        isActive = true,
                        isPlaying = true,
                        isBookMode = false,
                        bookId = null,
                        bookTitle = title,
                        currentChunkIndex = 0,
                        totalChunks = 1,
                        statusNote = ""
                    )
                }
                speakCurrentSentence(sessionId)
            }

            ACTION_PLAY_BOOK -> {
                runMode = intent.getStringExtra(EXTRA_RUN_MODE) ?: runMode
                apiKey = intent.getStringExtra(EXTRA_API_KEY) ?: apiKey
                sarvamKey = intent.getStringExtra(EXTRA_SARVAM_KEY) ?: sarvamKey
                apiClient.baseUrl = intent.getStringExtra(EXTRA_BASE_URL) ?: "http://10.0.2.2:8000"
                val bookId = intent.getIntExtra(EXTRA_BOOK_ID, -1)
                val bookTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val startChunk = intent.getIntExtra(EXTRA_START_CHUNK, 0)
                val totalChunks = intent.getIntExtra(EXTRA_TOTAL_CHUNKS, 0)
                val totalChars = intent.getIntExtra(EXTRA_TOTAL_CHARS, 0)
                val rate = intent.getFloatExtra(EXTRA_RATE, speechRate)
                voiceEngine = intent.getStringExtra(EXTRA_VOICE_ENGINE) ?: voiceEngine
                voiceName = intent.getStringExtra(EXTRA_VOICE_NAME) ?: voiceName
                if (bookId <= 0) return START_NOT_STICKY

                speechRate = rate
                ensureForeground(bookTitle)
                stopActiveOutputOnly()
                sessionId++
                tts?.setSpeechRate(speechRate)
                isBookMode = true
                if (activeBookId != bookId) {
                    loadedChunks.clear()
                }
                activeBookId = bookId
                activeBookTitle = bookTitle
                activeTotalChunks = totalChunks
                activeBookTotalChars = totalChars
                currentChunkIdx = startChunk.coerceAtLeast(0)

                PlaybackBus.update {
                    it.copy(
                        isActive = true,
                        isPlaying = true,
                        isBookMode = true,
                        bookId = bookId,
                        bookTitle = bookTitle,
                        bookTotalChars = totalChars,
                        currentChunkIndex = currentChunkIdx,
                        totalChunks = totalChunks,
                        speechRate = speechRate,
                        statusNote = ""
                    )
                }
                loadAndSpeakChunk(sessionId, currentChunkIdx)
            }

            ACTION_SEEK_CHUNK -> {
                if (isBookMode && activeTotalChunks > 0) {
                    val target = intent.getIntExtra(EXTRA_START_CHUNK, 0).coerceIn(0, activeTotalChunks - 1)
                    stopActiveOutputOnly()
                    sessionId++
                    currentChunkIdx = target
                    PlaybackBus.update { it.copy(isPlaying = true, currentChunkIndex = currentChunkIdx) }
                    loadAndSpeakChunk(sessionId, currentChunkIdx)
                }
            }

            ACTION_TOGGLE_PAUSE -> {
                val st = PlaybackBus.state.value
                if (!st.isActive) return START_NOT_STICKY
                if (st.isPlaying) {
                    PlaybackBus.update { it.copy(isPlaying = false) }
                    updateNotification(activeBookTitle, paused = true)
                    val mp = mediaPlayer
                    if (canUseNeuralAudio() && mp != null && mp.isPlaying) {
                        runCatching { mp.pause() }
                    } else {
                        sessionId++
                        stopActiveOutputOnly()
                    }
                } else {
                    PlaybackBus.update { it.copy(isPlaying = true) }
                    updateNotification(activeBookTitle, paused = false)
                    val mp = mediaPlayer
                    if (canUseNeuralAudio() && mp != null) {
                        runCatching {
                            applyPlaybackRate(mp, speechRate)
                            mp.start()
                        }.onFailure {
                            sessionId++
                            speakCurrentSentence(sessionId)
                        }
                    } else {
                        sessionId++
                        if (sentenceCursor < sentenceQueue.size) {
                            speakCurrentSentence(sessionId)
                        } else if (isBookMode) {
                            loadAndSpeakChunk(sessionId, currentChunkIdx)
                        }
                    }
                }
            }

            ACTION_NEXT_CHUNK -> {
                if (isBookMode && currentChunkIdx + 1 < activeTotalChunks) {
                    stopActiveOutputOnly()
                    sessionId++
                    currentChunkIdx += 1
                    PlaybackBus.update { it.copy(isPlaying = true, currentChunkIndex = currentChunkIdx) }
                    loadAndSpeakChunk(sessionId, currentChunkIdx)
                }
            }

            ACTION_PREV_CHUNK -> {
                if (isBookMode && currentChunkIdx > 0) {
                    stopActiveOutputOnly()
                    sessionId++
                    currentChunkIdx -= 1
                    PlaybackBus.update { it.copy(isPlaying = true, currentChunkIndex = currentChunkIdx) }
                    loadAndSpeakChunk(sessionId, currentChunkIdx)
                }
            }

            ACTION_SET_RATE -> {
                speechRate = intent.getFloatExtra(EXTRA_RATE, 1.0f).coerceIn(0.6f, 2.0f)
                tts?.setSpeechRate(speechRate)
                PlaybackBus.update { it.copy(speechRate = speechRate) }
                val mp = mediaPlayer
                if (canUseNeuralAudio() && mp != null && PlaybackBus.state.value.isPlaying) {
                    runCatching { applyPlaybackRate(mp, speechRate) }
                } else if (PlaybackBus.state.value.isPlaying && sentenceCursor < sentenceQueue.size) {
                    tts?.stop()
                    sessionId++
                    speakCurrentSentence(sessionId)
                }
            }

            ACTION_STOP -> {
                stopPlayback()
            }
        }
        return START_NOT_STICKY
    }

    private fun applyPlaybackRate(mp: MediaPlayer, rate: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val params = runCatching { mp.playbackParams }.getOrElse { PlaybackParams() }
            params.speed = rate
            mp.playbackParams = params
        }
    }

    private fun fetchChunksForPlayback(bookId: Int, offset: Int, limit: Int): Pair<Int, List<BookChunk>> {
        return if (runMode == "standalone") {
            localDb.fetchBookChunks(bookId, offset, limit)
        } else {
            apiClient.fetchBookChunks(bookId, offset, limit)
        }
    }

    private fun loadAndSpeakChunk(sid: Long, chunkIndex: Int) {
        val bid = activeBookId ?: return
        val cached = loadedChunks[chunkIndex]
        if (cached != null) {
            if (sid != sessionId) return
            PlaybackBus.update {
                it.copy(isPlaying = true, currentChunkIndex = chunkIndex, totalChunks = activeTotalChunks)
            }
            updateNotification("$activeBookTitle • భాగం ${chunkIndex + 1}", paused = false)
            sentenceQueue = splitIntoSentences(cached.content)
            sentenceCursor = 0
            speakCurrentSentence(sid)
            prefetchIfNeeded(bid, chunkIndex)
            return
        }

        fetchJob?.cancel()
        fetchJob = serviceScope.launch {
            try {
                val (total, chunks) = fetchChunksForPlayback(bid, offset = chunkIndex, limit = 20)
                if (sid != sessionId) return@launch
                activeTotalChunks = total
                chunks.forEach { loadedChunks[it.chunkIndex] = it }
                val target = loadedChunks[chunkIndex]
                if (target == null) {
                    stopPlayback()
                } else {
                    PlaybackBus.update {
                        it.copy(
                            isPlaying = true,
                            currentChunkIndex = chunkIndex,
                            totalChunks = total
                        )
                    }
                    updateNotification("$activeBookTitle • భాగం ${chunkIndex + 1}", paused = false)
                    sentenceQueue = splitIntoSentences(target.content)
                    sentenceCursor = 0
                    speakCurrentSentence(sid)
                }
            } catch (e: Exception) {
                PlaybackBus.update {
                    it.copy(isPlaying = false, statusNote = "ఆడియో లోడ్ కాలేదు: ${e.message}")
                }
            }
        }
    }

    private fun prefetchIfNeeded(bookId: Int, currentIdx: Int) {
        val needNextFetch = currentIdx + 1 < activeTotalChunks && !loadedChunks.containsKey(currentIdx + 1)
        if (needNextFetch) {
            serviceScope.launch {
                runCatching {
                    val (total, chunks) = fetchChunksForPlayback(bookId, offset = currentIdx + 1, limit = 20)
                    activeTotalChunks = total
                    chunks.forEach { loadedChunks[it.chunkIndex] = it }
                    prefetchAudioClipForNextChunk(currentIdx)
                }
            }
        } else {
            prefetchAudioClipForNextChunk(currentIdx)
        }
    }

    private fun prefetchAudioClipForNextChunk(currentIdx: Int) {
        if (!canUseNeuralAudio()) return
        val nextChunk = loadedChunks[currentIdx + 1] ?: return
        val nextClips = splitIntoSentences(nextChunk.content)
        if (nextClips.isNotEmpty()) {
            getOrFetchAudioFile(nextClips.first())
        }
    }

    private fun canUseNeuralAudio(): Boolean {
        return when (voiceEngine) {
            "sarvam" -> sarvamKey.isNotBlank() || apiKey.isNotBlank() || runMode != "standalone"
            "server" -> apiKey.isNotBlank() || runMode != "standalone"
            else -> false
        }
    }

    private fun getOrFetchAudioFile(sentence: String): Deferred<File> {
        val key = "$runMode::$voiceEngine::$voiceName::$sentence"
        synchronized(audioFileCache) {
            audioFileCache[key]?.let { return it }
            val deferred = serviceScope.async {
                val (bytes, ext) = when {
                    voiceEngine == "sarvam" && sarvamKey.isNotBlank() ->
                        sarvamClient.synthesizeTeluguSpeech(sentence, voiceName, sarvamKey)
                    runMode == "standalone" && apiKey.isNotBlank() ->
                        geminiDirect.synthesizeTeluguSpeech(sentence, voiceName, apiKey)
                    runMode != "standalone" ->
                        apiClient.synthesizeSpeech(sentence, voiceName)
                    else -> throw IllegalStateException("No API key for neural voice")
                }
                val outFile = File(cacheDir, "tts_${key.hashCode()}_${System.nanoTime()}.$ext")
                outFile.writeBytes(bytes)
                outFile
            }
            if (audioFileCache.size >= 14) {
                val oldestKey = audioFileCache.keys.first()
                val oldDeferred = audioFileCache.remove(oldestKey)
                serviceScope.launch {
                    runCatching { oldDeferred?.await()?.delete() }
                }
            }
            audioFileCache[key] = deferred
            return deferred
        }
    }

    private fun speakCurrentSentence(sid: Long) {
        if (sid != sessionId || !PlaybackBus.state.value.isPlaying) return
        while (sentenceCursor < sentenceQueue.size && sentenceQueue[sentenceCursor].isBlank()) {
            sentenceCursor++
        }
        if (sentenceCursor >= sentenceQueue.size) {
            advanceAfterChunk(sid)
            return
        }

        val sentence = sentenceQueue[sentenceCursor]
        if (canUseNeuralAudio()) {
            playJob?.cancel()
            playJob = serviceScope.launch {
                try {
                    PlaybackBus.update { it.copy(statusNote = "తెలుగు వాయిస్ తయారవుతోంది...") }
                    val audioFile = getOrFetchAudioFile(sentence).await()
                    if (sid != sessionId || !PlaybackBus.state.value.isPlaying) return@launch

                    for (look in 1..3) {
                        if (sentenceCursor + look < sentenceQueue.size) {
                            getOrFetchAudioFile(sentenceQueue[sentenceCursor + look])
                        }
                    }
                    if (isBookMode && sentenceCursor >= sentenceQueue.size - 3) {
                        prefetchAudioClipForNextChunk(currentChunkIdx)
                    }

                    val mp = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .build()
                        )
                        setDataSource(audioFile.absolutePath)
                        prepare()
                        applyPlaybackRate(this, speechRate)
                        setOnCompletionListener {
                            if (sid == sessionId && PlaybackBus.state.value.isPlaying) {
                                sentenceCursor++
                                speakCurrentSentence(sid)
                            }
                        }
                        setOnErrorListener { _, _, _ ->
                            if (sid == sessionId && PlaybackBus.state.value.isPlaying) {
                                sentenceCursor++
                                speakCurrentSentence(sid)
                            }
                            true
                        }
                    }
                    mediaPlayer?.release()
                    mediaPlayer = mp
                    if (sid == sessionId && PlaybackBus.state.value.isPlaying) {
                        PlaybackBus.update { it.copy(statusNote = "") }
                        mp.start()
                    }
                } catch (_: Exception) {
                    if (sid == sessionId && PlaybackBus.state.value.isPlaying) {
                        speakViaDeviceTts(sentence)
                    }
                }
            }
        } else {
            speakViaDeviceTts(sentence)
        }
    }

    private fun speakViaDeviceTts(sentence: String) {
        val action = {
            tts?.setSpeechRate(speechRate)
            tts?.speak(sentence, TextToSpeech.QUEUE_FLUSH, null, "utt_${sessionId}_${currentChunkIdx}_$sentenceCursor")
        }
        if (ttsReady) {
            action()
        } else {
            pendingDeviceAction = { action() }
        }
    }

    private fun handleUtteranceFinished() {
        val sid = sessionId
        if (!PlaybackBus.state.value.isPlaying) return
        sentenceCursor++
        if (sentenceCursor < sentenceQueue.size) {
            speakCurrentSentence(sid)
        } else {
            advanceAfterChunk(sid)
        }
    }

    private fun advanceAfterChunk(sid: Long) {
        if (sid != sessionId) return
        if (isBookMode && currentChunkIdx + 1 < activeTotalChunks) {
            serviceScope.launch {
                delay(450)
                if (sid == sessionId && PlaybackBus.state.value.isPlaying) {
                    currentChunkIdx++
                    loadAndSpeakChunk(sid, currentChunkIdx)
                }
            }
        } else {
            stopPlayback()
        }
    }

    private fun stopActiveOutputOnly() {
        playJob?.cancel()
        runCatching {
            mediaPlayer?.setOnCompletionListener(null)
            mediaPlayer?.setOnErrorListener(null)
            if (mediaPlayer?.isPlaying == true) mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        tts?.stop()
    }

    private fun stopPlayback() {
        sessionId++
        fetchJob?.cancel()
        stopActiveOutputOnly()
        PlaybackBus.update {
            PlaybackState(speechRate = speechRate)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun splitIntoSentences(raw: String): List<String> {
        val clean = raw.replace(Regex("[*#_`]+"), " ").trim()
        if (clean.isEmpty()) return emptyList()
        val neural = canUseNeuralAudio()
        val firstLimit = if (neural) 65 else 140
        val maxLen = if (neural) 420 else 650
        val parts = clean.split(Regex("(?<=[.?!।\\n])\\s+"))

        val atomic = mutableListOf<String>()
        for (p in parts) {
            val s = p.trim()
            if (s.isEmpty()) continue
            val lim = if (atomic.isEmpty()) firstLimit else maxLen
            if (s.length <= lim) {
                atomic.add(s)
            } else {
                var buf = StringBuilder()
                for (w in s.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
                    val curLim = if (atomic.isEmpty()) firstLimit else maxLen
                    if (buf.isNotEmpty() && buf.length + w.length + 1 > curLim) {
                        atomic.add(buf.toString())
                        buf = StringBuilder(w)
                    } else {
                        if (buf.isNotEmpty()) buf.append(' ')
                        buf.append(w)
                    }
                }
                if (buf.isNotEmpty()) atomic.add(buf.toString())
            }
        }

        val batches = mutableListOf<String>()
        var cur = StringBuilder()
        for (s in atomic) {
            if (batches.isEmpty() && cur.isEmpty() && s.length <= firstLimit) {
                batches.add(s)
                continue
            }
            val cap = if (batches.isEmpty()) firstLimit else maxLen
            if (cur.isNotEmpty() && cur.length + s.length + 1 > cap) {
                batches.add(cur.toString())
                cur = StringBuilder(s)
            } else {
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(s)
            }
        }
        if (cur.isNotEmpty()) batches.add(cur.toString())
        return batches
    }

    private fun ensureForeground(title: String) {
        val notif = buildNotification(title, paused = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun updateNotification(title: String, paused: Boolean) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(NOTIF_ID, buildNotification(title, paused))
    }

    private fun buildNotification(title: String, paused: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).putExtra("open_granthalu", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ReadAloudService::class.java).setAction(ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ReadAloudService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("త్రైత గ్రంథాలయ AI ఆడియో")
            .setContentText(title.ifBlank { "తెలుగు పఠనం" })
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .setOngoing(!paused)
            .addAction(
                if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (paused) "కొనసాగించు" else "పాజ్",
                pauseIntent
            )
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "ఆపు", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "తెలుగు పుస్తక ఆడియో పఠనం",
            NotificationManager.IMPORTANCE_LOW
        )
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.createNotificationChannel(channel)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopActiveOutputOnly()
        serviceScope.cancel()
        tts?.shutdown()
        cacheDir.listFiles { f -> f.name.startsWith("tts_") }?.forEach { it.delete() }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "thraitha_tts_channel"
        private const val NOTIF_ID = 4101

        const val ACTION_SPEAK_REPLY = "com.thraitha.granthalu.SPEAK_REPLY"
        const val ACTION_PLAY_BOOK = "com.thraitha.granthalu.PLAY_BOOK"
        const val ACTION_TOGGLE_PAUSE = "com.thraitha.granthalu.TOGGLE_PAUSE"
        const val ACTION_NEXT_CHUNK = "com.thraitha.granthalu.NEXT_CHUNK"
        const val ACTION_PREV_CHUNK = "com.thraitha.granthalu.PREV_CHUNK"
        const val ACTION_SEEK_CHUNK = "com.thraitha.granthalu.SEEK_CHUNK"
        const val ACTION_SET_RATE = "com.thraitha.granthalu.SET_RATE"
        const val ACTION_STOP = "com.thraitha.granthalu.STOP"

        const val EXTRA_TEXT = "extra_text"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_RUN_MODE = "extra_run_mode"
        const val EXTRA_API_KEY = "extra_api_key"
        const val EXTRA_SARVAM_KEY = "extra_sarvam_key"
        const val EXTRA_BASE_URL = "extra_base_url"
        const val EXTRA_BOOK_ID = "extra_book_id"
        const val EXTRA_START_CHUNK = "extra_start_chunk"
        const val EXTRA_TOTAL_CHUNKS = "extra_total_chunks"
        const val EXTRA_TOTAL_CHARS = "extra_total_chars"
        const val EXTRA_RATE = "extra_rate"
        const val EXTRA_VOICE_ENGINE = "extra_voice_engine"
        const val EXTRA_VOICE_NAME = "extra_voice_name"

        fun speakReply(
            context: Context,
            runMode: String,
            apiKey: String,
            baseUrl: String,
            text: String,
            title: String = "AI సమాధానం",
            voiceEngine: String = "sarvam",
            voiceName: String = "tarun_te_narration",
            sarvamKey: String = ""
        ) {
            val i = Intent(context, ReadAloudService::class.java).apply {
                action = ACTION_SPEAK_REPLY
                putExtra(EXTRA_RUN_MODE, runMode)
                putExtra(EXTRA_API_KEY, apiKey)
                putExtra(EXTRA_SARVAM_KEY, sarvamKey)
                putExtra(EXTRA_BASE_URL, baseUrl)
                putExtra(EXTRA_TEXT, text)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_VOICE_ENGINE, voiceEngine)
                putExtra(EXTRA_VOICE_NAME, voiceName)
            }
            ContextCompat.startForegroundService(context, i)
        }

        fun playBook(
            context: Context,
            runMode: String,
            apiKey: String,
            baseUrl: String,
            bookId: Int,
            bookTitle: String,
            startChunk: Int,
            totalChunks: Int,
            totalChars: Int = 0,
            rate: Float = 1.0f,
            voiceEngine: String = "sarvam",
            voiceName: String = "tarun_te_narration",
            sarvamKey: String = ""
        ) {
            val i = Intent(context, ReadAloudService::class.java).apply {
                action = ACTION_PLAY_BOOK
                putExtra(EXTRA_RUN_MODE, runMode)
                putExtra(EXTRA_API_KEY, apiKey)
                putExtra(EXTRA_SARVAM_KEY, sarvamKey)
                putExtra(EXTRA_BASE_URL, baseUrl)
                putExtra(EXTRA_BOOK_ID, bookId)
                putExtra(EXTRA_TITLE, bookTitle)
                putExtra(EXTRA_START_CHUNK, startChunk)
                putExtra(EXTRA_TOTAL_CHUNKS, totalChunks)
                putExtra(EXTRA_TOTAL_CHARS, totalChars)
                putExtra(EXTRA_RATE, rate)
                putExtra(EXTRA_VOICE_ENGINE, voiceEngine)
                putExtra(EXTRA_VOICE_NAME, voiceName)
            }
            ContextCompat.startForegroundService(context, i)
        }

        fun sendControl(context: Context, action: String, rate: Float? = null, targetChunk: Int? = null) {
            val i = Intent(context, ReadAloudService::class.java).setAction(action)
            if (rate != null) i.putExtra(EXTRA_RATE, rate)
            if (targetChunk != null) i.putExtra(EXTRA_START_CHUNK, targetChunk)
            context.startService(i)
        }
    }
}
