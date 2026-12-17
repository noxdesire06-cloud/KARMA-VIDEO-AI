package com.tiggy.qwenimage.ui

import ai.karma.video.KarmaTiming
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tiggy.qwenimage.data.KarmaClipPlan
import com.tiggy.qwenimage.data.analyzeKarmaAudio
import com.tiggy.qwenimage.data.ClipShot
import com.tiggy.qwenimage.data.GenerationJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

internal fun karmaDuration(context: Context, uri: Uri): Long = MediaMetadataRetriever().let { reader ->
    try {
        reader.setDataSource(context, uri)
        reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
            ?: error("Durée du fichier introuvable.")
    } finally { reader.release() }
}

private fun parseAccents(values: String?): LongArray =
    values.orEmpty().split(',').mapNotNull(String::toLongOrNull).toLongArray()

@Composable
internal fun KarmaSongPanel(
    onImage: (String) -> Unit, onMotion: (ClipShot) -> Unit,
    onConfigureImages: () -> Unit, imageBackendName: String,
    boardReferenceSupported: Boolean,
    onBoardImage: (String, String?) -> String?, onCancelBoardImage: (String) -> Unit,
    onAnimateCase: (String, ClipShot) -> Unit,
    jobs: List<GenerationJob>, busy: Boolean, generated: List<Uri>
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("karma_song_draft", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var lyrics by remember { mutableStateOf(prefs.getString("lyrics", "").orEmpty()) }
    var style by remember { mutableStateOf(prefs.getString("style", "").orEmpty()) }
    var identity by remember { mutableStateOf(prefs.getString("identity", "").orEmpty()) }
    var seconds by remember { mutableStateOf(prefs.getString("seconds", "").orEmpty()) }
    var songName by remember { mutableStateOf(prefs.getString("name", "").orEmpty()) }
    var songDuration by remember { mutableLongStateOf(prefs.getLong("song_duration_ms", 0)) }
    var accents by remember { mutableStateOf(parseAccents(prefs.getString("rhythm_accents_ms", null))) }
    var rhythmMontage by remember { mutableStateOf(prefs.getBoolean("rhythm_montage", true)) }
    val canSync = songDuration in 1_000L..KarmaTiming.MAX_DURATION_MS && accents.isNotEmpty()
    var shots by remember { mutableStateOf<List<ClipShot>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<Int?>(0) }
    fun makePlan() {
        error = null
        shots = runCatching {
            val ms = seconds.replace(',', '.').toDoubleOrNull()?.takeIf(Double::isFinite)?.let { (it * 1000).roundToLong() }
                ?: kotlin.error("Indique la durée du morceau en secondes.")
            KarmaClipPlan.build(lyrics, ms, style, identity, accents.takeIf { ms == songDuration } ?: longArrayOf())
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
                val (duration, name, detected) = withContext(Dispatchers.IO) {
                    val duration = karmaDuration(context, uri)
                    val name = runCatching {
                        context.contentResolver.query(
                            uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
                        )?.use { if (it.moveToFirst()) it.getString(0) else null }
                    }.getOrNull() ?: "Morceau importé"
                    val detected = try {
                        if (duration <= KarmaTiming.MAX_DURATION_MS) analyzeKarmaAudio(context, uri, duration)
                        else longArrayOf()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    Triple(duration, name, detected)
                }
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                accents = detected ?: longArrayOf()
                songDuration = duration
                prefs.edit().putString("audio", uri.toString()).putLong("song_duration_ms", duration)
                    .putString("rhythm_accents_ms", accents.joinToString(",")).apply()
                seconds = (duration / 1000.0).toString()
                songName = name
                error = if (detected == null) "Analyse des accents indisponible pour ce fichier." else null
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
        // The document picker can finish after the panel has been recreated.
        val audio = prefs.getString("audio", null)?.let(Uri::parse)
        val duration = prefs.getLong("song_duration_ms", 0)
        val beats = parseAccents(prefs.getString("rhythm_accents_ms", null))
        val sync = audio != null && duration in 1_000L..KarmaTiming.MAX_DURATION_MS && beats.isNotEmpty() &&
            prefs.getBoolean("rhythm_montage", true)
        if (sync && duration < images.size * 250L) {
            error = "Le morceau est trop court pour ce nombre d’images."
            return
        }
        images.filter { it.scheme == "content" }.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        context.startActivity(Intent().apply {
            setClassName(context, "ai.karma.video.MainActivity")
            putParcelableArrayListExtra("karma_image_uris", ArrayList(images))
            putExtra("karma_image_duration_ms", frameMs)
            if (sync) {
                putExtra("karma_rhythm_duration_ms", duration)
                putExtra("karma_rhythm_accents_ms", beats)
            }
            audio?.let { putExtra("karma_song_uri", it) }
        })
    }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), ::assembleImages)
    Text("Ajoute un scénario, des paroles ou des indications de scène.")
    Text("Moteur d’images local : $imageBackendName", style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = onConfigureImages, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text("Configurer le moteur d’images")
    }
    OutlinedButton(onClick = { pickSong.launch(arrayOf("audio/*")) }, enabled = !loading) {
        Text(if (loading) "Analyse du morceau…" else if (songName.isBlank()) "Importer le morceau" else "Changer de morceau")
    }
    if (songName.isNotBlank()) Text(songName, style = MaterialTheme.typography.bodySmall)
    if (canSync) {
        Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().toggleable(
                value = rhythmMontage,
                role = Role.Switch,
                onValueChange = {
                    rhythmMontage = it
                    prefs.edit().putBoolean("rhythm_montage", it).apply()
                }
            )
        ) {
            Text("Caler les images sur le morceau", modifier = Modifier.weight(1f))
            Switch(checked = rhythmMontage, onCheckedChange = null)
        }
    }
    if (!canSync || !rhythmMontage) {
        Text("Temps par image")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(125L, 250L, 500L, 1000L).forEach { ms ->
                FilterChip(selected = ms == frameMs, onClick = { frameMs = ms }, label = { Text("${ms} ms", maxLines = 1) })
            }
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
        Text("Créer le storyboard")
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    shots.forEachIndexed { index, shot ->
        val range = "${KarmaClipPlan.label(shot.cue.startMs)} à ${KarmaClipPlan.label(shot.cue.endMs)}"
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { expanded = if (expanded == index) null else index }) { Text("Scène ${index + 1} · $range") }
                if (expanded == index) {
                    KarmaBoardPanel(shot, jobs, busy, boardReferenceSupported, onBoardImage, onCancelBoardImage, ::assembleImages) { path ->
                        onAnimateCase(path, shot)
                    }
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
