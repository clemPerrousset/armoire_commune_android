package fr.larmoirecommune.app.ui.home

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import fr.larmoirecommune.app.model.Evenement
import fr.larmoirecommune.app.network.ApiClient
import fr.larmoirecommune.app.repository.EvenementRepository
import fr.larmoirecommune.app.ui.auth.LoginActivity
import kotlinx.coroutines.launch

/** Liste des événements à venir, accessible à tous (connectés ou non). */
class EvenementsActivity : ComponentActivity() {
    private var events by mutableStateOf<List<Evenement>>(emptyList())
    private var loaded by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            Column(Modifier.fillMaxSize().background(Color.White).systemBarsPadding()) {
                Text(
                    "Événements", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF066372),
                    modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp)
                )
                if (loaded && events.isEmpty()) {
                    Text(
                        "Aucun événement à venir pour le moment.", fontSize = 16.sp, color = Color(0xFF6B7280),
                        modifier = Modifier.padding(20.dp)
                    )
                }
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(events, key = { it.id }) { ev ->
                        EventCard(ev, { url ->
                            try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                            catch (e: Exception) { Toast.makeText(this@EvenementsActivity, "Impossible d'ouvrir le lien", Toast.LENGTH_SHORT).show() }
                        }, { toggle(it) })
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            events = EvenementRepository().getEvenements()
            loaded = true
        }
    }

    private fun toggle(ev: Evenement) {
        if (ApiClient.token == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            return
        }
        lifecycleScope.launch {
            val repo = EvenementRepository()
            val ok = if (ev.inscrit) repo.seDesinscrire(ev.id) else repo.sInscrire(ev.id)
            if (ok) {
                events = events.map { if (it.id == ev.id) it.copy(inscrit = !ev.inscrit) else it }
                if (ev.inscrit) {
                    Toast.makeText(this@EvenementsActivity, "Désinscription enregistrée (pensez aussi à vous désinscrire sur Yapla)", Toast.LENGTH_LONG).show()
                } else {
                    offerCalendar(ev)
                }
            } else {
                Toast.makeText(this@EvenementsActivity, "Action impossible", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Propose d'ajouter l'événement à l'agenda du téléphone. */
    private fun offerCalendar(ev: Evenement) {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Inscription enregistrée")
            .setMessage("Voulez-vous ajouter « ${ev.titre} » à votre agenda ?")
            .setNegativeButton("Non merci", null)
            .setPositiveButton("Ajouter à l'agenda") { _, _ ->
                val start = try {
                    java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.FRANCE).parse(ev.dateDebut)?.time
                } catch (e: Exception) { null }
                val end = try {
                    ev.dateFin?.let { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.FRANCE).parse(it)?.time }
                } catch (e: Exception) { null }
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = android.provider.CalendarContract.Events.CONTENT_URI
                    putExtra(android.provider.CalendarContract.Events.TITLE, ev.titre)
                    putExtra(android.provider.CalendarContract.Events.EVENT_LOCATION, ev.adresse.orEmpty())
                    putExtra(android.provider.CalendarContract.Events.DESCRIPTION, ev.description.orEmpty())
                    if (start != null) {
                        putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                        putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, end ?: (start + 2 * 60 * 60 * 1000L))
                    }
                }
                try {
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(this@EvenementsActivity, "Aucune application agenda trouvée", Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }
}
