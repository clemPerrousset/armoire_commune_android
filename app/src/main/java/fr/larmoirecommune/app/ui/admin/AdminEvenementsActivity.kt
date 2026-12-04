package fr.larmoirecommune.app.ui.admin

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import fr.larmoirecommune.app.databinding.ActivityAdminEvenementsBinding
import fr.larmoirecommune.app.databinding.ItemEvenementAdminBinding
import fr.larmoirecommune.app.model.Evenement
import fr.larmoirecommune.app.network.ApiClient
import fr.larmoirecommune.app.repository.AdminRepository
import kotlinx.coroutines.launch

/** Liste des événements : toucher un événement pour le modifier ou le supprimer. */
class AdminEvenementsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAdminEvenementsBinding
    private val repository = AdminRepository()

    private val adapter = EvenementAdminAdapter { ev ->
        AlertDialog.Builder(this)
            .setTitle(ev.titre)
            .setItems(arrayOf("Modifier", "Supprimer")) { _, which ->
                if (which == 0) {
                    startActivity(Intent(this, AdminCreateEvenementActivity::class.java).putExtra("EDIT_EVENT_ID", ev.id))
                } else {
                    confirmDelete(ev)
                }
            }
            .setNegativeButton("Fermer", null)
            .show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminEvenementsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.header.screenTitle.text = "Événements"
        binding.header.btnBack.setOnClickListener { finish() }
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            val list = repository.getEvenements()
            adapter.submit(list)
            binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun confirmDelete(ev: Evenement) {
        AlertDialog.Builder(this)
            .setTitle("Supprimer l'événement ?")
            .setMessage("« ${ev.titre} » sera retiré de l'accueil des adhérents.")
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Supprimer") { _, _ ->
                lifecycleScope.launch {
                    val ok = repository.deleteEvenement(ev.id)
                    Toast.makeText(this@AdminEvenementsActivity, if (ok) "Événement supprimé" else "Erreur", Toast.LENGTH_SHORT).show()
                    load()
                }
            }
            .show()
    }
}

class EvenementAdminAdapter(
    private val onClick: (Evenement) -> Unit
) : RecyclerView.Adapter<EvenementAdminAdapter.VH>() {
    private var items: List<Evenement> = emptyList()

    fun submit(list: List<Evenement>) {
        items = list
        notifyDataSetChanged()
    }

    inner class VH(val binding: ItemEvenementAdminBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemEvenementAdminBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ev = items[position]
        holder.binding.evTitre.text = ev.titre
        holder.binding.evDate.text = "📅 ${EventFormat.dateTime(ev.dateDebut)}"
        holder.binding.evAdresse.text = ev.adresse?.let { "📍 $it" }.orEmpty()
        holder.binding.evAdresse.visibility = if (ev.adresse.isNullOrBlank()) View.GONE else View.VISIBLE
        if (!ev.image.isNullOrBlank()) {
            holder.binding.evImage.load(ApiClient.getUrl(ev.image)) { crossfade(true) }
        }
        holder.itemView.setOnClickListener { onClick(ev) }
    }
}

/** Mise en forme française des dates ISO renvoyées par l'API. */
object EventFormat {
    /** « 18/12/2026 de 16h00 à 18h00 » (ou « à 16h00 » sans heure de fin). */
    fun range(debut: String, fin: String?): String {
        val base = dateTime(debut)
        val heureFin = fin?.split("T")?.getOrNull(1)?.take(5)?.replace(":", "h") ?: return base
        return base.replace(" à ", " de ") + " à " + heureFin
    }

    fun dateTime(iso: String): String = try {
        val parts = iso.split("T")
        val p = parts[0].split("-")
        val t = parts.getOrElse(1) { "00:00" }
        "${p[2]}/${p[1]}/${p[0]} à ${t.substring(0, 5).replace(":", "h")}"
    } catch (e: Exception) { iso }
}
