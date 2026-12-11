package fr.larmoirecommune.app.utils

import android.app.Activity
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Fenêtre native de notation de Google Play. Google décide seul de l'afficher (quota par utilisateur) :
 * aucun retour n'est donné sur la note ni même sur l'affichage. Toute erreur est ignorée,
 * [onDone] est appelé dans tous les cas pour enchaîner (fermeture de l'écran).
 */
object InAppReview {
    fun request(activity: Activity, onDone: () -> Unit) {
        val manager = ReviewManagerFactory.create(activity)
        manager.requestReviewFlow().addOnCompleteListener { task ->
            if (!task.isSuccessful) { onDone(); return@addOnCompleteListener }
            manager.launchReviewFlow(activity, task.result).addOnCompleteListener { onDone() }
        }
    }
}
