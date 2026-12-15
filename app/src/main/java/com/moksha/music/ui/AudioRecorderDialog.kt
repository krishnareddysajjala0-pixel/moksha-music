package com.moksha.music.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun defaultRecordingTitle(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US)
    return "Moksha-Rec-${fmt.format(Date())}"
}

private fun formatRecClock(sec: Int): String {
    val m = sec / 60
    val s = sec % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}

private fun saveRecordingToMusic(context: Context, source: File, title: String): Uri? {
    val safeName = title.trim().replace(Regex("[\\\\/:*?\"<>|]+"), "_").take(64).ifBlank { defaultRecordingTitle() }
    val displayName = "$safeName.m4a"
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/MokshaRecordings")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val cr = context.contentResolver
        val uri = cr.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        cr.openOutputStream(uri)?.use { out ->
            source.inputStream().use { inp -> inp.copyTo(out) }
        }
        values.clear()
        values.put(MediaStore.Audio.Media.IS_PENDING, 0)
        cr.update(uri, values, null, null)
        uri
    } else {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "MokshaRecordings")
        dir.mkdirs()
        val dst = File(dir, displayName)
        source.copyTo(dst, overwrite = true)
        Uri.fromFile(dst)
    }
}

@Composable
fun AudioRecorderDialog(
    onDismiss: () -> Unit,
    onSavedToLibrary: (String) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(defaultRecordingTitle()) }
    var bitrate by remember { mutableIntStateOf(128000) }
    var isRecording by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var level by remember { mutableStateOf(0f) }
    var statusText by remember { mutableStateOf("Ready") }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordedFile by remember { mutableStateOf<File?>(null) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(isRecording, isPaused) {
        while (isRecording && !isPaused) {
            delay(250)
            val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            level = (amp / 22000f).coerceIn(0.05f, 1f)
        }
    }

    LaunchedEffect(isRecording, isPaused) {
        while (isRecording && !isPaused) {
            delay(1000)
            elapsedSec += 1
        }
    }

    fun releaseAll() {
        runCatching { previewPlayer?.stop(); previewPlayer?.release() }
        previewPlayer = null
        isPreviewPlaying = false
        runCatching { recorder?.stop(); recorder?.release() }
        recorder = null
        isRecording = false
        isPaused = false
    }

    DisposableEffect(Unit) {
        onDispose { releaseAll() }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        onDismissRequest = {
            releaseAll()
            onDismiss()
        },
        title = {
            Text("🎙 Sound Recorder", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text("Recording Name") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(64000 to "64k", 128000 to "128k", 192000 to "192k").forEach { (br, label) ->
                        val active = bitrate == br
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) Color(0xFF1DB954) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) Color(0xFF1DB954) else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.clickable(enabled = !isRecording) { bitrate = br }
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.Black else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isRecording && !isPaused -> Color(0xFFEF4444)
                                                isPaused -> Color(0xFFF59E0B)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(statusText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                            Text(formatRecClock(elapsedSec), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        }
                        LinearProgressIndicator(
                            progress = { if (isRecording && !isPaused) level else 0f },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                            color = Color(0xFF1DB954)
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            runCatching {
                                previewPlayer?.stop(); previewPlayer?.release()
                                previewPlayer = null; isPreviewPlaying = false
                                savedUri = null
                                val out = File(context.cacheDir, "moksha_rec_${System.currentTimeMillis()}.m4a")
                                val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    MediaRecorder(context)
                                } else {
                                    @Suppress("DEPRECATION")
                                    MediaRecorder()
                                }
                                mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                mr.setAudioSamplingRate(44100)
                                mr.setAudioEncodingBitRate(bitrate)
                                mr.setOutputFile(out.absolutePath)
                                mr.prepare()
                                mr.start()
                                recordedFile = out
                                recorder = mr
                                elapsedSec = 0
                                isRecording = true
                                isPaused = false
                                statusText = "Recording..."
                            }.onFailure { err ->
                                statusText = "Error: ${err.message}"
                            }
                        },
                        enabled = !isRecording,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Start")
                    }

                    if (isRecording) {
                        OutlinedButton(
                            onClick = {
                                if (isPaused) {
                                    runCatching { recorder?.resume() }
                                    isPaused = false
                                    statusText = "Recording..."
                                } else {
                                    runCatching { recorder?.pause() }
                                    isPaused = true
                                    statusText = "Paused"
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isPaused) "Resume" else "Pause")
                        }
                        Button(
                            onClick = {
                                runCatching { recorder?.stop() }
                                runCatching { recorder?.release() }
                                recorder = null
                                isRecording = false
                                isPaused = false
                                statusText = "Ready to Save (.m4a AAC)"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954), contentColor = Color.Black),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Stop")
                        }
                    }
                }

                val readyFile = recordedFile
                if (!isRecording && readyFile != null && readyFile.exists() && readyFile.length() > 0) {
                    val kb = (readyFile.length() / 1024L).coerceAtLeast(1L)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0x1E1DB954),
                        border = BorderStroke(1.dp, Color(0x661DB954)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Recording Ready • ${kb} KB (${formatRecClock(elapsedSec)})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1DB954))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        if (isPreviewPlaying) {
                                            runCatching { previewPlayer?.stop(); previewPlayer?.release() }
                                            previewPlayer = null
                                            isPreviewPlaying = false
                                        } else {
                                            runCatching {
                                                val mp = MediaPlayer().apply {
                                                    setDataSource(readyFile.absolutePath)
                                                    prepare()
                                                    setOnCompletionListener { isPreviewPlaying = false }
                                                    start()
                                                }
                                                previewPlayer = mp
                                                isPreviewPlaying = true
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(if (isPreviewPlaying) "Stop" else "Play", fontSize = 12.sp)
                                }
                                Button(
                                    onClick = {
                                        val uri = saveRecordingToMusic(context, readyFile, title)
                                        if (uri != null) {
                                            savedUri = uri
                                            statusText = "Saved in Music/MokshaRecordings"
                                            onSavedToLibrary(title)
                                        } else {
                                            statusText = "Save failed"
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954), contentColor = Color.Black),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Save", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (savedUri != null) {
                                OutlinedButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "audio/mp4"
                                            putExtra(Intent.EXTRA_STREAM, savedUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Recording"))
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share Recording", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                releaseAll()
                onDismiss()
            }) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}
