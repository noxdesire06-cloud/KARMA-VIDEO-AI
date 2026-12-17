package com.tiggy.qwenimage.ui

import ai.karma.video.KarmaMeasurements
import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.MediaStore
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tiggy.qwenimage.QwenUiState
import com.tiggy.qwenimage.QwenViewModel
import com.tiggy.qwenimage.data.AppDomain
import com.tiggy.qwenimage.data.HubMirrorMode
import com.tiggy.qwenimage.data.HubPreferences
import com.tiggy.qwenimage.data.KarmaVideoProfile
import com.tiggy.qwenimage.data.ModelDownloadManager
import com.tiggy.qwenimage.data.VideoItem
import com.tiggy.qwenimage.engine.MediaExportBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val StudioColors = darkColorScheme(
    primary = Color(0xFFB5A0FF), onPrimary = Color(0xFF201347),
    secondary = Color(0xFF91EAD5), tertiary = Color(0xFF91EAD5),
    background = Color(0xFF101114), onBackground = Color(0xFFF6F1FF),
    surface = Color(0xFF202127), onSurface = Color(0xFFF6F1FF),
    surfaceVariant = Color(0xFF303139), onSurfaceVariant = Color(0xFFCCC5DC),
    outline = Color(0xFF8D829C), outlineVariant = Color(0xFF403A53)
)

private enum class StudioTab(val title: String, val icon: ImageVector) {
    Create("Créer", Icons.Outlined.AutoAwesome),
    Results("Résultats", Icons.Outlined.VideoLibrary),
    Models("Modèles", Icons.Outlined.Storage),
    Settings("Réglages", Icons.Outlined.Settings)
}

