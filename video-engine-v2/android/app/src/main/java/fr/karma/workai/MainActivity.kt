package fr.karma.workai

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * KARMA VIDEO ENGINE V2 — app Android zéro dépendance, Xiaomi 14T Pro.
 *
 * Ce que l'app fait seule : histoire, storyboard, prompts copiables,
 * tableau de bord moteurs honnête, import de fichiers, statistiques locales,
 * préparation de publication.
 * Ce qui se fait dans LoreMotion (gratuit, 1 pub par rendu, aucune API) :
 * l'animation MiniMax H3 / LTX 2.5. L'app ouvre le site, l'utilisateur rend,
 * télécharge, puis importe les clips ici. Le montage final MP4 se fait avec
 * le core PC (FFmpeg) ou le montage web KARMA ONE existant.
 */
class MainActivity : Activity() {

    private val bg = Color.parseColor("#0B0F14")
    private val card = Color.parseColor("#141B24")
    private val green = Color.parseColor("#2ECC71")
    private val textColor = Color.parseColor("#E8EEF4")
    private val muted = Color.parseColor("#9FB0C1")

    private lateinit var idee: EditText
    private lateinit var typeSpinner: Spinner
    private lateinit var styleSpinner: Spinner
    private lateinit var dureeSpinner: Spinner
    private lateinit var formatSpinner: Spinner
    private lateinit var sortie: TextView
    private var scenes: List<Core.Scene> = emptyList()
    private var clipImporte: Uri? = null
    private var clipNom: String = ""

