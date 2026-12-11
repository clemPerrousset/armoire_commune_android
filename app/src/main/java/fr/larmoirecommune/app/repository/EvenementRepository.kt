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

    /** Événements à venir rattachés aux lieux du point relais connecté. */
    suspend fun getEvenementsPointRelais(): List<Evenement> {
        return try {
            ApiClient.client.get(ApiClient.getUrl("/point-relais/evenements")).body()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}
