package fr.larmoirecommune.app.ui.admin

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import fr.larmoirecommune.app.databinding.ActivityAdminReservationsArchiveesBinding
import fr.larmoirecommune.app.repository.AdminRepository
import kotlinx.coroutines.launch

/** Réservations archivées : même présentation que la gestion, avec possibilité de les remettre dans la liste. */
class AdminReservationsArchiveesActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAdminReservationsArchiveesBinding
    private val repository = AdminRepository()

    private val adapter = AdminReservationAdapter { reservation ->
        AlertDialog.Builder(this)
            .setTitle(reservation.objet?.nom ?: "Objet #${reservation.objetId}")
            .setMessage("Cette réservation est archivée.")
            .setNegativeButton("Fermer", null)
            .setPositiveButton("Désarchiver") { _, _ ->
                lifecycleScope.launch {
                    val ok = repository.desarchiverReservation(reservation.id ?: return@launch)
                    Toast.makeText(
                        this@AdminReservationsArchiveesActivity,
                        if (ok) "Réservation remise dans la gestion" else "Erreur",
                        Toast.LENGTH_SHORT
                    ).show()
                    load()
                }
            }
            .show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminReservationsArchiveesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.header.screenTitle.text = "Réservations archivées"
        binding.header.btnBack.setOnClickListener { finish() }
        binding.reservationRecycler.layoutManager = LinearLayoutManager(this)
        binding.reservationRecycler.adapter = adapter
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            val list = repository.getReservationsArchivees()
            adapter.submitList(list)
            binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        }
    }
}
