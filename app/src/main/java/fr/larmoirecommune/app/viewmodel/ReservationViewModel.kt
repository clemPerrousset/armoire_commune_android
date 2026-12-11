package fr.larmoirecommune.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.LiveData
import fr.larmoirecommune.app.model.Lieu
import fr.larmoirecommune.app.repository.ObjectRepository
import kotlinx.coroutines.launch

class ReservationViewModel : ViewModel() {
    private val repository = ObjectRepository()

    /** null = succès, sinon message d'erreur du serveur. */
    private val _reservationResult = MutableLiveData<String?>()
    val reservationResult: LiveData<String?> = _reservationResult

    private val _lieux = MutableLiveData<List<Lieu>>()
    val lieux: LiveData<List<Lieu>> = _lieux

    private val _bookedRanges = MutableLiveData<List<Pair<String, String>>>(emptyList())
    val bookedRanges: LiveData<List<Pair<String, String>>> = _bookedRanges

    /** Semaines de congé de l'équipe : jeudi de retrait bloqué ; un congé pendant le prêt le prolonge. */
    private val _fermetureRanges = MutableLiveData<List<Pair<String, String>>>(emptyList())
    val fermetureRanges: LiveData<List<Pair<String, String>>> = _fermetureRanges

    fun loadLieux() {
        viewModelScope.launch {
            _lieux.value = repository.getLieux()
        }
    }

    fun loadReservationsForObjet(objetId: Int) {
        viewModelScope.launch {
            val reservations = repository.getReservationsForObjet(objetId)
            val fermetures = repository.getFermetures()
            _fermetureRanges.value = fermetures.map { Pair(it.dateDebut, it.dateFin) }
            _bookedRanges.value = reservations.map { Pair(it.dateDebut, it.dateFin) }
        }
    }

    fun createReservation(objetId: Int, lieuId: Int, date: String, nbSemaines: Int = 1) {
        viewModelScope.launch {
            _reservationResult.value = repository.createReservation(objetId, lieuId, date, nbSemaines).error
        }
    }
}