@Composable
fun KarmaStudio(state: QwenUiState, viewModel: QwenViewModel, advanced: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(StudioTab.Create) }
    var profile by rememberSaveable { mutableStateOf(KarmaVideoProfile.Preview) }
    var fiveSeconds by rememberSaveable { mutableStateOf(true) }
    var durationSeconds by rememberSaveable { mutableStateOf(5) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var showSong by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var pendingLegacySave by remember { mutableStateOf<File?>(null) }
    val legacySave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val file = pendingLegacySave
        pendingLegacySave = null
        if (uri != null && file != null) scope.launch {
            exporting = true
            try {
                withContext(Dispatchers.IO) { context.copyToUri(file, uri) }
                message = "Vidéo enregistrée."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = error.localizedMessage ?: "Enregistrement impossible."
            } finally {
                exporting = false
            }
        }
    }
    BackHandler(enabled = showAdvanced || showSong || tab != StudioTab.Create || selectedId != null) {
        when {
            showAdvanced -> showAdvanced = false
            showSong -> showSong = false
            selectedId != null -> selectedId = null
            else -> tab = StudioTab.Create
        }
    }

    if (showAdvanced) {
        advanced()
        return
    }

    val view = LocalView.current
    SideEffect {
        ViewCompat.getWindowInsetsController(view)?.apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(colorScheme = StudioColors) {
        Scaffold(
            containerColor = StudioColors.background,
            bottomBar = {
                Column {
                    if (tab == StudioTab.Create && !showSong) {
                        Surface(color = StudioColors.background, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Column(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                                    CreateControls(state, viewModel, profile, fiveSeconds, durationSeconds, { tab = StudioTab.Models }, { message = it })
                                }
                            }
                        }
                    }
                    NavigationBar(containerColor = StudioColors.surface, tonalElevation = 0.dp) {
                        StudioTab.entries.forEach { item ->
                            NavigationBarItem(
                                selected = tab == item,
                                onClick = { tab = item; selectedId = null; showSong = false },
                                icon = { Icon(item.icon, contentDescription = null) },
                                label = { Text(item.title, maxLines = 1) },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = StudioColors.onPrimary,
                                    indicatorColor = StudioColors.primary,
                                    selectedTextColor = StudioColors.onSurface
                                )
                            )
                        }
                    }
                }
            }
        ) { insets ->
            val selected = state.videoGallery.firstOrNull { it.id == selectedId }
            Column(
                Modifier.fillMaxSize().padding(insets).imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                key(tab, selected?.id, showSong) {
                    Column(
                        Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f)
                            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Spacer(Modifier.height(2.dp))
                        if (showSong) {
                            TextButton(onClick = { showSong = false }) { Text("Retour à la création") }
                            Text("Storyboard et planches illustrées", style = MaterialTheme.typography.headlineSmall)
                            KarmaSongPanel(
                                onImage = { prompt ->
                                    viewModel.setDomain(AppDomain.ImageStudio)
                                    viewModel.setPrompt(prompt)
                                    viewModel.updateMossSettings { it.copy(prompt = prompt) }
                                    viewModel.updateCustomSdSettings { it.copy(prompt = prompt) }
                                    showAdvanced = true
                                },
                                onMotion = { shot ->
                                    viewModel.setVideoPrompt(shot.motion)
                                    fiveSeconds = true
                                    durationSeconds = (((shot.cue.endMs - shot.cue.startMs) + 999) / 1000)
                                        .toInt().coerceIn(1, 180)
                                    showSong = false
                                },
                                onConfigureImages = {
                                    viewModel.setDomain(AppDomain.ImageStudio)
                                    showAdvanced = true
                                },
                                imageBackendName = state.imageBackend.name,
                                boardReferenceSupported = viewModel.storyboardReferenceSupported(),
                                onBoardImage = viewModel::enqueueStoryboardImage,
                                onCancelBoardImage = viewModel::cancelJob,
                                onAnimateCase = { path, shot ->
                                    viewModel.setVideoInputImage(Uri.fromFile(File(path)))
                                    viewModel.setVideoPrompt(shot.motion)
                                    // Start with a short preview; the long WAN sequence requires further device validation.
                                    fiveSeconds = false
                                    durationSeconds = (((shot.cue.endMs - shot.cue.startMs) + 999) / 1000)
                                        .toInt().coerceIn(1, 180)
                                    showSong = false
                                },
                                jobs = state.jobs,
                                busy = state.activeTask != null,
                                generated = state.jobs.asSequence().mapNotNull { it.outputPath }
                                    .distinct().map(::File).filter(File::isFile).toList().takeLast(120).map(Uri::fromFile)
                            )
                        } else {
                            StudioTitle(tab, state.wanModelStatus?.ready == true)
                            when (tab) {
                                StudioTab.Create -> {
                                    OutlinedButton(onClick = { showSong = true }, modifier = Modifier.fillMaxWidth()) {
                                        Text("Créer un storyboard / une planche")
                                    }
                                    CreatePage(
                                        state, viewModel, profile, { profile = it }, fiveSeconds,
                                        { fiveSeconds = it }, durationSeconds, { durationSeconds = it },
                                        onImages = {
                                            viewModel.setDomain(AppDomain.ImageStudio)
                                            showAdvanced = true
                                        },
                                        onResults = { tab = StudioTab.Results }, onMessage = { message = it }
                                    )
                                }
                                StudioTab.Results -> ResultsPage(
                                    state, selected, exporting, onSelect = { selectedId = it },
                                    onCreate = { tab = StudioTab.Create },
                                    onExport = { video ->
                                        if (!exporting) {
                                            exporting = true
                                            scope.launch {
                                                val measurement = KarmaMeasurements.start(context, "video_export",
                                                    org.json.JSONObject().put("render_id", video.id))
                                                var outcome = "error"
                                                var output: org.json.JSONObject? = null
                                                try {
                                                    val file = context.prepareMp4(video)
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                        withContext(Dispatchers.IO) { context.saveVideoToGallery(file, video.id) }
                                                        message = "MP4 enregistré dans Films / KARMA."
                                                        outcome = "ok"
                                                    } else {
                                                        pendingLegacySave = file
                                                        legacySave.launch("KARMA-${video.id}.mp4")
                                                        outcome = "ready_to_save"
                                                    }
                                                    output = withContext(Dispatchers.IO) {
                                                        KarmaMeasurements.video(context, Uri.fromFile(file))
                                                    }
                                                } catch (cancelled: CancellationException) {
                                                    outcome = "cancelled"
                                                    throw cancelled
                                                } catch (error: Exception) {
                                                    message = error.localizedMessage ?: "Impossible d’exporter ce clip."
                                                } finally {
                                                    measurement.finish(outcome, output)
                                                    exporting = false
                                                }
                                            }
                                        }
                                    }
                                )
                                StudioTab.Models -> ModelsPageKarma(state, viewModel) { showAdvanced = true }
                                StudioTab.Settings -> SettingsPageKarma { showAdvanced = true }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
        (message ?: state.alert)?.let { detail ->
            AlertDialog(
                onDismissRequest = { message = null; viewModel.clearError() },
                title = { Text("KARMA") },
                text = { Text(detail, Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) },
                confirmButton = {
                    TextButton(onClick = { message = null; viewModel.clearError() }) { Text("OK") }
                }
            )
        }
    }
}

@Composable
private fun StudioTitle(tab: StudioTab, modelReady: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("KARMA", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black, color = StudioColors.primary, modifier = Modifier.weight(1f))
            Text(if (modelReady) "WAN installé" else "WAN à installer",
                color = if (modelReady) StudioColors.secondary else StudioColors.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium)
        }
        Text(
            when (tab) {
                StudioTab.Create -> "Anime ta photo"
                StudioTab.Results -> "Tes vidéos"
                StudioTab.Models -> "Moteurs locaux"
                StudioTab.Settings -> "Réglages"
            },
            style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = StudioColors.surface) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content
        )
    }
}

