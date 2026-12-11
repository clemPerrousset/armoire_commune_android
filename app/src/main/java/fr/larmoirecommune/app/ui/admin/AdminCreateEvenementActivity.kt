package fr.larmoirecommune.app.ui.admin

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import coil.load
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import fr.larmoirecommune.app.databinding.ActivityAdminCreateEvenementBinding
import fr.larmoirecommune.app.model.EvenementRequest
import fr.larmoirecommune.app.network.ApiClient
import fr.larmoirecommune.app.repository.AdminRepository
import fr.larmoirecommune.app.repository.ObjectRepository
import fr.larmoirecommune.app.ui.common.PhotoPicker
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/** Création (ou modification avec EDIT_EVENT_ID) d'un événement : date/heure, lieu, image et lien Yapla. */
class AdminCreateEvenementActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAdminCreateEvenementBinding
    private val repository = AdminRepository()
    private var imageUri: Uri? = null
    private var editId: Int? = null
    private var year = -1
    private var month = 0
    private var day = 0
    private var hour = 18
    private var endHour = -1   // heure de fin optionnelle (-1 = non renseignée)
    private var endMinute = 0
    private var minute = 0
    private var selectedLieuId: Int? = null   // lieu rattaché (le point relais de ce lieu voit l'événement)

    private val photoPicker = PhotoPicker(this) { uri ->
        imageUri = uri
        binding.imagePreview.visibility = View.VISIBLE
        binding.imagePreview.load(uri) { crossfade(true) }
        binding.btnPickImage.text = "Changer l'image"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminCreateEvenementBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.header.screenTitle.text = "Créer un événement"
        binding.header.btnBack.setOnClickListener { finish() }
        binding.btnPickImage.setOnClickListener { photoPicker.show() }
        binding.btnDate.setOnClickListener { pickDate() }
        binding.btnTime.setOnClickListener { pickTime() }
        binding.btnEndTime.setOnClickListener { pickEndTime() }
        binding.btnPickLieu.setOnClickListener { pickLieu() }
        binding.btnPickLieuRattache.setOnClickListener { pickLieuRattache() }
        binding.saveButton.setOnClickListener { save() }
        refreshDateButtons()

        editId = intent.getIntExtra("EDIT_EVENT_ID", -1).takeIf { it != -1 }
        editId?.let { id ->
            binding.header.screenTitle.text = "Modifier l'événement"
            binding.saveButton.text = "Enregistrer"
            loadExisting(id)
        }
    }

    private fun loadExisting(id: Int) {
        lifecycleScope.launch {
            val ev = repository.getEvenements().firstOrNull { it.id == id }
            if (ev == null) {
                Toast.makeText(this@AdminCreateEvenementActivity, "Événement introuvable", Toast.LENGTH_SHORT).show()
                finish()
                return@launch
            }
            binding.evTitre.setText(ev.titre)
            binding.evDescription.setText(ev.description.orEmpty())
            binding.evAdresse.setText(ev.adresse.orEmpty())
            binding.evUrl.setText(ev.urlYapla.orEmpty())
            selectedLieuId = ev.lieuId
            ev.lieuId?.let { id ->
                val nom = ObjectRepository().getLieux().firstOrNull { it.id == id }?.nom
                if (nom != null) binding.btnPickLieuRattache.text = "Lieu rattaché : $nom"
            }
            try {
                val parts = ev.dateDebut.split("T")
                val dp = parts[0].split("-").map { it.toInt() }
                val tp = parts[1].split(":").map { it.toInt() }
                year = dp[0]; month = dp[1] - 1; day = dp[2]; hour = tp[0]; minute = tp[1]
            } catch (e: Exception) { /* date illisible : l'admin la resaisit */ }
            ev.dateFin?.split("T")?.getOrNull(1)?.split(":")?.let { endHour = it[0].toInt(); endMinute = it[1].toInt() }
            refreshDateButtons()
            if (!ev.image.isNullOrBlank()) {
                binding.imagePreview.visibility = View.VISIBLE
                binding.imagePreview.load(ApiClient.getUrl(ev.image)) { crossfade(true) }
                binding.btnPickImage.text = "Changer l'image"
            }
        }
    }

    private fun refreshDateButtons() {
        if (year != -1) binding.btnDate.text = String.format("%02d/%02d/%04d", day, month + 1, year)
        binding.btnTime.text = String.format("%02dh%02d", hour, minute)
        binding.btnEndTime.text = if (endHour >= 0) String.format("Fin : %02dh%02d", endHour, endMinute) else "Heure de fin (optionnel)"
    }

    private fun pickDate() {
        val picker = MaterialDatePicker.Builder.datePicker().setTitleText("Date de l'événement").build()
        picker.addOnPositiveButtonClickListener { millis ->
            val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = millis }
            year = c.get(Calendar.YEAR); month = c.get(Calendar.MONTH); day = c.get(Calendar.DAY_OF_MONTH)
            refreshDateButtons()
        }
        picker.show(supportFragmentManager, "date")
    }

    private fun pickTime() {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(hour).setMinute(minute).setTitleText("Heure de début").build()
        picker.addOnPositiveButtonClickListener {
            hour = picker.hour; minute = picker.minute
            refreshDateButtons()
        }
        picker.show(supportFragmentManager, "time")
    }

    private fun pickEndTime() {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(if (endHour >= 0) endHour else (hour + 2) % 24).setMinute(if (endHour >= 0) endMinute else minute)
            .setTitleText("Heure de fin").build()
        picker.addOnPositiveButtonClickListener {
            endHour = picker.hour; endMinute = picker.minute
            refreshDateButtons()
        }
        picker.show(supportFragmentManager, "endtime")
    }

    /** Réutilise les lieux déjà créés (points de retrait) pour renseigner l'adresse. */
    private fun pickLieu() {
        lifecycleScope.launch {
            val lieux = ObjectRepository().getLieux()
            if (lieux.isEmpty()) {
                Toast.makeText(this@AdminCreateEvenementActivity, "Aucun lieu enregistré", Toast.LENGTH_SHORT).show()
                return@launch
            }
            AlertDialog.Builder(this@AdminCreateEvenementActivity)
                .setTitle("Choisir un lieu")
                .setItems(lieux.map { it.nom }.toTypedArray()) { _, i ->
                    binding.evAdresse.setText("${lieux[i].nom}, ${lieux[i].adresse}")
                }
                .setNegativeButton("Fermer", null)
                .show()
        }
    }

    /** Rattache l'événement à un lieu (ou à aucun) : seul le point relais de ce lieu le verra. */
    private fun pickLieuRattache() {
        lifecycleScope.launch {
            val lieux = ObjectRepository().getLieux().filter { it.id != null }
            val noms = (listOf("Aucun (autre adresse)") + lieux.map { it.nom }).toTypedArray()
            AlertDialog.Builder(this@AdminCreateEvenementActivity)
                .setTitle("Lieu rattaché")
                .setItems(noms) { _, i ->
                    if (i == 0) {
                        selectedLieuId = null
                        binding.btnPickLieuRattache.text = "Lieu rattaché (optionnel) : aucun"
                    } else {
                        selectedLieuId = lieux[i - 1].id
                        binding.btnPickLieuRattache.text = "Lieu rattaché : ${lieux[i - 1].nom}"
                    }
                }
                .setNegativeButton("Fermer", null)
                .show()
        }
    }

    private fun save() {
        val titre = binding.evTitre.text.toString().trim()
        if (titre.isBlank() || year == -1) {
            Toast.makeText(this, "Titre et date sont obligatoires", Toast.LENGTH_SHORT).show()
            return
        }
        val link = binding.evUrl.text.toString().trim()
        if (link.isNotEmpty() && !link.startsWith("http://") && !link.startsWith("https://")) {
            Toast.makeText(this, "Le lien doit commencer par http:// ou https://", Toast.LENGTH_SHORT).show()
            return
        }
        if (endHour >= 0 && (endHour < hour || (endHour == hour && endMinute <= minute))) {
            Toast.makeText(this, "L'heure de fin doit être après l'heure de début", Toast.LENGTH_SHORT).show()
            return
        }
        val request = EvenementRequest(
            titre = titre,
            description = binding.evDescription.text.toString().trim().ifBlank { null },
            adresse = binding.evAdresse.text.toString().trim().ifBlank { null },
            dateDebut = String.format("%04d-%02d-%02dT%02d:%02d:00", year, month + 1, day, hour, minute),
            dateFin = if (endHour >= 0) String.format("%04d-%02d-%02dT%02d:%02d:00", year, month + 1, day, endHour, endMinute) else null,
            urlYapla = link.ifBlank { null },
            lieuId = selectedLieuId
        )
        binding.saveButton.isEnabled = false
        lifecycleScope.launch {
            val existing = editId
            val id: Int? = if (existing != null) {
                if (repository.updateEvenement(existing, request)) existing else null
            } else {
                repository.createEvenement(request)?.id
            }
            if (id == null) {
                binding.saveButton.isEnabled = true
                Toast.makeText(this@AdminCreateEvenementActivity, "Erreur lors de l'enregistrement", Toast.LENGTH_SHORT).show()
                return@launch
            }
            imageUri?.let { uri ->
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && !repository.uploadEvenementImage(id, bytes, contentResolver.getType(uri) ?: "image/jpeg")) {
                    Toast.makeText(this@AdminCreateEvenementActivity, "Enregistré, mais l'image n'a pas pu être envoyée", Toast.LENGTH_LONG).show()
                }
            }
            Toast.makeText(this@AdminCreateEvenementActivity, if (existing != null) "Événement modifié" else "Événement créé", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
