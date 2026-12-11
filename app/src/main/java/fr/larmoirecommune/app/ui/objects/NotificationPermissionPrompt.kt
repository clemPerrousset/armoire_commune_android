package fr.larmoirecommune.app.ui.objects

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import fr.larmoirecommune.app.worker.ReservationReminders

/**
 * Écran explicatif affiché AVANT la demande système de notifications : on dit pourquoi
 * (uniquement le rappel de fin de réservation). À créer dans onCreate, puis appeler [ask].
 */
class NotificationPermissionPrompt(private val activity: ComponentActivity) {
    private var onFinished: () -> Unit = {}

    private val permissionLauncher =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { onFinished() }

    /** [then] est toujours appelé une fois (déjà autorisé, refusé, ou réponse reçue). */
    fun ask(then: () -> Unit) {
        onFinished = then
        val prefs = activity.getSharedPreferences("notif_prompt", Context.MODE_PRIVATE)
        if (ReservationReminders.canNotify(activity) || prefs.getBoolean("declined", false)) {
            then(); return
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle("🔔 Être prévenu avant la fin de votre réservation")
            .setMessage(
                "Nous pouvons vous envoyer un rappel la veille au soir et le jour même de la date " +
                    "de fin de votre réservation, pour ne pas oublier de rapporter l'objet.\n\n" +
                    "Ces notifications servent uniquement à ce rappel : aucune publicité, rien d'autre."
            )
            .setCancelable(false)
            .setPositiveButton("Activer le rappel") { _, _ -> requestSystemPermission() }
            .setNegativeButton("Non merci") { _, _ ->
                prefs.edit().putBoolean("declined", true).apply() // on ne redemande pas à chaque réservation
                then()
            }
            .show()
    }

    private fun requestSystemPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            // Avant Android 13 : pas de permission d'exécution, seul le réglage système peut être coupé
            activity.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
            )
            onFinished()
        }
    }
}