@Composable
private fun CreatePage(
    state: QwenUiState,
    viewModel: QwenViewModel,
    profile: KarmaVideoProfile,
    onProfile: (KarmaVideoProfile) -> Unit,
    fiveSeconds: Boolean,
    onFiveSeconds: (Boolean) -> Unit,
    durationSeconds: Int,
    onDuration: (Int) -> Unit,
    onImages: () -> Unit,
    onResults: () -> Unit,
    onMessage: (String) -> Unit
) {
    val settings = state.videoSettings
    val task = state.videoTask
    val allowEdit = !task.running
    val context = LocalContext.current
    var showVideoSettings by rememberSaveable { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.setVideoInputImage(uri)
    }
    Panel {
        Text("Photo de départ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        val photo = settings.inputImageUri
        if (photo == null) {
            Surface(
                onClick = { photoPicker.launch(arrayOf("image/*")) },
                enabled = allowEdit, shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Color(0xFF30264B), Color(0xFF21363A))))
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, tint = StudioColors.primary)
                    Column {
                        Text("Choisir une photo", fontWeight = FontWeight.SemiBold)
                        Text("Depuis la galerie ou les fichiers", style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.onSurfaceVariant)
                    }
                }
            }
        } else {
            StudioImage(photo, "Photo de départ", Modifier.fillMaxWidth().height(180.dp), ContentScale.Fit)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { photoPicker.launch(arrayOf("image/*")) }, enabled = allowEdit) {
                    Text("Changer la photo")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { viewModel.setVideoInputImage(null) }, enabled = allowEdit) {
                    Icon(Icons.Outlined.Close, "Retirer la photo")
                }
            }
        }
    }
    Panel {
        Text("Quel mouvement ?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = settings.prompt, onValueChange = viewModel::setVideoPrompt, enabled = allowEdit,
            modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
            placeholder = { Text("Ex. Il se lève, avance sur la piste et commence à danser.") },
            shape = RoundedCornerShape(16.dp)
        )
    }
    Panel {
        val frames = if (fiveSeconds) durationSeconds * 16 else profile.frames
        val duration = if (fiveSeconds) "$durationSeconds secondes" else "$frames images"
        Text("${profile.displayLabel(fiveSeconds)} · $duration · Sur le téléphone",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = { showVideoSettings = !showVideoSettings }, enabled = allowEdit) {
            Text(if (showVideoSettings) "Masquer les réglages vidéo" else "Réglages vidéo")
        }
        if (showVideoSettings) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KarmaVideoProfile.entries.forEach { option ->
                    FilterChip(
                        selected = profile == option, onClick = { onProfile(option) },
                        enabled = allowEdit,
                        label = { Text(option.displayLabel(fiveSeconds), maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !fiveSeconds, enabled = allowEdit,
                    onClick = { onFiveSeconds(false) }, label = { Text("Court") })
                FilterChip(selected = fiveSeconds, enabled = allowEdit,
                    onClick = { onFiveSeconds(true) }, label = { Text("Vidéo") })
            }
            if (fiveSeconds) {
                for (choices in listOf(listOf(5, 10, 15), listOf(30, 60, 180))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        choices.forEach { seconds ->
                            FilterChip(selected = durationSeconds == seconds, enabled = allowEdit,
                                onClick = { onDuration(seconds) }, label = { Text("$seconds s") })
                        }
                    }
                }
            }
            Text("${profile.width} × ${profile.height} · $frames images · 16 i/s",
                color = StudioColors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (fiveSeconds && durationSeconds >= 30) Text("Rendu long : commence par un aperçu de 5 s. Les segments terminés peuvent être repris avec les mêmes réglages.", style = MaterialTheme.typography.bodySmall, color = StudioColors.onSurfaceVariant)
            if (fiveSeconds) Text("Rapide réduit le temps de calcul. Standard et Détaillé visent une image plus précise.",
                style = MaterialTheme.typography.bodySmall, color = StudioColors.onSurfaceVariant)
            if (!fiveSeconds && profile == KarmaVideoProfile.Preview) {
                Text("Vérifie le mouvement avec un essai très court.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (!task.running && task.error != null) {
        Text("La génération a échoué.", color = StudioColors.error)
        TextButton(onClick = { onMessage(task.error) }) { Text("Détail de l’erreur") }
    }
    if (!task.running && task.resultPath != null) {
        OutlinedButton(onResults, modifier = Modifier.fillMaxWidth()) { Text("Voir le résultat") }
    }
    Panel {
        Text("Images et génération en ligne", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onImages, enabled = state.activeTask == null) { Text("Créer une image sur le téléphone") }
        OutlinedButton(onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.agnes-ai.com/")))
            } catch (_: android.content.ActivityNotFoundException) {
                onMessage("Aucun navigateur disponible.")
            }
        }) { Text("Ouvrir Agnès AI dans le navigateur") }
        Text("Le tarif Agnès dépend de ton compte et des offres en cours. Vérifie-le avant de lancer une génération.",
            style = MaterialTheme.typography.bodySmall, color = StudioColors.onSurfaceVariant)
    }
}

@Composable
private fun CreateControls(
    state: QwenUiState,
    viewModel: QwenViewModel,
    profile: KarmaVideoProfile,
    fiveSeconds: Boolean,
    durationSeconds: Int,
    onModels: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val settings = state.videoSettings
    val task = state.videoTask
    val ready = state.wanModelStatus?.ready == true
    when {
        task.running -> {
            val progress = task.progress
            if (progress == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { progress.coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth())
            val stage = task.status.takeIf { it.startsWith("Segment ") || it.startsWith("Assemblage") }
            Text(listOfNotNull(stage, progress?.let { "$it %" }).joinToString(" · ").ifBlank { "Génération en cours sur le téléphone…" })
            OutlinedButton(viewModel::cancelVideoGeneration, modifier = Modifier.fillMaxWidth()) { Text("Arrêter") }
        }
        !ready -> Button(onModels, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
            Text("Installer le moteur local")
        }
        else -> Button(
            onClick = {
                val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    context.getSystemService(PowerManager::class.java)?.currentThermalStatus ?: 0 else 0
                if (thermal >= PowerManager.THERMAL_STATUS_SEVERE) {
                    onMessage("Le téléphone est trop chaud pour démarrer une génération. Réessaie après refroidissement.")
                } else {
                    viewModel.applyKarmaVideoProfile(profile, thermal >= PowerManager.THERMAL_STATUS_MODERATE, fiveSeconds)
                    viewModel.startVideoGeneration(fiveSeconds, durationSeconds)
                }
            },
            enabled = settings.inputImageUri != null && settings.prompt.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
        ) { Text("Générer la vidéo", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun ResultsPage(
    state: QwenUiState,
    selected: VideoItem?,
    exporting: Boolean,
    onSelect: (String?) -> Unit,
    onCreate: () -> Unit,
    onExport: (VideoItem) -> Unit
) {
    if (selected != null) {
        Panel {
            TextButton(onClick = { onSelect(null) }) { Text("Retour aux résultats") }
            StudioPlayer(selected.videoPath, Modifier.fillMaxWidth().height(330.dp))
            Text(videoDetails(selected), style = MaterialTheme.typography.bodySmall)
            Button(onClick = { onExport(selected) }, enabled = !exporting, modifier = Modifier.fillMaxWidth()) {
                Text(if (exporting) "Export en cours…" else "Enregistrer le MP4")
            }
        }
    } else if (state.videoGallery.isEmpty()) {
        Panel {
            Text("Tes créations apparaîtront ici.", style = MaterialTheme.typography.bodyLarge)
            Button(onCreate) { Text("Créer une vidéo") }
        }
    } else {
        state.videoGallery.forEach { video ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(12.dp)) {
                        StudioImage(video.thumbnailPath?.let { Uri.fromFile(File(it)) }, null,
                            Modifier.size(width = 64.dp, height = 76.dp), ContentScale.Crop)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(video.prompt, maxLines = 2, style = MaterialTheme.typography.titleSmall)
                        Text(videoDetails(video),
                            style = MaterialTheme.typography.bodySmall, color = StudioColors.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onSelect(video.id) }, modifier = Modifier.weight(1f)) { Text("Lire") }
                    Button(onClick = { onExport(video) }, enabled = !exporting,
                        modifier = Modifier.weight(1.4f)) { Text(if (exporting) "Export…" else "Exporter MP4") }
                }
            }
        }
    }
}

private fun videoDetails(video: VideoItem): String =
    if (video.fps > 0) "${video.resolution} · ${video.fps} i/s" else video.resolution

@Composable
internal fun StudioImage(uri: Uri?, description: String?, modifier: Modifier, scale: ContentScale) {
    val context = LocalContext.current
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, uri) {
        value = null
        if (uri != null) value = withContext(Dispatchers.IO) {
            runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > 520) decoder.setTargetSize(
                        (info.size.width * 520L / longest).toInt().coerceAtLeast(1),
                        (info.size.height * 520L / longest).toInt().coerceAtLeast(1)
                    )
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    val image = bitmap
    if (image != null) Image(image, description, modifier, contentScale = scale)
    else Box(modifier.background(StudioColors.surfaceVariant), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Image, description, tint = StudioColors.onSurfaceVariant)
    }
}

@Composable
private fun StudioPlayer(path: String, modifier: Modifier) {
    key(path) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                VideoView(context).apply {
                    setMediaController(MediaController(context).also { it.setAnchorView(this) })
                    setVideoPath(path)
                    setOnPreparedListener { seekTo(1) }
                }
            },
            onReset = null,
            onRelease = { it.stopPlayback() }
        )
    }
}

