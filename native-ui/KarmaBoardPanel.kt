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
    onGenerate: (String) -> String?,
    onCancel: (String) -> Unit,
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
    fun generate(index: Int): Boolean {
        error = null
        val id = onGenerate(shot.poses[index] +
            " Une seule illustration indépendante, pas de cases multiples, pas de texte, pas de bordure.")
        if (id == null) {
            error = "Le moteur d’images local n’est pas prêt. Vérifie le modèle sélectionné et ses réglages dans Créer une image."
            return false
        }
        setId(index, id)
        return true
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
    Button(
        onClick = {
            for (index in 0..2) {
                if (paths[index] == null && !generate(index)) break
            }
        },
        enabled = !busy && !pending && complete < 3,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(if (complete == 0) "Générer la planche automatiquement" else "Compléter les cases manquantes")
    }
    if (pending) OutlinedButton(
        onClick = {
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
                    OutlinedButton(onClick = { generate(index) }, enabled = !busy && !pending,
                        modifier = Modifier.fillMaxWidth()) { Text("Générer cette case") }
                }
            }
        }
    }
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
