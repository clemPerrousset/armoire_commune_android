package fr.larmoirecommune.app.utils

import android.content.Context
import android.content.SharedPreferences
import fr.larmoirecommune.app.network.ApiClient

/**
 * Préférences locales du profil (avatar, nom de secours). Elles sont rangées par compte (e-mail) :
 * se connecter avec un autre compte sur le même téléphone ne montre plus le nom ni l'avatar du précédent.
 * Les infos du compte (nom, crédits...) viennent toujours du serveur ; ici, c'est uniquement du confort local.
 */
class ProfileManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("user_profile", Context.MODE_PRIVATE)

    private fun key(name: String) = "${name}_${(ApiClient.currentUserEmail ?: "").lowercase()}"

    /** Nom saisi à la main : utilisé seulement si le serveur n'a ni prénom ni nom pour ce compte. */
    var userName: String?
        get() = prefs.getString(key("user_name"), null)
        set(value) = prefs.edit().putString(key("user_name"), value).apply()

    var avatarUri: String?
        get() = prefs.getString(key("avatar_uri"), null)
        set(value) = prefs.edit().putString(key("avatar_uri"), value).apply()
}
