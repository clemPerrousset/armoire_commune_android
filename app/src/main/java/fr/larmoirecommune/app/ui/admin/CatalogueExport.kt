package fr.larmoirecommune.app.ui.admin

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import fr.larmoirecommune.app.repository.AdminRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Catalogue complet des objets en PDF (généré par le serveur : une section par catégorie, chaque objet une seule fois),
 * envoyé depuis l'application e-mail du téléphone à l'adresse de contact de l'association.
 */
object CatalogueExport {
    private const val CONTACT_EMAIL = "contact@larmoirecommune.fr"

    fun exportAndSend(activity: AppCompatActivity) {
        Toast.makeText(activity, "Génération du catalogue…", Toast.LENGTH_SHORT).show()
        activity.lifecycleScope.launch {
            val pdf = AdminRepository().downloadCataloguePdf()
            if (pdf == null) {
                Toast.makeText(activity, "Impossible de générer le catalogue", Toast.LENGTH_LONG).show()
                return@launch
            }
            val dir = File(activity.cacheDir, "reports").apply { mkdirs() }
            val file = File(dir, "catalogue-objets.pdf")
            withContext(Dispatchers.IO) { file.writeBytes(pdf) }
            sendByEmail(activity, file)
        }
    }

    /** Ouvre l'application e-mail : destinataire, objet, texte et PDF en pièce jointe sont préremplis. */
    private fun sendByEmail(activity: AppCompatActivity, file: File) {
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822" // limite le choix aux applications e-mail
            putExtra(Intent.EXTRA_EMAIL, arrayOf(CONTACT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, "L'Armoire Commune - catalogue des objets")
            putExtra(
                Intent.EXTRA_TEXT,
                "Bonjour,\n\nVeuillez trouver ci-joint le catalogue des objets de l'Armoire Commune, classés par catégorie.\n"
            )
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("catalogue", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            activity.startActivity(Intent.createChooser(intent, "Envoyer le catalogue avec"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, "Aucune application e-mail trouvée sur ce téléphone", Toast.LENGTH_LONG).show()
        }
    }
}
