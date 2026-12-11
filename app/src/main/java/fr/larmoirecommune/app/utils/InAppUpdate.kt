package fr.larmoirecommune.app.utils

import android.app.Activity
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.snackbar.Snackbar
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Mise à jour native Google Play : mise à jour « flexible » (téléchargement en arrière-plan puis
 * bandeau « Redémarrer »), ou « immédiate » (écran Play plein écran) si la mise à jour est marquée
 * prioritaire (priorité ≥ 4 dans la Play Console). Sans effet hors Play Store (build de dev, APK).
 * À créer dans onCreate (enregistrement du launcher), puis appeler [check] à chaque onResume.
 */
class InAppUpdate(private val activity: ComponentActivity) {
    private val manager = AppUpdateManagerFactory.create(activity)

    private val launcher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            // Mise à jour immédiate refusée : l'utilisateur est revenu sur l'accueil, on ne le bloque pas
            if (result.resultCode != Activity.RESULT_OK && result.resultCode != Activity.RESULT_CANCELED) {
                Toast.makeText(activity, "La mise à jour a échoué", Toast.LENGTH_SHORT).show()
            }
        }

    private val listener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) showRestartPrompt()
    }

    fun check() {
        manager.appUpdateInfo.addOnSuccessListener { info ->
            when {
                // Téléchargement fini pendant que l'app était en arrière-plan
                info.installStatus() == InstallStatus.DOWNLOADED -> showRestartPrompt()
                // Mise à jour immédiate interrompue : on la reprend
                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ->
                    start(info, AppUpdateType.IMMEDIATE)
                info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE -> {
                    val type = if (info.updatePriority() >= 4 && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE))
                        AppUpdateType.IMMEDIATE else AppUpdateType.FLEXIBLE
                    if (info.isUpdateTypeAllowed(type)) start(info, type)
                }
            }
        }
        // Hors Play Store (APK de dev) : l'échec est normal, on ignore
    }

    fun unregister() = manager.unregisterListener(listener)

    private fun start(info: AppUpdateInfo, type: Int) {
        if (type == AppUpdateType.FLEXIBLE) manager.registerListener(listener)
        manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(type).build())
    }

    private fun showRestartPrompt() {
        Snackbar.make(activity.findViewById(android.R.id.content), "Mise à jour prête à être installée", Snackbar.LENGTH_INDEFINITE)
            .setAction("Redémarrer") { manager.completeUpdate() }
            .show()
    }
}
