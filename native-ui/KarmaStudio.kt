package com.tiggy.qwenimage.ui

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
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
import com.tiggy.qwenimage.data.ModelDownloadManager
import com.tiggy.qwenimage.data.VideoItem
import com.tiggy.qwenimage.engine.MediaExportBridge
import com.tiggy.qwenimage.engine.WanBoard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val StudioColors = darkColorScheme(
    primary = Color(0xFFD3C5FF), onPrimary = Color(0xFF201347),
    secondary = Color(0xFF91EAD5), tertiary = Color(0xFF91EAD5),
    background = Color(0xFF10101A), onBackground = Color(0xFFF6F1FF),
    surface = Color(0xFF1B1B2A), onSurface = Color(0xFFF6F1FF),
    surfaceVariant = Color(0xFF29283B), onSurfaceVariant = Color(0xFFCCC5DC),
    outline = Color(0xFF8D829C), outlineVariant = Color(0xFF403A53)
)

private enum class StudioTab(val title: String, val icon: ImageVector) {
    Create("Créer", Icons.Outlined.AutoAwesome),
    Projects("Mes projets", Icons.Outlined.FolderOpen),
    Results("Mes créations", Icons.Outlined.VideoLibrary),
    Settings("Paramètres", Icons.Outlined.Settings),
    Models("Modèles", Icons.Outlined.Storage)
}