@Composable
private fun ModelsPageKarma(state: QwenUiState, viewModel: QwenViewModel, onAdvanced: () -> Unit) {
    val context = LocalContext.current
    val downloads by ModelDownloadManager.state.collectAsStateWithLifecycle()
    val prefs = remember(context) { HubPreferences.get(context) }
    val hubSettings by prefs.settings.collectAsStateWithLifecycle()
    val source = hubSettings.mode
    val id = "builtin-video:wan22"
    val active = downloads.active?.takeIf { it.id == id }
    val queued = downloads.isPendingOrActive(id)
    val ready = state.wanModelStatus?.ready == true
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val notify = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isNotEmpty()) {
            notify()
            viewModel.importWanModels(files)
        }
    }
    Panel {
        Text("WAN 2.2 Turbo", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(if (ready) "Prêt à générer sans Internet" else "5,92 Go à installer une fois")
        if (active != null) {
            LinearProgressIndicator(progress = { active.fraction }, modifier = Modifier.fillMaxWidth())
            Text("${(active.fraction * 100).toInt()} % · ${active.file}", style = MaterialTheme.typography.bodySmall)
        }
        if (queued) {
            OutlinedButton(onClick = { ModelDownloadManager.cancelQueued(id) }) { Text("Mettre en pause") }
        } else if (ready) {
            Text(if (state.wanModelStatus?.verified == true) "Fichiers vérifiés" else "Vérification d’intégrité disponible",
                style = MaterialTheme.typography.bodySmall, color = StudioColors.secondary)
            if (state.wanModelStatus?.verified != true) {
                OutlinedButton(viewModel::verifyWanModels, enabled = state.activeTask == null) { Text("Vérifier les fichiers") }
                OutlinedButton(onClick = { notify(); viewModel.downloadWanModels() }, enabled = state.activeTask == null) {
                    Text("Réparer le pack WAN")
                }
                OutlinedButton(onClick = { importPicker.launch(arrayOf("*/*")) }, enabled = state.activeTask == null) {
                    Text("Importer les fichiers WAN")
                }
            }
        } else {
            Button(
                onClick = { notify(); viewModel.downloadWanModels() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Télécharger ou reprendre WAN") }
            OutlinedButton(onClick = { importPicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text("Importer les fichiers WAN")
            }
        }
        downloads.lastError?.let { Text(it, color = StudioColors.error, style = MaterialTheme.typography.bodySmall) }
    }
    Panel {
        Text("Source du téléchargement", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(HubMirrorMode.Official to "Hugging Face", HubMirrorMode.HfMirror to "Miroir HF").forEach { (mode, label) ->
                FilterChip(selected = source == mode, enabled = !queued,
                    onClick = {
                        prefs.update { it.copy(mode = mode) }
                    },
                    label = { Text(label) })
            }
        }
        Text("Si un téléchargement bloque, change de source ou importe les trois fichiers d’origine.",
            style = MaterialTheme.typography.bodySmall, color = StudioColors.onSurfaceVariant)
    }
    OutlinedButton(onAdvanced) { Text("Catalogue de modèles avancé") }
}

@Composable
private fun SettingsPageKarma(onAdvanced: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var measurementMessage by remember { mutableStateOf<String?>(null) }
    val exportMeasurements = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            measurementMessage = try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter(Charsets.UTF_8).use {
                        it.write(KarmaMeasurements.history(context).toString(2))
                    }
                }
                "Mesures enregistrées."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "Impossible d’enregistrer les mesures."
            }
        }
    }
    Panel {
        Text("Mesures locales", style = MaterialTheme.typography.titleMedium)
        Text("Les rendus et exports enregistrent leur durée, la mémoire observée et l’état thermique.")
        val reports = remember(context) { KarmaMeasurements.count(context) }
        Text(if (reports == 0) "Historique vide" else "$reports mesures enregistrées",
            style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { exportMeasurements.launch("KARMA-mesures.json") }) {
            Text("Exporter les mesures")
        }
        measurementMessage?.let { Text(it) }
    }
    Panel {
        Text("Calcul sur le téléphone", style = MaterialTheme.typography.titleMedium)
        Text("WAN génère sans compte, sans clé API et sans connexion une fois le moteur installé.")
        Text("Sur Dimensity 9300+, le mode CPU évite les blocages OpenCL du GPU.")
    }
    Panel {
        Text("Autres outils", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = {
            context.startActivity(Intent().setClassName(context, "ai.karma.video.MainActivity")
                .putExtra("karma_montage", true))
        }) { Text("Assembler des vidéos hors ligne") }
        OutlinedButton(onAdvanced) { Text("Ouvrir les outils avancés") }
    }
}

