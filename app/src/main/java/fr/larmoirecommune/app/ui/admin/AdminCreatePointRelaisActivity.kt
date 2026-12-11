package fr.larmoirecommune.app.ui.admin

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import fr.larmoirecommune.app.databinding.ActivityAdminCreatePointRelaisBinding
import fr.larmoirecommune.app.model.Lieu
import fr.larmoirecommune.app.repository.AdminRepository
import fr.larmoirecommune.app.repository.ObjectRepository
import kotlinx.coroutines.launch

/** Création d'un compte point relais (email, mot de passe) rattaché à un lieu existant. */
class AdminCreatePointRelaisActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAdminCreatePointRelaisBinding
    private val repository = AdminRepository()
    private var selectedLieu: Lieu? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminCreatePointRelaisBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.header.screenTitle.text = "Créer admin lieu"
        binding.header.btnBack.setOnClickListener { finish() }
        binding.btnPickLieu.setOnClickListener { pickLieu() }
        binding.saveButton.setOnClickListener { save() }
    }

    private fun pickLieu() {
        lifecycleScope.launch {
            val lieux = ObjectRepository().getLieux().filter { it.id != null }
            if (lieux.isEmpty()) {
                Toast.makeText(this@AdminCreatePointRelaisActivity, "Aucun lieu enregistré", Toast.LENGTH_SHORT).show()
                return@launch
            }
            AlertDialog.Builder(this@AdminCreatePointRelaisActivity)
                .setTitle("Choisir un lieu")
                .setItems(lieux.map { it.nom }.toTypedArray()) { _, i ->
                    selectedLieu = lieux[i]
                    binding.btnPickLieu.text = "📍 ${lieux[i].nom}"
                }
                .setNegativeButton("Fermer", null)
                .show()
        }
    }

    private fun save() {
        val email = binding.prEmail.text.toString().trim()
        val password = binding.prPassword.text.toString()
        val lieuId = selectedLieu?.id
        when {
            email.isBlank() -> return toast("L'email est obligatoire")
            password.length < 6 -> return toast("Le mot de passe doit faire au moins 6 caractères")
            lieuId == null -> return toast("Choisissez un lieu")
        }
        binding.saveButton.isEnabled = false
        lifecycleScope.launch {
            val result = repository.createPointRelais(email, password, lieuId!!)
            if (result.isSuccess) {
                toast("Compte point relais créé")
                finish()
            } else {
                binding.saveButton.isEnabled = true
                toast(friendlyError(result.exceptionOrNull()?.message))
            }
        }
    }

    private fun friendlyError(detail: String?): String = when {
        detail == null -> "Erreur lors de la création"
        detail.contains("already registered", ignoreCase = true) -> "Cet email est déjà utilisé"
        detail.contains("Lieu not found", ignoreCase = true) -> "Ce lieu n'existe plus"
        else -> detail
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