@Composable
fun KarmaStudio(state: QwenUiState, viewModel: QwenViewModel, advanced: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(StudioTab.Create) }
    val savedBoard by viewModel.karmaBoard.collectAsStateWithLifecycle()
    val projects by viewModel.karmaProjects.collectAsStateWithLifecycle()
    var endPhoto by rememberSaveable { mutableStateOf<Uri?>(null) }
    val board = savedBoard?.takeIf {
        it.reference == state.videoSettings.inputImageUri &&
            it.prompt == state.videoSettings.prompt && it.endReference == endPhoto
    }
    var consent by remember { mutableStateOf(false) }
    var editingBoard by rememberSaveable { mutableStateOf(false) }
    var approvingId by rememberSaveable { mutableStateOf<String?>(null) }
    val task = state.videoTask
    val boardVideo = board?.takeIf { it.isLtx }?.let { project ->
        state.videoGallery.firstOrNull { it.id == "ltx-${project.directory.name}" }
    }
    val pendingClip = board?.pendingLtxClip
    val showingReview = tab == StudioTab.Create && board != null && !editingBoard
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var pendingLegacySave by rememberSaveable { mutableStateOf<String?>(null) }
    val legacySave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val file = pendingLegacySave?.let(::File)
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
    val exportVideo: (VideoItem) -> Unit = { video ->
        if (!exporting) {
            exporting = true
            scope.launch {
                try {
                    val file = context.prepareMp4(video)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        withContext(Dispatchers.IO) { context.saveVideoToGallery(file, video.id) }
                        message = "MP4 enregistré dans Films / KARMA."
                    } else {
                        pendingLegacySave = file.absolutePath
                        legacySave.launch("KARMA-${video.id}.mp4")
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    message = error.localizedMessage ?: "Impossible d’exporter ce clip."
                } finally {
                    exporting = false
                }
            }
        }
    }
    val openVideo: (String) -> Unit = { videoId ->
        selectedId = videoId
        tab = StudioTab.Results
    }
    val startNew: () -> Unit = {
        endPhoto = null
        editingBoard = false
        selectedId = null
        viewModel.setVideoInputImage(null)
        viewModel.setVideoPrompt("")
        tab = StudioTab.Create
    }
    LaunchedEffect(approvingId, task.running, task.resultPath, task.error, boardVideo) {
        val id = approvingId
        if (id != null && !task.running) {
            if (boardVideo != null && boardVideo.id == id && task.resultPath == boardVideo.videoPath) {
                if (tab == StudioTab.Create) openVideo(id)
                approvingId = null
            } else if (task.error != null) {
                approvingId = null
            }
        }
    }
    LaunchedEffect(tab, savedBoard) {
        if (tab == StudioTab.Projects) viewModel.refreshKarmaProjects()
    }
    BackHandler(enabled = showAdvanced || tab != StudioTab.Create || editingBoard) {
        when {
            showAdvanced -> showAdvanced = false
            selectedId != null -> selectedId = null
            tab == StudioTab.Create && editingBoard -> editingBoard = false
            tab == StudioTab.Models -> tab = StudioTab.Settings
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

    val selected = state.videoGallery.firstOrNull { it.id == selectedId }
    MaterialTheme(colorScheme = StudioColors) {
        Scaffold(
            containerColor = StudioColors.background,
            bottomBar = {
                Column {
                    if ((tab == StudioTab.Create && state.videoSettings.inputImageUri != null) ||
                        (tab == StudioTab.Results && selected != null) || (tab == StudioTab.Create && task.running)
                    ) {
                        Surface(color = StudioColors.background, modifier = Modifier.fillMaxWidth()) {
                            Box(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                                    if (tab == StudioTab.Results && selected != null) {
                                        Button(
                                            onClick = { exportVideo(selected) }, enabled = !exporting,
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                                        ) { Text(if (exporting) "Enregistrement…" else "Enregistrer dans la galerie") }
                                    } else if (editingBoard && board != null && !task.running) {
                                        Button(
                                            onClick = {
                                                focus.clearFocus()
                                                keyboard?.hide()
                                                editingBoard = false
                                            },
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                                        ) { Text("Revenir à la planche") }
                                    } else {
                                        CreateControls(
                                            state, viewModel,
                                            pending = showingReview && pendingClip != null,
                                            saved = boardVideo.takeIf { showingReview },
                                            onRequest = {
                                                focus.clearFocus()
                                                keyboard?.hide()
                                                consent = true
                                            },
                                            onKeep = {
                                                approvingId = board?.let { "ltx-${it.directory.name}" }
                                                viewModel.keepKarmaLtxBoard()
                                            },
                                            onResults = openVideo
                                        )
                                    }
                                }
                            }
                        }
                    }
                    NavigationBar(containerColor = StudioColors.surface, tonalElevation = 0.dp) {
                        StudioTab.entries.filter { it != StudioTab.Models }.forEach { item ->
                            NavigationBarItem(
                                selected = tab == item || (item == StudioTab.Settings && tab == StudioTab.Models),
                                onClick = { tab = item; selectedId = null },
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
            Column(
                Modifier.fillMaxSize().padding(insets).imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                key(tab, selected?.id, showingReview, board?.directory?.name.takeIf { showingReview }) {
                    Column(
                        Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f)
                            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Spacer(Modifier.height(2.dp))
                        StudioTitle(tab)
                        when (tab) {
                            StudioTab.Create -> CreatePage(
                                state, viewModel, board.takeIf { showingReview },
                                onPhotoChanged = { endPhoto = null },
                                onEdit = { editingBoard = true },
                                onMessage = { message = it }
                            )
                            StudioTab.Projects -> ProjectList(projects, state.activeTask == null) { project ->
                                viewModel.openKarmaProject(project)
                                endPhoto = project.endReference
                                editingBoard = false
                                tab = StudioTab.Create
                            }
                            StudioTab.Results -> ResultsPage(
                                state, selected, exporting, onSelect = { selectedId = it },
                                onCreate = startNew, onExport = exportVideo
                            )
                            StudioTab.Models -> ModelsPageKarma(state, viewModel) { showAdvanced = true }
                            StudioTab.Settings -> SettingsPageKarma(
                                onModels = { tab = StudioTab.Models },
                                onImages = {
                                    viewModel.setDomain(AppDomain.ImageStudio)
                                    showAdvanced = true
                                },
                                onAdvanced = { showAdvanced = true }
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
        if (consent) {
            AlertDialog(
                onDismissRequest = { consent = false },
                title = { Text("Envoyer la photo à LTX ?") },
                text = { Text("Ta photo et ta description seront envoyées à LTX sur Hugging Face. L’aperçu utilise le quota gratuit.") },
                confirmButton = {
                    TextButton(onClick = { consent = false; editingBoard = false; viewModel.prepareKarmaLtxBoard() }) { Text("Envoyer et générer") }
                },
                dismissButton = { TextButton(onClick = { consent = false }) { Text("Annuler") } }
            )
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
private fun StudioTitle(tab: StudioTab) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("KARMA", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black, color = StudioColors.primary, modifier = Modifier.weight(1f))
            if (tab == StudioTab.Create) {
                Text("LTX · En ligne", color = StudioColors.secondary, style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(
            when (tab) {
                StudioTab.Create -> "Anime ta photo"
                StudioTab.Projects -> "Mes projets"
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
    board: WanBoard?,
    onPhotoChanged: () -> Unit,
    onEdit: () -> Unit,
    onMessage: (String) -> Unit
) {
    val settings = state.videoSettings
    val task = state.videoTask
    val allowEdit = state.activeTask == null
    val focus = LocalFocusManager.current
    var selectedPose by rememberSaveable { mutableIntStateOf(-1) }
    val posePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.replaceKarmaPose(selectedPose, uri)
        selectedPose = -1
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onPhotoChanged()
            viewModel.setVideoInputImage(uri)
        }
    }
    val choosePhoto = { photoPicker.launch(arrayOf("image/*")) }
    val photo = settings.inputImageUri
    when {
        board != null -> Panel {
            Text("Planche d’animation", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            board.poses.chunked(2).forEachIndexed { row, poses ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    poses.forEachIndexed { column, file ->
                        val index = row * 2 + column
                        Column(Modifier.weight(1f)) {
                            StudioImage(
                                Uri.fromFile(file), "Pose ${index + 1}",
                                Modifier.fillMaxWidth().height(104.dp), ContentScale.Fit
                            )
                            if (!board.isLtx) {
                                TextButton(
                                    onClick = { selectedPose = index; posePicker.launch(arrayOf("image/*")) },
                                    enabled = allowEdit
                                ) { Text("Changer la pose ${index + 1}") }
                            }
                        }
                    }
                }
            }
            board.pendingLtxClip?.let { clip ->
                StudioPlayer(clip.absolutePath, Modifier.fillMaxWidth().height(188.dp))
            }
            TextButton(onClick = onEdit, enabled = allowEdit) { Text("Modifier la photo ou le mouvement") }
        }
        photo == null -> Panel {
            Text("Photo de départ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Button(
                onClick = choosePhoto, enabled = allowEdit,
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
            ) {
                Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Choisir une photo")
            }
        }
        else -> {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StudioImage(photo, "Photo de départ", Modifier.size(width = 62.dp, height = 72.dp), ContentScale.Crop)
                    Column(Modifier.weight(1f)) {
                        Text("Photo de départ", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = choosePhoto, enabled = allowEdit) { Text("Changer la photo") }
                    }
                    IconButton(onClick = { onPhotoChanged(); viewModel.setVideoInputImage(null) }, enabled = allowEdit) {
                        Icon(Icons.Outlined.Close, "Retirer la photo")
                    }
                }
            }
            Panel {
                OutlinedTextField(
                    value = settings.prompt, onValueChange = viewModel::setVideoPrompt, enabled = allowEdit,
                    modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
                    label = { Text("Décris le mouvement") },
                    placeholder = { Text("Ex. Il se lève et commence à danser.") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    shape = RoundedCornerShape(16.dp)
                )
            }
        }
    }
    if (!task.running && task.error != null) {
        Text(task.error.take(240), color = StudioColors.error)
        if (task.error.length > 240) {
            TextButton(onClick = { onMessage(task.error) }) { Text("Voir l’erreur") }
        }
    }
}

@Composable
private fun CreateControls(
    state: QwenUiState,
    viewModel: QwenViewModel,
    pending: Boolean,
    saved: VideoItem?,
    onRequest: () -> Unit,
    onKeep: () -> Unit,
    onResults: (String) -> Unit
) {
    val task = state.videoTask
    if (task.running) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(task.status, modifier = Modifier.weight(1f))
            if (task.status != "Import de la pose" && task.status != "Enregistrement de la création") {
                TextButton(viewModel::cancelVideoGeneration) { Text("Arrêter") }
            }
        }
        return
    }
    Button(
        onClick = when {
            pending -> onKeep
            saved != null -> { { onResults(saved.id) } }
            else -> onRequest
        },
        enabled = state.activeTask == null && (pending || saved != null || state.videoSettings.prompt.isNotBlank()),
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
    ) {
        Text(when {
            pending -> "Valider la vidéo"
            saved != null -> "Ouvrir la vidéo"
            else -> "Générer l’aperçu"
        }, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProjectList(projects: List<WanBoard>, enabled: Boolean, onOpen: (WanBoard) -> Unit) {
    if (projects.isEmpty()) Panel { Text("Les planches calculées apparaîtront ici.") }
    projects.forEach { project ->
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioImage(Uri.fromFile(project.poses.first()), null,
                    Modifier.size(width = 64.dp, height = 76.dp), ContentScale.Crop)
                Text(project.prompt, modifier = Modifier.weight(1f), maxLines = 3)
                TextButton(onClick = { onOpen(project) }, enabled = enabled) { Text("Ouvrir") }
            }
        }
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
            Text(selected.prompt, style = MaterialTheme.typography.titleMedium)
            StudioPlayer(selected.videoPath, Modifier.fillMaxWidth().height(280.dp))
            Text(videoDetails(selected), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onCreate, enabled = !exporting && state.activeTask == null) {
                Text("Créer une autre vidéo")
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
private fun StudioImage(uri: Uri?, description: String?, modifier: Modifier, scale: ContentScale) {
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
        var player by remember { mutableStateOf<VideoView?>(null) }
        var ready by remember { mutableStateOf(false) }
        var showPlay by remember { mutableStateOf(true) }
        Box(modifier, contentAlignment = Alignment.Center) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    VideoView(context).apply {
                        setMediaController(MediaController(context).also { it.setAnchorView(this) })
                        setOnPreparedListener {
                            seekTo(1)
                            ready = true
                        }
                        setOnCompletionListener { showPlay = true }
                        setVideoPath(path)
                        player = this
                    }
                },
                onReset = null,
                onRelease = { it.stopPlayback() }
            )
            if (ready && showPlay) {
                FilledTonalButton(onClick = {
                    player?.start()
                    showPlay = false
                }) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Lire la vidéo")
                }
            }
        }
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
private fun SettingsPageKarma(onModels: () -> Unit, onImages: () -> Unit, onAdvanced: () -> Unit) {
    val context = LocalContext.current
    Panel {
        Text("Connexion et fichiers", style = MaterialTheme.typography.titleMedium)
        Text("LTX nécessite une connexion et utilise une file gratuite à quota limité. Les projets et l’export MP4 restent accessibles hors ligne.")
    }
    Panel {
        Text("Autres outils", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = {
            context.startActivity(Intent().setClassName(context, "ai.karma.video.MainActivity")
                .putExtra("karma_montage", true))
        }) { Text("Assembler des vidéos hors ligne") }
        OutlinedButton(onImages) { Text("Créer une image sur le téléphone") }
        OutlinedButton(onModels) { Text("Modèles") }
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