private suspend fun Context.prepareMp4(video: VideoItem): File = withContext(Dispatchers.IO) {
    val source = File(video.videoPath)
    check(source.isFile && source.length() > 0) { "Le fichier vidéo n’est plus disponible." }
    if (source.extension.equals("mp4", true)) return@withContext source
    val cached = File(MediaExportBridge.exportDir(this@prepareMp4), "${source.nameWithoutExtension}_${source.lastModified()}_v2.mp4")
    if (cached.isFile && cached.length() > 0) cached
    else MediaExportBridge.exportWebmToMp4(this@prepareMp4, source, cached)
}

private fun Context.copyToUri(source: File, target: Uri) {
    val output = contentResolver.openOutputStream(target) ?: error("Enregistrement impossible.")
    output.use { destination -> source.inputStream().use { it.copyTo(destination) } }
}

@android.annotation.TargetApi(29)
private fun Context.saveVideoToGallery(source: File, id: String) {
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "KARMA-$id.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/KARMA")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val item = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("La galerie ne peut pas créer le fichier.")
    try {
        copyToUri(source, item)
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        check(contentResolver.update(item, values, null, null) == 1) { "La galerie ne peut pas publier le fichier." }
    } catch (error: Exception) {
        runCatching { contentResolver.delete(item, null, null) }
        throw error
    }
}
