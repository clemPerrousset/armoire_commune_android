package fr.larmoirecommune.app.ui.admin

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import fr.larmoirecommune.app.model.ReservationStatus
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.larmoirecommune.app.databinding.ActivityAdminReservationsBinding
import fr.larmoirecommune.app.databinding.ItemReservationBinding
import fr.larmoirecommune.app.model.Reservation
import fr.larmoirecommune.app.repository.AdminRepository
import fr.larmoirecommune.app.ui.objects.ObjectDetailActivity
import kotlinx.coroutines.launch

class AdminReservationsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAdminReservationsBinding
    private val repository = AdminRepository()
    private var activeFilter: String? = null
    // Point relais : réservations de ses lieux ; il ne peut faire avancer que le retrait et la restitution
    private val pointRelaisMode by lazy { intent.getBooleanExtra("POINT_RELAIS_MODE", false) }

    private val nextStatus = mapOf(
        "en_preparation" to "mis_a_disposition",
        "mis_a_disposition" to "retire",
        "retire" to "restitue",
        "restitue" to "en_verification"
    )

    private val pointRelaisStatuses = setOf("mis_a_disposition", "retire")

    private val adapter = AdminReservationAdapter { reservation ->
        val next = nextStatus[reservation.status]
        val builder = AlertDialog.Builder(this)
            .setTitle(reservation.objet?.nom ?: "Objet #${reservation.objetId}")
            .setNeutralButton("Voir l'objet") { _, _ ->
                startActivity(Intent(this, ObjectDetailActivity::class.java).apply {
                    putExtra("OBJECT_ID", reservation.objetId)
                })
            }
            .setNegativeButton("Fermer", null)
        val info = "Statut : ${ReservationStatus.label(reservation.status)}" + borrowerText(reservation)
        // Un point relais ne gère que le retrait et la restitution
        val canAdvance = next != null && (!pointRelaisMode || reservation.status in pointRelaisStatuses)
        if (canAdvance) {
            builder.setMessage(info)
            builder.setPositiveButton("Passer à « ${ReservationStatus.label(next!!)} »") { _, _ ->
                lifecycleScope.launch {
                    val id = reservation.id ?: return@launch
                    val ok = if (pointRelaisMode) repository.avancerReservationPointRelais(id)
                             else repository.avancerReservation(id)
                    Toast.makeText(this@AdminReservationsActivity, if (ok) "Statut mis à jour" else "Erreur", Toast.LENGTH_SHORT).show()
                    loadReservations()
                }
            }
        } else if (pointRelaisMode && next != null) {
            builder.setMessage(info + "\n\n⚠ Action admin à faire")
        } else {
            builder.setMessage(info)
        }
        builder.show()
    }

    private fun borrowerText(reservation: Reservation): String {
        val u = reservation.user ?: return ""
        return "\n\nEmprunteur : ${u.displayName}\n${u.email}" +
            (u.telephone?.takeIf { it.isNotBlank() }?.let { "\n$it" } ?: "")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminReservationsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Corbeille : visible uniquement sur les réservations terminées
        adapter.onArchive = { reservation ->
            AlertDialog.Builder(this)
                .setTitle("Archiver la réservation ?")
                .setMessage("« ${reservation.objet?.nom ?: "Objet #${reservation.objetId}"} » disparaîtra de cette liste. " +
                    "Elle reste conservée et consultable dans « Réservations archivées ».")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Archiver") { _, _ ->
                    lifecycleScope.launch {
                        val ok = repository.archiverReservation(reservation.id ?: return@launch)
                        Toast.makeText(this@AdminReservationsActivity, if (ok) "Réservation archivée" else "Erreur", Toast.LENGTH_SHORT).show()
                        loadReservations()
                    }
                }
                .show()
        }

        binding.btnBack.setOnClickListener { finish() }
        binding.btnRetraitsPdf.setOnClickListener { exportRetraitsPdf() }
        if (pointRelaisMode) {
            binding.headerTitle.text = "Réservations du lieu"
            binding.btnRetraitsPdf.visibility = android.view.View.GONE
            adapter.onArchive = null
        }

        binding.reservationRecycler.layoutManager = LinearLayoutManager(this)
        binding.reservationRecycler.adapter = adapter

        setupFilters()
        loadReservations()
    }

    private fun setupFilters() {
        // Chip "Toutes" sélectionné par défaut
        binding.chipAll.isChecked = true

        val chips = listOf(
            binding.chipAll to null,
            binding.chipActive to "en_preparation",
            binding.chipMisADispo to "mis_a_disposition",
            binding.chipEnCours to "retire",
            binding.chipRestitue to "restitue",
            binding.chipVerification to "en_verification",
            binding.chipTerminee to "terminee",
            binding.chipAnnulee to "annulee"
        )

        chips.forEach { (chip, status) ->
            chip.setOnClickListener {
                chips.forEach { (c, _) -> c.isChecked = false }
                chip.isChecked = true
                activeFilter = status
                loadReservations()
            }
        }
    }

    /** PDF récapitulatif des retraits : une page par lieu, à imprimer pour la permanence. */
    private fun exportRetraitsPdf() {
        binding.btnRetraitsPdf.isEnabled = false
        lifecycleScope.launch {
            val pdf = repository.downloadRetraitsPdf()
            binding.btnRetraitsPdf.isEnabled = true
            if (pdf == null) {
                Toast.makeText(this@AdminReservationsActivity, "Impossible de générer le PDF", Toast.LENGTH_LONG).show()
                return@launch
            }
            val dir = java.io.File(cacheDir, "reports").apply { mkdirs() }
            val file = java.io.File(dir, "retraits.pdf")
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { file.writeBytes(pdf) }
            val uri = androidx.core.content.FileProvider.getUriForFile(this@AdminReservationsActivity, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                startActivity(Intent.createChooser(intent, "Ouvrir le PDF des retraits"))
            } catch (e: Exception) {
                Toast.makeText(this@AdminReservationsActivity, "Aucune application PDF trouvée", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun loadReservations() {
        lifecycleScope.launch {
            val list = if (pointRelaisMode) repository.getPointRelaisReservations(activeFilter)
                       else repository.getAllReservations(activeFilter)
            adapter.submitList(list)
            if (pointRelaisMode && list.isEmpty()) {
                Toast.makeText(this@AdminReservationsActivity, "Aucune réservation pour votre lieu", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

class AdminReservationAdapter(
    private val onItemClick: (Reservation) -> Unit
) : RecyclerView.Adapter<AdminReservationAdapter.ViewHolder>() {
    private var list: List<Reservation> = emptyList()

    /** Si défini, une corbeille rouge s'affiche sur les réservations terminées. */
    var onArchive: ((Reservation) -> Unit)? = null

    fun submitList(newList: List<Reservation>) {
        list = newList
        notifyDataSetChanged()
    }

    class ViewHolder(val binding: ItemReservationBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemReservationBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = list[position]
        holder.binding.resObjectName.text = item.objet?.nom ?: "Objet #${item.objetId}"
        holder.binding.resDates.text = "Du ${formatDate(item.dateDebut)} au ${formatDate(item.dateFin)}"
        holder.binding.resLocation.text = item.lieu?.let { "À déposer : ${it.nom} — ${it.adresse}" }
            ?: "Lieu non précisé"
        val borrower = item.user
        if (borrower != null) {
            holder.binding.resBorrower.text = buildString {
                append("👤 ${borrower.displayName}")
                if (borrower.displayName != borrower.email) append("\n✉ ${borrower.email}")
                if (!borrower.telephone.isNullOrBlank()) append("\n☎ ${borrower.telephone}")
            }
            holder.binding.resBorrower.visibility = android.view.View.VISIBLE
        } else {
            holder.binding.resBorrower.visibility = android.view.View.GONE
        }
        holder.binding.resStatus.text = statusLabel(item.status)

        val archive = onArchive
        holder.binding.btnArchive.visibility =
            if (archive != null && item.status == "terminee") android.view.View.VISIBLE else android.view.View.GONE
        holder.binding.btnArchive.setOnClickListener { archive?.invoke(item) }

        holder.itemView.setOnClickListener { onItemClick(item) }
    }

    override fun getItemCount() = list.size

    private fun formatDate(iso: String): String {
        return try {
            val date = iso.substringBefore("T")
            val parts = date.split("-")
            "${parts[2]}/${parts[1]}/${parts[0]}"
        } catch (e: Exception) { iso }
    }

    private fun statusLabel(status: String) = fr.larmoirecommune.app.model.ReservationStatus.label(status)
}
