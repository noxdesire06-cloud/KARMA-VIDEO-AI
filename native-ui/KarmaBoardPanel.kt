package com.tiggy.qwenimage.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tiggy.qwenimage.data.ClipShot
import com.tiggy.qwenimage.data.GenerationJob
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val captions = listOf("Début", "Geste", "Fin")

/** One board is three real image jobs, never a flattened image sent to the video engine. */
@Composable
internal fun KarmaBoardPanel(
    shot: ClipShot,
    jobs: List<GenerationJob>,
    busy: Boolean,
    referenceSupported: Boolean,
    onGenerate: (String, String?) -> String?,
    onCancel: (String) -> Unit,
    onMontage: (List<Uri>) -> Unit,
    onAnimate: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("karma_boards", Context.MODE_PRIVATE) }
    val key = remember(shot) {
        MessageDigest.getInstance("SHA-256").digest(
            (shot.cue.startMs.toString() + "\n" + shot.poses.joinToString("\n")).toByteArray()
        ).joinToString("") { "%02x".format(it) }
    }
    var ids by remember(key) {
        mutableStateOf(prefs.getString(key, "").orEmpty().split('|').let { saved ->
            List(3) { saved.getOrNull(it).orEmpty() }
        })
    }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var automaticJob by remember(key) { mutableStateOf<String?>(null) }
    val cases = ids.map { id -> jobs.firstOrNull { it.id == id } }
    val paths = cases.map { job ->
        job?.takeIf { it.state == "done" }?.outputPath?.takeIf { File(it).isFile }
    }
    val pending = cases.any { it?.state == "queued" || it?.state == "running" }
    val complete = paths.count { it != null }

    fun setId(index: Int, id: String) {
        ids = ids.toMutableList().apply { set(index, id) }
        prefs.edit().putString(key, ids.joinToString("|")).apply()
    }
    fun generate(index: Int): String? {
        error = null
        val reference = if (index > 0 && referenceSupported) paths[0] else null
        if (index > 0 && referenceSupported && reference == null) {
            error = "Génère d’abord la première case pour conserver le personnage."
            return null
        }
        val instruction = if (reference != null)
            " À partir de l’image de référence, conserve exactement le visage, les vêtements, le décor et l’éclairage. Modifie uniquement la pose et le geste demandés."
            else ""
        val id = onGenerate(shot.poses[index] + instruction +
            " Une seule illustration indépendante, pas de cases multiples, pas de texte, pas de bordure.", reference)
        if (id == null) {
            error = "La génération a été refusée. Vérifie le modèle d’images local et ses réglages."
            return null
        }
        setId(index, id)
        return id
    }

    // Wait for the actual result, not a timer or a filename guess. In reference mode
    // cases 2 and 3 use the first successful image, avoiding cumulative visual drift.
    LaunchedEffect(automaticJob, jobs, busy) {
        val current = automaticJob ?: return@LaunchedEffect
        val job = jobs.firstOrNull { it.id == current } ?: return@LaunchedEffect
        when (job.state) {
            "done" -> if (!busy) {
                if (job.outputPath?.let { File(it).isFile } != true) {
                    automaticJob = null
                    error = "Le moteur a terminé sans image lisible. Vérifie le résultat avant de reprendre."
                } else {
                    val next = paths.indexOfFirst { it == null }
                    automaticJob = if (next >= 0) generate(next) else null
                }
            }
            "failed", "cancelled" -> {
                automaticJob = null
                error = job.error ?: "Génération arrêtée ; complète les cases restantes."
            }
        }
    }

    var exportPaths by remember { mutableStateOf<List<String>>(emptyList()) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val snapshot = exportPaths
        if (uri != null && snapshot.size == 3) scope.launch {
            saving = true
            try {
                withContext(Dispatchers.IO) { writeBoard(context, snapshot, uri) }
                error = "Planche PNG enregistrée. Les trois cases originales restent indépendantes."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.localizedMessage ?: "Enregistrement de la planche impossible."
            } finally { saving = false }
        }
    }

    Text("Planche illustrée · $complete/3 cases", style = MaterialTheme.typography.titleMedium)
    Text(if (referenceSupported) "Continuité visuelle : la première case sert de référence aux suivantes."
        else "Ce modèle crée les cases indépendamment. Un modèle Qwen compatible édition permet de reprendre la première image.",
        style = MaterialTheme.typography.bodySmall)
    Button(
        onClick = {
            val next = paths.indexOfFirst { it == null }
            if (next >= 0) automaticJob = generate(next)
        },
        enabled = !busy && !pending && automaticJob == null && complete < 3,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(if (complete == 0) "Générer la planche automatiquement" else "Compléter les cases manquantes")
    }
    if (pending || automaticJob != null) OutlinedButton(
        onClick = {
            automaticJob = null
            cases.filterNotNull().filter { it.state in setOf("queued", "running") }.forEach { onCancel(it.id) }
        }, modifier = Modifier.fillMaxWidth()
    ) { Text("Arrêter cette planche") }

    cases.forEachIndexed { index, job ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Case ${index + 1} · ${captions[index]}", style = MaterialTheme.typography.labelLarge)
                val path = paths[index]
                if (path != null) {
                    StudioImage(Uri.fromFile(File(path)), captions[index],
                        Modifier.fillMaxWidth().height(220.dp), ContentScale.Fit)
                    OutlinedButton(onClick = { onAnimate(path) }, enabled = !busy && !pending,
                        modifier = Modifier.fillMaxWidth()) { Text("Animer cette case") }
                } else {
                    val status = when (job?.state) {
                        "queued" -> "En attente"
                        "running" -> "Génération en cours · ${job.progress}%"
                        "failed" -> job.error ?: "Échec de génération"
                        "cancelled" -> "Annulée"
                        else -> "À illustrer"
                    }
                    Text(status, style = MaterialTheme.typography.bodyMedium)
                    if (job?.state == "running") LinearProgressIndicator(Modifier.fillMaxWidth())
                    OutlinedButton(onClick = { generate(index) }, enabled = !busy && !pending && automaticJob == null &&
                        (index == 0 || !referenceSupported || paths[0] != null),
                        modifier = Modifier.fillMaxWidth()) { Text("Générer cette case") }
                }
            }
        }
    }
    if (complete == 3) OutlinedButton(
        onClick = { onMontage(paths.filterNotNull().map { Uri.fromFile(File(it)) }) },
        enabled = !busy && !saving, modifier = Modifier.fillMaxWidth()
    ) { Text("Monter les 3 cases dans l’ordre") }
    if (complete == 3) OutlinedButton(
        onClick = {
            exportPaths = paths.filterNotNull()
            save.launch("KARMA-planche-${key.take(8)}.png")
        }, enabled = !saving, modifier = Modifier.fillMaxWidth()
    ) { Text("Enregistrer la planche PNG") }
    error?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

private fun writeBoard(context: Context, paths: List<String>, target: Uri) {
    require(paths.size == 3)
    val width = 512
    val cellHeight = 768
    val gutter = 12
    val board = Bitmap.createBitmap(width + gutter * 2, cellHeight * 3 + gutter * 4, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(board)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paths.forEachIndexed { index, path ->
            val image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                val targetSize = minOf(longest, 1024)
                decoder.setTargetSize((info.size.width.toLong() * targetSize / longest).toInt().coerceAtLeast(1),
                    (info.size.height.toLong() * targetSize / longest).toInt().coerceAtLeast(1))
            }
            try {
                val scale = minOf(width.toFloat() / image.width, cellHeight.toFloat() / image.height)
                val w = image.width * scale
                val h = image.height * scale
                val left = gutter + (width - w) / 2
                val top = gutter + index * (cellHeight + gutter) + (cellHeight - h) / 2
                canvas.drawBitmap(image, null, RectF(left, top, left + w, top + h), paint)
            } finally { image.recycle() }
        }
        context.contentResolver.openOutputStream(target, "w")?.use {
            check(board.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Export PNG impossible." }
        } ?: error("Destination inaccessible.")
    } finally { board.recycle() }
}
