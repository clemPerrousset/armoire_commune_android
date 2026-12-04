package fr.larmoirecommune.app.repository

import fr.larmoirecommune.app.model.Evenement
import fr.larmoirecommune.app.network.ApiClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post

/** Événements côté adhérent : liste à venir et déclaration d'inscription / de désinscription. */
class EvenementRepository {

    suspend fun getEvenements(): List<Evenement> {
        return try {
            val http = if (ApiClient.token != null) ApiClient.client else ApiClient.unauthenticatedClient
            http.get(ApiClient.getUrl("/evenements")).body()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    /** « Je suis inscrit » : déclare l'inscription (l'inscription réelle se fait sur Yapla). */
    suspend fun sInscrire(id: Int): Boolean {
        return try {
            ApiClient.client.post(ApiClient.getUrl("/evenements/$id/inscription")).status.value in 200..299
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /** « Me désinscrire » : placé dans les désinscriptions à vérifier côté admin. */
    suspend fun seDesinscrire(id: Int): Boolean {
        return try {
            ApiClient.client.delete(ApiClient.getUrl("/evenements/$id/inscription")).status.value in 200..299
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
