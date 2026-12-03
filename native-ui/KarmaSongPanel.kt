package com.tiggy.qwenimage.ui

import android.net.Uri
import android.media.MediaMetadataRetriever
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tiggy.qwenimage.data.KarmaClipPlan
import com.tiggy.qwenimage.data.ClipShot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun karmaDuration(context: Context, uri: Uri): Long = MediaMetadataRetriever().let { reader ->
    try {
        reader.setDataSource(context, uri)
        reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
            ?: error("Durée du fichier introuvable.")
    } finally { reader.release() }
}

@Composable
internal fun KarmaSongPanel(onImage: (String) -> Unit, onMotion: (ClipShot) -> Unit, busy: Boolean, generated: List<Uri>) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("karma_song_draft", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var lyrics by remember { mutableStateOf(prefs.getString("lyrics", "").orEmpty()) }
    var style by remember { mutableStateOf(prefs.getString("style", "").orEmpty()) }
    var identity by remember { mutableStateOf(prefs.getString("identity", "").orEmpty()) }
    var seconds by remember { mutableStateOf(prefs.getString("seconds", "").orEmpty()) }
    var songName by remember { mutableStateOf(prefs.getString("name", "").orEmpty()) }
    var shots by remember { mutableStateOf<List<ClipShot>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<Int?>(0) }
    fun makePlan() {
        error = null
        shots = runCatching {
            val ms = seconds.replace(',', '.').toDoubleOrNull()?.let { (it * 1000).toLong() }
                ?: kotlin.error("Indique la durée du morceau en secondes.")
            KarmaClipPlan.build(lyrics, ms, style, identity)
        }.onFailure { error = it.message }.getOrDefault(emptyList())
    }
    LaunchedEffect(Unit) { if (prefs.getBoolean("planned", false)) makePlan() }
    LaunchedEffect(lyrics, style, identity, seconds, songName, shots) {
        prefs.edit().putString("lyrics", lyrics).putString("style", style).putString("identity", identity)
            .putString("seconds", seconds).putString("name", songName).putBoolean("planned", shots.isNotEmpty()).apply()
    }
    val pickSong = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            loading = true
            try {
                val duration = withContext(Dispatchers.IO) { karmaDuration(context, uri) }
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                prefs.edit().putString("audio", uri.toString()).apply()
                seconds = (duration / 1000.0).toString()
                songName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "Morceau importé"
                error = null
                shots = emptyList()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.localizedMessage ?: "Fichier audio illisible."
            } finally { loading = false }
        }
    }
    var frameMs by remember { mutableStateOf(250L) }
    fun assembleImages(images: List<Uri>) {
        if (images.size !in 2..120) {
            if (images.isNotEmpty()) error = "Sélectionne 2 à 120 images par montage."
            return
        }
        images.filter { it.scheme == "content" }.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        context.startActivity(Intent().apply {
            setClassName(context, "ai.karma.video.MainActivity")
            putParcelableArrayListExtra("karma_image_uris", ArrayList(images))
            putExtra("karma_image_duration_ms", frameMs)
            prefs.getString("audio", null)?.let { putExtra("karma_song_uri", Uri.parse(it)) }
        })
    }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), ::assembleImages)
    Text("Prépare un clip à partir de tes paroles ou d’un découpage. Les timecodes fournis sont respectés ; sinon les durées sont estimées. Pas de transcription audio automatique.")
    OutlinedButton(onClick = { pickSong.launch(arrayOf("audio/*")) }, enabled = !loading) {
        Text(if (loading) "Lecture…" else if (songName.isBlank()) "Importer le morceau" else "Changer de morceau")
    }
    if (songName.isNotBlank()) Text(songName, style = MaterialTheme.typography.bodySmall)
    Text("Flipbook : assemble des images différentes, sans zoom artificiel.")
    Text("Temps par image")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(125L, 250L, 500L, 1000L).forEach { ms ->
            FilterChip(selected = ms == frameMs, onClick = { frameMs = ms }, label = { Text("${ms} ms", maxLines = 1) })
        }
    }
    OutlinedButton(onClick = { pickImages.launch(arrayOf("image/*")) }, enabled = !busy && !loading) {
        Text(if (songName.isBlank()) "Assembler des images" else "Assembler des images avec ce morceau")
    }

    OutlinedButton(
        onClick = {
            context.startActivity(Intent().apply {
                setClassName(context, "ai.karma.video.MainActivity")
                putExtra("karma_montage", true)
                prefs.getString("audio", null)?.let { putExtra("karma_song_uri", Uri.parse(it)) }
            })
        },
        enabled = !busy && !loading
    ) { Text("Assembler des scènes vidéo") }

    if (generated.size >= 2) {
        OutlinedButton(onClick = { assembleImages(generated) }, enabled = !busy && !loading) {
            Text("Assembler les images créées (${generated.size})")
        }
    }
    OutlinedTextField(seconds, { seconds = it.take(12); shots = emptyList() }, label = { Text("Durée en secondes") },
        singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(lyrics, { lyrics = it.take(24_000); shots = emptyList() },
        label = { Text("Paroles ou scènes : 0:00 Réveil, 0:32 Couplet…") }, minLines = 4,
        maxLines = 10, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(style, { style = it.take(300); shots = emptyList() },
        label = { Text("Style visuel") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(identity, { identity = it.take(300); shots = emptyList() },
        label = { Text("Personnage / détails à garder") }, modifier = Modifier.fillMaxWidth())
    Button(onClick = ::makePlan, enabled = !loading && lyrics.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
        Text("Préparer les scènes")
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    shots.forEachIndexed { index, shot ->
        val range = "${KarmaClipPlan.label(shot.cue.startMs)} à ${KarmaClipPlan.label(shot.cue.endMs)}"
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { expanded = if (expanded == index) null else index }) { Text("Scène ${index + 1} · $range") }
                if (expanded == index) {
                    Text(shot.image)
                    shot.poses.forEachIndexed { index, prompt ->
                        OutlinedButton(onClick = { onImage(prompt) }, enabled = !busy) {
                            Text(listOf("Dessiner le début", "Dessiner le geste", "Dessiner la fin")[index])
                        }
                    }
                    Text(shot.motion)
                    OutlinedButton(onClick = { onMotion(shot) }, enabled = !busy) { Text("Préparer le mouvement") }
                }
            }
        }
    }
}
