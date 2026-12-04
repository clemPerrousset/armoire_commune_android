package fr.larmoirecommune.app.ui.admin

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.larmoirecommune.app.databinding.ActivityAdminDesinscriptionsBinding
import fr.larmoirecommune.app.databinding.ItemDesinscriptionBinding
import fr.larmoirecommune.app.model.EvenementInscrit
import fr.larmoirecommune.app.repository.AdminRepository
import kotlinx.coroutines.launch

/**
 * Désinscriptions déclarées par les adhérents : le lien Yapla n'est pas connu du serveur,
 * l'équipe vérifie puis rembourse manuellement avant de marquer la ligne comme traitée.
 */
class AdminDesinscriptionsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAdminDesinscriptionsBinding
    private val repository = AdminRepository()

    private val adapter = DesinscriptionAdapter { item ->
        lifecycleScope.launch {
            val ok = repository.traiterDesinscription(item.inscriptionId)
            Toast.makeText(
                this@AdminDesinscriptionsActivity,
                if (ok) "Désinscription traitée" else "Erreur",
                Toast.LENGTH_SHORT
            ).show()
            load()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminDesinscriptionsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.header.screenTitle.text = "Désinscriptions à vérifier"
        binding.header.btnBack.setOnClickListener { finish() }
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            val items = repository.getDesinscriptions()
            adapter.submit(items)
            binding.tvEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        }
    }
}

class DesinscriptionAdapter(
    private val onTraiter: (EvenementInscrit) -> Unit
) : RecyclerView.Adapter<DesinscriptionAdapter.VH>() {
    private var items: List<EvenementInscrit> = emptyList()

    fun submit(list: List<EvenementInscrit>) {
        items = list
        notifyDataSetChanged()
    }

    inner class VH(val binding: ItemDesinscriptionBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemDesinscriptionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.binding.tvEvenement.text = item.evenementTitre
        holder.binding.tvDate.text = "📅 ${EventFormat.dateTime(item.evenementDate)}"
        val name = "${item.prenom} ${item.nom}".trim().ifBlank { item.email }
        holder.binding.tvAdherent.text = buildString {
            append("👤 $name")
            if (name != item.email) append("\n✉ ${item.email}")
            if (!item.telephone.isNullOrBlank()) append("\n☎ ${item.telephone}")
        }
        holder.binding.btnTraiter.setOnClickListener { onTraiter(item) }
    }
}
