package fr.larmoirecommune.app.ui.objects

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import fr.larmoirecommune.app.databinding.ActivityReservationRecapBinding
import fr.larmoirecommune.app.network.ApiClient
import fr.larmoirecommune.app.repository.ObjectRepository
import kotlinx.coroutines.launch

/** Récapitulatif d'une réservation : rien n'est envoyé au serveur avant « Confirmer ». */
class ReservationRecapActivity : AppCompatActivity() {
    private lateinit var binding: ActivityReservationRecapBinding
    private val repository = ObjectRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReservationRecapBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.header.screenTitle.text = "Récapitulatif"
        binding.header.btnBack.setOnClickListener { finish() }
        binding.btnModify.setOnClickListener { finish() }

        val objectId = intent.getIntExtra("OBJECT_ID", -1)
        val lieuId = intent.getIntExtra("LIEU_ID", -1)
        val date = intent.getStringExtra("DATE").orEmpty()
        val nb = intent.getIntExtra("NB_SEMAINES", 1)
        val closed = intent.getIntExtra("CLOSED_WEEKS", 0)
        val horaires = intent.getStringExtra("LIEU_HORAIRES").orEmpty()
        val name = intent.getStringExtra("OBJECT_NAME").orEmpty().ifBlank { "Objet #$objectId" }

        binding.recapObject.text = "📦 $name"
        binding.recapLieu.text = buildString {
            append("📍 ${intent.getStringExtra("LIEU_NOM").orEmpty()}\n")
            append(intent.getStringExtra("LIEU_ADRESSE").orEmpty())
            if (horaires.isNotBlank()) append("\n\nHoraires :\n$horaires")
        }
        binding.recapDates.text = "📅 Retrait : ${intent.getStringExtra("DATE_DEBUT")}\n" +
            "↩ Retour avant : ${intent.getStringExtra("DATE_FIN")}\n" +
            "Durée : $nb semaine(s)"
        var before = ApiClient.currentUserCredits
        binding.recapCredits.text = "🪙 Crédits : vérification…"
        binding.btnConfirm.isEnabled = false
        lifecycleScope.launch {
            // Solde relu sur le serveur : le cache peut être périmé (crédits modifiés par un admin)
            val me = fr.larmoirecommune.app.repository.UserRepository().refreshMe()
            if (me != null) before = me.credits
            binding.recapCredits.text = if (me != null)
                "🪙 Crédits : $before → ${before - nb} ($nb crédit(s) débité(s))"
            else "🪙 Solde indisponible : $nb crédit(s) seront débités"
            binding.btnConfirm.isEnabled = true
        }
        if (closed > 0) {
            binding.recapWarning.text = "⚠ La remise tombe pendant un congé de l'équipe : la durée d'emprunt est " +
                "augmentée de $closed semaine(s), gratuitement, sans crédit supplémentaire."
            binding.recapWarning.setTextColor(android.graphics.Color.RED)
            binding.recapWarning.visibility = View.VISIBLE
        }

        binding.btnConfirm.setOnClickListener {
            binding.btnConfirm.isEnabled = false // évite les envois multiples
            lifecycleScope.launch {
                val error = repository.createReservation(objectId, lieuId, date, nb)
                if (error == null) {
                    ApiClient.currentUserCredits = before - nb
                    Toast.makeText(this@ReservationRecapActivity, "Réservation confirmée !", Toast.LENGTH_LONG).show()
                    setResult(RESULT_OK)
                    finish()
                } else {
                    binding.btnConfirm.isEnabled = true
                    Toast.makeText(this@ReservationRecapActivity, "Erreur : $error", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
