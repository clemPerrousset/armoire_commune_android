package fr.larmoirecommune.app.ui.home

import fr.larmoirecommune.app.model.Reservation
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.larmoirecommune.app.R
import fr.larmoirecommune.app.model.Evenement
import fr.larmoirecommune.app.model.User
import fr.larmoirecommune.app.repository.EvenementRepository
import fr.larmoirecommune.app.ui.admin.AdminCreateEvenementActivity
import fr.larmoirecommune.app.ui.admin.AdminDesinscriptionsActivity
import fr.larmoirecommune.app.ui.admin.AdminEvenementsActivity
import fr.larmoirecommune.app.network.ApiClient
import fr.larmoirecommune.app.ui.admin.AdminCreateConsommableActivity
import fr.larmoirecommune.app.ui.admin.AdminPickEditActivity
import fr.larmoirecommune.app.ui.admin.AdminStatsActivity
import fr.larmoirecommune.app.repository.UserRepository
import fr.larmoirecommune.app.ui.admin.AdminCreateLieuActivity
import fr.larmoirecommune.app.ui.admin.AdminCreateTagActivity
import fr.larmoirecommune.app.ui.admin.AdminAlertObjectsActivity
import fr.larmoirecommune.app.ui.admin.AdminVerificationActivity
import fr.larmoirecommune.app.ui.admin.AdminMaintenanceObjectsActivity
import fr.larmoirecommune.app.ui.admin.AdminCongesActivity
import fr.larmoirecommune.app.ui.admin.AdminDeleteMetaActivity
import fr.larmoirecommune.app.ui.admin.AdminDeleteObjectsActivity


import fr.larmoirecommune.app.ui.admin.AdminCreateObjectActivity
import fr.larmoirecommune.app.ui.admin.AdminReservationsActivity
import fr.larmoirecommune.app.ui.admin.AdminReservationsArchiveesActivity
import fr.larmoirecommune.app.ui.auth.LoginActivity
import fr.larmoirecommune.app.ui.objects.ObjectListActivity
import fr.larmoirecommune.app.ui.objects.ReservationListActivity
import fr.larmoirecommune.app.ui.profile.FavoriteListActivity
import fr.larmoirecommune.app.ui.profile.ProfileActivity
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import fr.larmoirecommune.app.worker.ReminderWorker
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.util.concurrent.TimeUnit

import fr.larmoirecommune.app.ui.home.LieuMapActivity

