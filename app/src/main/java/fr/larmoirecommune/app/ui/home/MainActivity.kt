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
import fr.larmoirecommune.app.model.Bilan
import fr.larmoirecommune.app.model.User
import fr.larmoirecommune.app.ui.admin.AdminCreateEvenementActivity
import fr.larmoirecommune.app.ui.admin.AdminCreatePointRelaisActivity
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
    private var dashboardSections by mutableStateOf<List<DashboardSection>>(emptyList())
    private var pinnedItem by mutableStateOf<DashboardItem?>(null)
    private var showPasswordReminder by mutableStateOf(false)
    private var bilan by mutableStateOf<Bilan?>(null)

    // Mise à jour native Google Play (vérifiée à chaque retour sur l'accueil)
    // Créée dans onCreate : le contexte n'existe pas encore à l'initialisation du champ
    private lateinit var inAppUpdate: fr.larmoirecommune.app.utils.InAppUpdate

    private val requestCameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            startActivity(Intent(this, ScannerActivity::class.java))
        } else {
            Toast.makeText(this, "La permission caméra est nécessaire pour scanner des QR codes", Toast.LENGTH_LONG).show()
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
        inAppUpdate = fr.larmoirecommune.app.utils.InAppUpdate(this)
        setContent {
            HomeScreen(
                sections = dashboardSections,
                pinnedItem = pinnedItem,
                showPasswordReminder = showPasswordReminder,
                onPasswordReminderClick = { startActivity(Intent(this, ProfileActivity::class.java)) },
                bilan = bilan,
            ) {
                startActivity(Intent(this, ObjectListActivity::class.java))
            }
        }

        setupWorker()
        // La permission de notification n'est plus demandée au lancement : elle l'est à la
        // réservation, avec un écran explicatif (voir NotificationPermissionPrompt)
    }

    override fun onDestroy() {
        inAppUpdate.unregister()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        inAppUpdate.check()
        // Appel API pour récupérer les droits utilisateur (et rafraîchir après login/logout)
        fetchUserAndSetupDashboard()
    }

    private fun fetchUserAndSetupDashboard() {
        lifecycleScope.launch {
            try {
                if (ApiClient.token == null) {
                    ApiClient.clearSession()
                    showPasswordReminder = false
                    bilan = null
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
                // Le point relais (non admin) n'emprunte pas : pas de bilan économies / CO₂ sur sa home
                if (user.isPointRelais && !user.isAdmin) bilan = null else loadBilan()

                // Update welcome text if user has a name (assuming User has prenom/nom)
                // binding.welcomeText.text = "Bonjour ${user.prenom ?: ""} !"

            } catch (e: Exception) {
                e.printStackTrace()
                // En cas d'erreur (ex: pas de réseau), on met les valeurs par défaut (non-admin)
                ApiClient.currentUserIsAdmin = false
                ApiClient.currentUserIsPointRelais = false
                ApiClient.currentUserEmail = null
                bilan = null
                // Toast.makeText(this@MainActivity, "Mode hors ligne", Toast.LENGTH_SHORT).show()
            } finally {
                // 3. Construction du menu (que l'appel ait réussi ou échoué)
                setupDashboardItems()
            }
        }
    }

    /** Bilan économies / CO₂ de l'accueil : échec silencieux (l'entête reste simplement masqué). */
    private fun loadBilan() {
        lifecycleScope.launch {
            val result = UserRepository().getBilan()
            // Déconnecté entre-temps : on n'affiche rien
            bilan = if (ApiClient.token == null) null else result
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


    private fun setupDashboardItems() {
        // Liste des éléments accessibles à tous
        val items = listOf(
            DashboardItem(getString(R.string.menu_lieux), R.drawable.ic_map_pin) {
                startActivity(Intent(this, LieuMapActivity::class.java))
            },

            DashboardItem(getString(R.string.menu_library), R.drawable.ic_objects) {
                startActivity(Intent(this, ObjectListActivity::class.java))
            },
            DashboardItem("Événements", R.drawable.ic_event) {
                startActivity(Intent(this, EvenementsActivity::class.java))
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

        // Scanner QR (Admin ou Point Relais) : bandeau épinglé tout en haut, hors catégorie
        pinnedItem = if (ApiClient.currentUserIsAdmin || ApiClient.currentUserIsPointRelais) {
            DashboardItem("Scanner QR Code", R.drawable.ic_scan, Tone.TEAL) {
                checkCameraPermissionAndScan()
            }
        } else null

        // Point relais (non admin) : home réduite, centrée sur son lieu
        if (ApiClient.currentUserIsPointRelais && !ApiClient.currentUserIsAdmin) {
            dashboardSections = listOf(
                DashboardSection(
                    title = "📍 Mon point relais",
                    items = listOf(
                        DashboardItem("Réservations du lieu", R.drawable.ic_list) {
                            startActivity(Intent(this, AdminReservationsActivity::class.java).putExtra("POINT_RELAIS_MODE", true))
                        },
                        DashboardItem(getString(R.string.menu_library), R.drawable.ic_objects) {
                            startActivity(Intent(this, ObjectListActivity::class.java))
                        },
                        DashboardItem("Événements du lieu", R.drawable.ic_event) {
                            startActivity(Intent(this, EvenementsActivity::class.java).putExtra("POINT_RELAIS_MODE", true))
                        },
                        DashboardItem(getString(R.string.menu_profile), R.drawable.ic_profile) {
                            if (ApiClient.token == null) {
                                startActivity(Intent(this, LoginActivity::class.java))
                            } else {
                                startActivity(Intent(this, ProfileActivity::class.java))
                            }
                        }
                    )
                )
            )
            return
        }

        // Non-admin : la vue adhérent classique, inchangée (couleurs en alternance)
        if (!ApiClient.currentUserIsAdmin) {
            dashboardSections = listOf(DashboardSection(title = null, items = items))
            return
        }

        // Admin : 4 catégories. Code couleur par type d'action :
        // vert = consulter, turquoise = créer, jaune = modifier, rouge = supprimer / alerte.
        val consult = Tone.GREEN
        val create = Tone.TEAL
        val edit = Tone.YELLOW
        val danger = Tone.RED

        val terrain = DashboardSection(
            title = "📦 Terrain & suivi des prêts",
            subtitle = "Permanences, tournées des points relais, contrôle des retours",
            items = listOf(
                DashboardItem(getString(R.string.menu_admin_reservations), R.drawable.ic_list, consult) {
                    startActivity(Intent(this, AdminReservationsActivity::class.java))
                },
                DashboardItem("Objets en retard", R.drawable.ic_warning, danger) {
                    startActivity(Intent(this, AdminAlertObjectsActivity::class.java))
                },
                DashboardItem("À vérifier", R.drawable.ic_check_circle, consult) {
                    startActivity(Intent(this, AdminVerificationActivity::class.java))
                },
                DashboardItem("En maintenance", R.drawable.ic_build, consult) {
                    startActivity(Intent(this, AdminMaintenanceObjectsActivity::class.java))
                },
                DashboardItem("Réservations archivées", R.drawable.ic_reservations, consult) {
                    startActivity(Intent(this, AdminReservationsArchiveesActivity::class.java))
                },
            )
        )

        val catalogue = DashboardSection(
            title = "🛠️ Catalogue",
            subtitle = "Objets, consommables et tags",
            items = listOf(
                DashboardItem(getString(R.string.menu_admin_create_object), R.drawable.ic_add_box, create) {
                    startActivity(Intent(this, AdminCreateObjectActivity::class.java))
                },
                DashboardItem("Modifier un objet", R.drawable.ic_edit, edit) {
                    startActivity(Intent(this, AdminPickEditActivity::class.java).putExtra("TYPE", "objet"))
                },
                DashboardItem("Supprimer un objet", R.drawable.ic_delete, danger) {
                    startActivity(Intent(this, AdminDeleteObjectsActivity::class.java))
                },
                DashboardItem("Catalogue PDF", R.drawable.ic_list, consult) {
                    fr.larmoirecommune.app.ui.admin.CatalogueExport.exportAndSend(this)
                },
                DashboardItem("Créer consommable", R.drawable.ic_cart, create) {
                    startActivity(Intent(this, AdminCreateConsommableActivity::class.java))
                },
                DashboardItem("Modifier un consommable", R.drawable.ic_edit, edit) {
                    startActivity(Intent(this, AdminPickEditActivity::class.java).putExtra("TYPE", "consommable"))
                },
                DashboardItem("Supprimer un consommable", R.drawable.ic_delete, danger) {
                    startActivity(Intent(this, AdminPickEditActivity::class.java).putExtra("TYPE", "consommable_suppr"))
                },
                DashboardItem(getString(R.string.menu_admin_create_tag), R.drawable.ic_label, create) {
                    startActivity(Intent(this, AdminCreateTagActivity::class.java))
                },
                DashboardItem("Supprimer un tag", R.drawable.ic_delete, danger) {
                    startActivity(
                        Intent(this, AdminDeleteMetaActivity::class.java)
                            .putExtra(AdminDeleteMetaActivity.EXTRA_TYPE, AdminDeleteMetaActivity.TYPE_TAG)
                    )
                },
            )
        )

        val logistique = DashboardSection(
            title = "📍 Logistique",
            subtitle = "Lieux et points relais",
            items = listOf(
                DashboardItem(getString(R.string.menu_admin_create_lieu), R.drawable.ic_map_pin, create) {
                    startActivity(Intent(this, AdminCreateLieuActivity::class.java))
                },
                DashboardItem("Créer admin lieu", R.drawable.ic_profile, create) {
                    startActivity(Intent(this, AdminCreatePointRelaisActivity::class.java))
                },
                DashboardItem("Modifier un lieu", R.drawable.ic_edit, edit) {
                    startActivity(Intent(this, AdminPickEditActivity::class.java).putExtra("TYPE", "lieu"))
                },
                DashboardItem("Supprimer un lieu", R.drawable.ic_delete, danger) {
                    startActivity(
                        Intent(this, AdminDeleteMetaActivity::class.java)
                            .putExtra(AdminDeleteMetaActivity.EXTRA_TYPE, AdminDeleteMetaActivity.TYPE_LIEU)
                    )
                },
            )
        )

        val pilotage = DashboardSection(
            title = "📅 Événements & pilotage",
            subtitle = "Vie associative, planification et analyse de l'activité",
            items = listOf(
                DashboardItem("Gérer les événements", R.drawable.ic_event, edit) {
                    startActivity(Intent(this, AdminEvenementsActivity::class.java))
                },
                DashboardItem("Créer un événement", R.drawable.ic_add_box, create) {
                    startActivity(Intent(this, AdminCreateEvenementActivity::class.java))
                },
                DashboardItem("Statistiques", R.drawable.ic_chart, consult) {
                    startActivity(Intent(this, AdminStatsActivity::class.java))
                },
                DashboardItem("Congé admin", R.drawable.ic_event, edit) {
                    startActivity(Intent(this, AdminCongesActivity::class.java))
                },
            )
        )

        // Les boutons de la vue classique, regroupés pour qu'un admin puisse emprunter
        // sans mélanger ses actions personnelles avec la gestion (consultation = vert)
        val espaceAdherent = DashboardSection(
            title = "👤 Mon espace adhérent",
            subtitle = "Emprunter et suivre mes propres réservations",
            items = items.map { it.copy(tone = consult) }
        )

        dashboardSections = listOf(terrain, catalogue, logistique, pilotage, espaceAdherent)
    }
}