    private inner class Db(ctx: Context) :
        SQLiteOpenHelper(ctx, "karma-video-v2.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE evenements(id INTEGER PRIMARY KEY, ts INTEGER, type TEXT, detail TEXT)")
        }
        override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}
    }
    private lateinit var db: Db

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db(this)
        construireUi()
    }

    private fun journal(type: String, detail: String) {
        db.writableDatabase.execSQL(
            "INSERT INTO evenements(ts,type,detail) VALUES(?,?,?)",
            arrayOf(System.currentTimeMillis(), type, detail))
    }

    private fun titre(texte: String) = TextView(this).apply {
        text = texte; textSize = 20f; setTextColor(green)
        setPadding(0, 36, 0, 12)
    }

    private fun bouton(texte: String, action: () -> Unit) = Button(this).apply {
        text = texte; textSize = 17f; minHeight = 140
        setOnClickListener { action() }
    }

    private fun spinner(options: List<String>) = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity,
            android.R.layout.simple_spinner_dropdown_item, options)
        setBackgroundColor(card); minimumHeight = 120
    }

    private fun construireUi() {
        val racine = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg); setPadding(40, 48, 40, 48)
        }
        racine.addView(TextView(this).apply {
            text = "KARMA VIDEO ENGINE V2"; textSize = 26f
            setTextColor(textColor); gravity = Gravity.CENTER
        })
        racine.addView(TextView(this).apply {
            text = "Prompt → dessin animé / clip musical. Zero cost : seuls les " +
                "moteurs gratuits confirmés sont proposés. L'animation se rend " +
                "dans LoreMotion (gratuit, 1 pub par rendu), l'app prépare tout " +
                "et importe les clips."
            textSize = 15f; setTextColor(muted); setPadding(0, 16, 0, 8)
        })

        racine.addView(titre("1. Ton idée"))
        idee = EditText(this).apply {
            hint = "Ex. : un chanteur voyage en chantant avec un bourdon"
            setTextColor(textColor); setHintTextColor(muted)
            setBackgroundColor(card); minLines = 2; textSize = 17f
        }
        racine.addView(idee)
        typeSpinner = spinner(listOf("Dessin animé", "Clip musical"))
        styleSpinner = spinner(Core.styles.map { it.first })
        dureeSpinner = spinner(listOf("15 s", "30 s", "60 s", "90 s"))
        formatSpinner = spinner(listOf("Vertical 9:16 (TikTok/Reels/Shorts)",
                                       "Horizontal 16:9 (YouTube)"))
        racine.addView(typeSpinner); racine.addView(styleSpinner)
        racine.addView(dureeSpinner); racine.addView(formatSpinner)

        racine.addView(titre("2. Storyboard et prompts"))
        racine.addView(bouton("Générer le storyboard") { genererStoryboard() })
        sortie = TextView(this).apply {
            textSize = 15f; setTextColor(textColor); setPadding(0, 16, 0, 16)
            setTextIsSelectable(true)
        }
        racine.addView(sortie)
        racine.addView(bouton("Copier le prompt de la scène 1") {
            if (scenes.isEmpty()) toast("Génère d'abord le storyboard.")
            else copier(scenes[0].prompt, "Prompt scène 1 copié.")
        })
        racine.addView(bouton("Ouvrir LoreMotion (rendu gratuit)") {
            journal("loremotion", "ouverture")
            startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://loremotion.com/generate/")))
            toast("Choisis MiniMax H3 ou LTX 2.5 gratuits. Modèles à crédits : interdits.")
        })

        racine.addView(titre("3. Importer tes fichiers"))
        racine.addView(bouton("Importer une image de personnage") { choisir("image/*", 11) })
        racine.addView(bouton("Importer un clip MP4 rendu") { choisir("video/*", 12) })
        racine.addView(bouton("Importer une chanson (audio)") { choisir("audio/*", 13) })
        racine.addView(bouton("Télécharger le clip importé (copie dans Téléchargements)") {
            exporterClip()
        })

        racine.addView(titre("4. Moteurs (état honnête)"))
        racine.addView(bouton("Voir le tableau de bord moteurs") {
            sortie.text = Core.moteurs.joinToString("\n\n") {
                "[${it.statut}] ${it.nom}\n${it.note}" }
            toast("Tableau de bord affiché ci-dessus.")
        })
        racine.addView(bouton("Statistiques locales") {
            val c = db.readableDatabase.rawQuery(
                "SELECT type, COUNT(*) FROM evenements GROUP BY type", null)
            val lignes = mutableListOf<String>()
            while (c.moveToNext()) lignes.add("${c.getString(0)} : ${c.getInt(1)}")
            c.close()
            sortie.text = if (lignes.isEmpty()) "Aucune activité enregistrée pour l'instant."
                          else "Activité locale réelle :\n" + lignes.joinToString("\n")
        })

        racine.addView(titre("5. Préparer la publication (sans publier)"))
        racine.addView(bouton("Préparer titre + hashtags et copier") {
            val texteIdee = idee.text.toString().ifBlank { "Nouvelle vidéo KARMA" }
            val pub = Core.publication(texteIdee.take(60), texteIdee,
                typeSpinner.selectedItemPosition == 1)
            sortie.text = pub + "\n\nRien n'est publié : validation d'Eric-James d'abord."
            copier(pub, "Publication préparée et copiée.")
            journal("publication_prep", texteIdee.take(60))
        })

        setContentView(ScrollView(this).apply { addView(racine) })
    }

    private fun genererStoryboard() {
        val texteIdee = idee.text.toString().trim()
        if (texteIdee.isEmpty()) { toast("Écris d'abord ton idée."); return }
        val duree = listOf(15, 30, 60, 90)[dureeSpinner.selectedItemPosition]
        scenes = Core.storyboard(texteIdee, typeSpinner.selectedItemPosition == 1,
            styleSpinner.selectedItemPosition, duree,
            formatSpinner.selectedItemPosition == 0)
        sortie.text = scenes.joinToString("\n\n") { s ->
            "Scène ${s.numero} (${s.type}) — moteur : ${s.moteur}\n" +
            "${s.description}\nPrompt : ${s.prompt}" }
        journal("storyboard", "$texteIdee | ${scenes.size} scènes")
        toast("Storyboard prêt : ${scenes.size} scènes.")
    }

    private fun choisir(mime: String, code: Int) {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = mime
        }, code)
    }

    @Deprecated("API simple zéro dépendance")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) {
            toast("Import annulé."); return
        }
        val nom = nomFichier(uri)
        val quoi = when (requestCode) {
            11 -> "Image de personnage"; 12 -> "Clip MP4"; else -> "Chanson"
        }
        if (requestCode == 12) { clipImporte = uri; clipNom = nom }
        journal("import", "$quoi : $nom")
        sortie.text = "$quoi importé : $nom\n" +
            when (requestCode) {
                11 -> "Utilise-la comme image de départ dans LoreMotion pour garder le personnage fidèle."
                12 -> "Clip prêt. Le montage final se fait avec le core PC (FFmpeg) ; tu peux aussi le télécharger ci-dessous."
                else -> "Chanson prête pour la synchronisation au montage."
            }
        toast("$quoi importé : $nom")
    }

    private fun nomFichier(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
            null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0) ?: "fichier"
        }
        return uri.lastPathSegment ?: "fichier"
    }

    private fun exporterClip() {
        val uri = clipImporte
        if (uri == null) { toast("Importe d'abord un clip MP4."); return }
        try {
            val nom = clipNom.ifBlank { "karma-clip.mp4" }
            val valeurs = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, nom)
                put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
            }
            val dest = contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, valeurs)
                ?: throw IllegalStateException("insertion refusée")
            contentResolver.openInputStream(uri)?.use { entree ->
                contentResolver.openOutputStream(dest)?.use { sortieFlux ->
                    entree.copyTo(sortieFlux)
                }
            }
            journal("export", nom)
            toast("Clip copié dans Téléchargements : $nom")
        } catch (e: Exception) {
            toast("Échec de la copie : ${e.message}")
        }
    }

    private fun copier(texte: String, message: String) {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("KARMA", texte))
        toast(message)
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