import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private var dashboardItems by mutableStateOf<List<DashboardItem>>(emptyList())
    private var events by mutableStateOf<List<Evenement>>(emptyList())
    private var showPasswordReminder by mutableStateOf(false)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (!isGranted) {
            // L'utilisateur a refusé la permission, on peut l'informer
            // Toast.makeText(this, "Les notifications sont désactivées", Toast.LENGTH_SHORT).show()
        }
    }

    private val requestCameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            startActivity(Intent(this, ScannerActivity::class.java))
        } else {
            Toast.makeText(this, "La permission caméra est nécessaire pour scanner des QR codes", Toast.LENGTH_LONG).show()
        }
    }

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun checkCameraPermissionAndScan() {
        when {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED -> {
                startActivity(Intent(this, ScannerActivity::class.java))
            }
            else -> {
                requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }



    private fun setupWorker() {
        val workRequest = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "ReminderWorker",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            HomeScreen(
                items = dashboardItems,
                showPasswordReminder = showPasswordReminder,
                onPasswordReminderClick = { startActivity(Intent(this, ProfileActivity::class.java)) },
                events = events,
                onEventOpenYapla = { url ->
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                    } catch (e: Exception) {
                        Toast.makeText(this, "Impossible d'ouvrir le lien", Toast.LENGTH_SHORT).show()
                    }
                },
                onEventToggle = { toggleEvent(it) }
            ) {
                startActivity(Intent(this, ObjectListActivity::class.java))
            }
        }

        setupWorker()
        checkNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        // Appel API pour récupérer les droits utilisateur (et rafraîchir après login/logout)
        fetchUserAndSetupDashboard()
    }

    private fun fetchUserAndSetupDashboard() {
        lifecycleScope.launch {
            try {
                if (ApiClient.token == null) {
                    ApiClient.currentUserIsAdmin = false
                    ApiClient.currentUserIsPointRelais = false
                    ApiClient.currentUserEmail = null
                    ApiClient.currentUserHasDefaultPassword = false
                    showPasswordReminder = false
                    setupDashboardItems()
                    return@launch
                }

                // 1. Appel réseau vers /users/me
                val user: User = ApiClient.client.get(ApiClient.getUrl("users/me")).body()

                // 2. Mise à jour des infos dans le singleton ApiClient
                ApiClient.currentUserIsAdmin = user.isAdmin
                ApiClient.currentUserIsPointRelais = user.isPointRelais
                ApiClient.currentUserEmail = user.email
                ApiClient.currentUserCredits = user.credits
                ApiClient.currentUserHasDefaultPassword = user.hasDefaultPassword
                showPasswordReminder = user.hasDefaultPassword

                showPendingNotifications()

                // Update welcome text if user has a name (assuming User has prenom/nom)
                // binding.welcomeText.text = "Bonjour ${user.prenom ?: ""} !"

            } catch (e: Exception) {
                e.printStackTrace()
                // En cas d'erreur (ex: pas de réseau), on met les valeurs par défaut (non-admin)
                ApiClient.currentUserIsAdmin = false
                ApiClient.currentUserIsPointRelais = false
                ApiClient.currentUserEmail = null
                // Toast.makeText(this@MainActivity, "Mode hors ligne", Toast.LENGTH_SHORT).show()
            } finally {
                // 3. Construction du menu (que l'appel ait réussi ou échoué)
                setupDashboardItems()
                loadEvents()
            }
        }
    }

    /** Messages du serveur (ex. réservation prolongée car l'équipe est en congé) : affichés une fois puis marqués lus. */
    private fun showPendingNotifications() {
        lifecycleScope.launch {
            val repo = UserRepository()
            val notifs = repo.getNotifications()
            if (notifs.isEmpty()) return@launch
            androidx.appcompat.app.AlertDialog.Builder(this@MainActivity)
                .setTitle("Information")
                .setMessage(notifs.joinToString("\n\n") { it.message })
                .setPositiveButton("OK", null)
                .show()
            notifs.forEach { repo.markNotificationRead(it.id) }
        }
    }


    /** « Je suis inscrit » / « Me désinscrire » : demande confirmation puis appelle l'API. */
    private fun toggleEvent(ev: Evenement) {
        if (ApiClient.token == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            return
        }
        if (!ev.inscrit) {
            lifecycleScope.launch {
                if (EvenementRepository().sInscrire(ev.id)) {
                    events = events.map { if (it.id == ev.id) it.copy(inscrit = true) else it }
                    offerCalendar(ev)
                } else {
                    Toast.makeText(this@MainActivity, "Impossible d'enregistrer votre inscription", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Me désinscrire ?")
                .setMessage("Votre désinscription sera vérifiée par l'équipe. Le remboursement éventuel est traité manuellement. Pensez aussi à vous désinscrire sur Yapla.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Me désinscrire") { _, _ ->
                    lifecycleScope.launch {
                        if (EvenementRepository().seDesinscrire(ev.id)) {
                            events = events.map { if (it.id == ev.id) it.copy(inscrit = false) else it }
                            Toast.makeText(this@MainActivity, "Désinscription enregistrée", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(this@MainActivity, "Impossible de vous désinscrire", Toast.LENGTH_LONG).show()
                        }
                    }
                }
                .show()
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
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = android.provider.CalendarContract.Events.CONTENT_URI
                    putExtra(android.provider.CalendarContract.Events.TITLE, ev.titre)
                    putExtra(android.provider.CalendarContract.Events.EVENT_LOCATION, ev.adresse.orEmpty())
                    putExtra(android.provider.CalendarContract.Events.DESCRIPTION, ev.description.orEmpty())
                    if (start != null) {
                        putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                        putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, start + 2 * 60 * 60 * 1000L)
                    }
                }
                try {
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(this, "Aucune application agenda trouvée", Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun loadEvents() {
        lifecycleScope.launch { events = EvenementRepository().getEvenements() }
    }

    private fun setupDashboardItems() {
        // Liste des éléments accessibles à tous
        val items = mutableListOf(
            DashboardItem(getString(R.string.menu_lieux), R.drawable.ic_map_pin) {
                startActivity(Intent(this, LieuMapActivity::class.java))
            },

            DashboardItem(getString(R.string.menu_library), R.drawable.ic_objects) {
                startActivity(Intent(this, ObjectListActivity::class.java))
            },
            DashboardItem(getString(R.string.menu_my_reservations), R.drawable.ic_reservations) {
                if (ApiClient.token == null) {
                    val loginIntent = Intent(this, LoginActivity::class.java)
                    startActivity(loginIntent)
                } else {
                    startActivity(Intent(this, ReservationListActivity::class.java))
                }
            },
            DashboardItem("Mes Favoris", R.drawable.ic_heart) {
                if (ApiClient.token == null) {
                    startActivity(Intent(this, LoginActivity::class.java))
                } else {
                    startActivity(Intent(this, FavoriteListActivity::class.java))
                }
            },
            DashboardItem(getString(R.string.menu_profile), R.drawable.ic_profile) {
                if (ApiClient.token == null) {
                    val loginIntent = Intent(this, LoginActivity::class.java)
                    startActivity(loginIntent)
                } else {
                    startActivity(Intent(this, ProfileActivity::class.java))
                }
            }
        )

        // Ajout du scanner pour Admin ou Point Relais
        if (ApiClient.currentUserIsAdmin || ApiClient.currentUserIsPointRelais) {
            items.add(0, DashboardItem("Scanner QR Code", R.drawable.ic_scan) {
                checkCameraPermissionAndScan()
            })
        }

        // Ajout des éléments Admin SI l'utilisateur est admin
        if (ApiClient.currentUserIsAdmin) {
            items.add(DashboardItem(getString(R.string.menu_admin_create_object), R.drawable.ic_add_box) {
                startActivity(Intent(this, AdminCreateObjectActivity::class.java))
            })
            items.add(DashboardItem(getString(R.string.menu_admin_create_lieu), R.drawable.ic_map_pin) {
                startActivity(Intent(this, AdminCreateLieuActivity::class.java))
            })
            items.add(DashboardItem(getString(R.string.menu_admin_create_tag), R.drawable.ic_label) {
                startActivity(Intent(this, AdminCreateTagActivity::class.java))
            })
            items.add(DashboardItem("Statistiques", R.drawable.ic_chart) {
                startActivity(Intent(this, AdminStatsActivity::class.java))
            })
            items.add(DashboardItem("Objets en retard", R.drawable.ic_warning, alert = true) {
                startActivity(Intent(this, AdminAlertObjectsActivity::class.java))
            })
            items.add(DashboardItem("À vérifier", R.drawable.ic_check_circle) {
                startActivity(Intent(this, AdminVerificationActivity::class.java))
            })
            items.add(DashboardItem("En maintenance", R.drawable.ic_build) {
                startActivity(Intent(this, AdminMaintenanceObjectsActivity::class.java))
            })
            items.add(DashboardItem("Congé admin", R.drawable.ic_event) {
                startActivity(Intent(this, AdminCongesActivity::class.java))
            })
            items.add(DashboardItem(getString(R.string.menu_admin_reservations), R.drawable.ic_list) {
                startActivity(Intent(this, AdminReservationsActivity::class.java))
            })
            items.add(DashboardItem("Événements", R.drawable.ic_event) {
                startActivity(Intent(this, AdminEvenementsActivity::class.java))
            })
            items.add(DashboardItem("Créer un événement", R.drawable.ic_add_box) {
                startActivity(Intent(this, AdminCreateEvenementActivity::class.java))
            })
            items.add(DashboardItem("Désinscriptions à vérifier", R.drawable.ic_check_circle) {
                startActivity(Intent(this, AdminDesinscriptionsActivity::class.java))
            })
            items.add(DashboardItem("Réservations archivées", R.drawable.ic_reservations) {
                startActivity(Intent(this, AdminReservationsArchiveesActivity::class.java))
            })
            items.add(DashboardItem("Modifier un objet", R.drawable.ic_edit) {
                startActivity(Intent(this, AdminPickEditActivity::class.java).putExtra("TYPE", "objet"))
            })
            items.add(DashboardItem("Modifier un lieu", R.drawable.ic_edit) {
                startActivity(Intent(this, AdminPickEditActivity::class.java).putExtra("TYPE", "lieu"))
            })
            items.add(DashboardItem("Créer consommable", R.drawable.ic_cart) {
                startActivity(Intent(this, AdminCreateConsommableActivity::class.java))
            })
            items.add(DashboardItem("Modifier un consommable", R.drawable.ic_edit) {
                startActivity(Intent(this, AdminPickEditActivity::class.java).putExtra("TYPE", "consommable"))
            })
            items.add(DashboardItem("Supprimer un consommable", R.drawable.ic_delete, alert = true) {
                startActivity(Intent(this, AdminPickEditActivity::class.java).putExtra("TYPE", "consommable_suppr"))
            })
            items.add(DashboardItem("Supprimer un objet", R.drawable.ic_delete, alert = true) {
                startActivity(Intent(this, AdminDeleteObjectsActivity::class.java))
            })
            items.add(DashboardItem("Supprimer tag / lieu", R.drawable.ic_delete, alert = true) {
                startActivity(Intent(this, AdminDeleteMetaActivity::class.java))
            })
        }

        // Affichage final dans le RecyclerView
        dashboardItems = items
    }
}
