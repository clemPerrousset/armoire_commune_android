package fr.larmoirecommune.app.ui.profile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import fr.larmoirecommune.app.R
import fr.larmoirecommune.app.databinding.ActivityProfileBinding
import fr.larmoirecommune.app.network.ApiClient
import fr.larmoirecommune.app.ui.profile.FavoriteListActivity
import fr.larmoirecommune.app.ui.profile.HistoryListActivity
import fr.larmoirecommune.app.ui.home.MainActivity
import fr.larmoirecommune.app.ui.objects.ReservationListActivity
import fr.larmoirecommune.app.utils.ProfileManager
import android.widget.EditText
import android.view.View
import android.view.WindowManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import android.view.inputmethod.EditorInfo
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.snackbar.Snackbar
import fr.larmoirecommune.app.databinding.DialogChangePasswordBinding
import android.text.InputType
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import fr.larmoirecommune.app.repository.UserRepository
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import coil.load
import coil.transform.CircleCropTransformation
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import androidx.core.content.FileProvider
import io.ktor.client.call.body
import io.ktor.client.request.get

class ProfileActivity : AppCompatActivity() {
    private lateinit var binding: ActivityProfileBinding
    private lateinit var profileManager: ProfileManager
    private var tempCameraUri: Uri? = null
    private var serverHasName = false

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri?.let {
            saveImageLocally(it)
        }
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { success: Boolean ->
        if (success) {
            tempCameraUri?.let {
                profileManager.avatarUri = it.toString()
                loadAvatar(it)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        profileManager = ProfileManager(this)

        setupHeader()
        setupMenuOptions()
        loadProfileData()
        setupEditListeners()
        if (ApiClient.currentUserIsPointRelais && !ApiClient.currentUserIsAdmin) simplifyForPointRelais()
    }

    /**
     * Compte point relais : profil réduit à l'essentiel (mot de passe, FAQ, politiques, aide, déconnexion).
     * Pas d'adhésion, de crédits, de réservations, d'historique ni de favoris.
     */
    private fun simplifyForPointRelais() {
        // Carte « Adhésion » (type, ancienneté, téléphone, crédits)
        (binding.tvMemberType.parent.parent as View).visibility = View.GONE
        // Section « Mon activité » : libellé + carte (réservations, historique, favoris)
        binding.labelActivite.visibility = View.GONE
        (binding.btnMyReservations.root.parent.parent as View).visibility = View.GONE
        // « Mes crédits » et le séparateur qui le suit
        val helpList = binding.btnCredits.root.parent as android.view.ViewGroup
        val creditsIndex = helpList.indexOfChild(binding.btnCredits.root)
        helpList.getChildAt(creditsIndex + 1)?.visibility = View.GONE
        binding.btnCredits.root.visibility = View.GONE
    }

    override fun onResume() {
        super.onResume()
        loadAccountInfo()
    }

    private fun loadProfileData() {
        // Le nom du serveur remplace cette valeur dès que /users/me répond (voir loadAccountInfo)
        binding.profileName.text = profileManager.userName ?: "Chargement…"
        binding.profileEmail.text = ApiClient.currentUserEmail ?: "Membre"
        binding.tvCredits.text = "Crédits : chargement…"
        profileManager.avatarUri?.let {
            loadAvatar(Uri.parse(it))
        }
    }

    /** Crédits, date de création du compte, téléphone et type d'adhésion : rafraîchis depuis /users/me. */
    private fun loadAccountInfo() {
        lifecycleScope.launch {
            try {
                val user = UserRepository().refreshMe()
                if (user == null) {
                    binding.tvCredits.text = "Crédits indisponibles (${UserRepository.lastRefreshError})"
                    return@launch
                }
                binding.tvCredits.text = "${user.credits} crédit(s) restant(s)"
                // Le nom du serveur prime toujours et n'est jamais recopié en local ;
                // le nom saisi à la main ne sert que si le compte n'en a pas
                val fullName = "${user.prenom} ${user.nom}".trim()
                serverHasName = fullName.isNotBlank()
                binding.profileName.text = fullName.ifBlank { profileManager.userName ?: "Touchez pour saisir votre nom" }
                binding.tvMemberType.text = when (user.typeAdhesion) {
                    "solidaire" -> "Adhérent·e solidaire"
                    "bienfaiteur" -> "Bienfaiteur·ice / Structure"
                    "soutien" -> "Ateliers / Soutien"
                    else -> "Adhérent·e"
                }
                user.createdAt?.takeIf { it.length >= 10 }?.let {
                    val p = it.substring(0, 10).split("-")
                    binding.tvMemberSince.text = "Compte créé le ${p[2]}/${p[1]}/${p[0]}"
                    binding.tvMemberSince.visibility = View.VISIBLE
                }
                user.telephone?.takeIf { it.isNotBlank() }?.let {
                    binding.tvPhone.text = "Téléphone : $it"
                    binding.tvPhone.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun loadAvatar(uri: Uri) {
        binding.avatar.load(uri) {
            crossfade(true)
            transformations(CircleCropTransformation())
            placeholder(R.drawable.ic_profile)
            error(R.drawable.ic_profile)
        }
        // Remove padding and tint when image is loaded
        binding.avatar.setPadding(0, 0, 0, 0)
        binding.avatar.imageTintList = null
    }

    private fun saveImageLocally(sourceUri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(sourceUri)
            val fileName = "profile_${UUID.randomUUID()}.jpg"
            val imagesDir = File(filesDir, "images").apply { if (!exists()) mkdirs() }
            val destFile = File(imagesDir, fileName)

            inputStream?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }

            val internalUri = Uri.fromFile(destFile)
            profileManager.avatarUri = internalUri.toString()
            loadAvatar(internalUri)

        } catch (e: Exception) {
            e.printStackTrace()
            // Optional: Show toast or handle error
        }
    }

    private fun setupEditListeners() {
        binding.avatarContainer.setOnClickListener {
            showImageSourceDialog()
        }

        binding.nameContainer.setOnClickListener {
            if (serverHasName) {
                Snackbar.make(binding.root, "Votre nom est celui de votre adhésion (contactez l'association pour le modifier)", Snackbar.LENGTH_LONG).show()
            } else {
                showNameEditDialog()
            }
        }
    }

    private fun showImageSourceDialog() {
        val options = arrayOf("Galerie", "Appareil photo")
        AlertDialog.Builder(this)
            .setTitle("Changer l'avatar")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    1 -> startCamera()
                }
            }
            .show()
    }

    private fun startCamera() {
        val imagesDir = File(filesDir, "images").apply { if (!exists()) mkdirs() }
        val photoFile = File(imagesDir, "camera_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", photoFile)
        tempCameraUri = uri
        takePhoto.launch(uri)
    }

    private fun showNameEditDialog() {
        val editText = EditText(this)
        editText.setText(profileManager.userName)
        val container = LinearLayout(this)
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(48, 16, 48, 16)
        editText.layoutParams = params
        container.addView(editText)

        AlertDialog.Builder(this)
            .setTitle("Modifier votre nom")
            .setView(container)
            .setPositiveButton("Enregistrer") { _, _ ->
                val newName = editText.text.toString()
                if (newName.isNotBlank()) {
                    profileManager.userName = newName
                    binding.profileName.text = newName
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun setupHeader() {
        binding.btnBack.setOnClickListener { finish() }
    }

    private fun setupMenuOptions() {
        // Mes Emprunts
        with(binding.btnMyReservations) {
            optionIcon.setImageResource(R.drawable.ic_reservations)
            optionTitle.text = "Mes réservations"
            root.setOnClickListener {
                startActivity(Intent(this@ProfileActivity, ReservationListActivity::class.java))
            }
        }

        // Historique (Mock)
        with(binding.btnHistory) {
            optionIcon.setImageResource(R.drawable.ic_history)
            optionTitle.text = "Historique"
            root.setOnClickListener {
                startActivity(Intent(this@ProfileActivity, HistoryListActivity::class.java))
            }
        }

        // Favoris (Mock)
        with(binding.btnFavorites) {
            optionIcon.setImageResource(R.drawable.ic_heart)
            optionTitle.text = "Favoris"
            root.setOnClickListener {
                startActivity(Intent(this@ProfileActivity, FavoriteListActivity::class.java))
            }
        }

        // FAQ
        with(binding.btnFaq) {
            optionIcon.setImageResource(R.drawable.ic_help)
            optionTitle.text = "FAQ"
            root.setOnClickListener {
                startActivity(Intent(this@ProfileActivity, FaqActivity::class.java))
            }
        }

        // Politique de confidentialité et cookies : lues dans l'application, sans navigateur
        with(binding.btnPrivacy) {
            optionIcon.setImageResource(R.drawable.ic_admin)
            optionTitle.text = "🔒 Politique de confidentialité"
            root.setOnClickListener {
                startActivity(Intent(this@ProfileActivity, PrivacyPolicyActivity::class.java))
            }
        }
        with(binding.btnCookies) {
            optionIcon.setImageResource(R.drawable.ic_admin)
            optionTitle.text = "🍪 Cookies et traceurs"
            root.setOnClickListener {
                startActivity(Intent(this@ProfileActivity, CookiePolicyActivity::class.java))
            }
        }

        // Support
        with(binding.btnSupport) {
            optionIcon.setImageResource(R.drawable.ic_help)
            optionTitle.text = "J'ai besoin d'aide"
            root.setOnClickListener {
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:support@larmoirecommune.fr")
                    putExtra(Intent.EXTRA_SUBJECT, "Demande d'aide - L'Armoire Commune")
                }
                startActivity(intent)
            }
        }

        // Changer le mot de passe
        with(binding.btnChangePassword) {
            optionIcon.setImageResource(R.drawable.ic_admin)
            optionTitle.text = "Changer mon mot de passe"
            root.setOnClickListener { showChangePasswordDialog() }
        }

        // Crédits
        with(binding.btnCredits) {
            optionIcon.setImageResource(R.drawable.ic_reservations)
            optionTitle.text = "Mes crédits"
            root.setOnClickListener {
                startActivity(Intent(this@ProfileActivity, CreditsActivity::class.java))
            }
        }

        // Logout
        binding.logoutButton.setOnClickListener {
            logout()
        }
    }

    private fun showChangePasswordDialog() {
        val sheet = BottomSheetDialog(this)
        val ui = DialogChangePasswordBinding.inflate(layoutInflater)
        // Contenu défilable + marge basse = hauteur du clavier : la feuille ne dépasse jamais l'écran
        val scroll = NestedScrollView(this).apply { addView(ui.root) }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            v.updatePadding(bottom = maxOf(ime, bars))
            insets
        }
        sheet.setContentView(scroll)
        sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheet.behavior.skipCollapsed = true

        // Les erreurs disparaissent dès que l'utilisateur corrige le champ
        listOf(ui.inputCurrent to ui.layoutCurrent, ui.inputNew to ui.layoutNew, ui.inputConfirm to ui.layoutConfirm)
            .forEach { (input, layout) -> input.doAfterTextChanged { layout.error = null } }

        fun setLoading(loading: Boolean) {
            ui.progress.visibility = if (loading) View.VISIBLE else View.INVISIBLE
            ui.btnSave.isEnabled = !loading
            ui.btnCancel.isEnabled = !loading
            sheet.setCancelable(!loading)
        }

        fun submit() {
            val currentPwd = ui.inputCurrent.text.toString()
            val newPwd = ui.inputNew.text.toString()
            when {
                currentPwd.isEmpty() -> ui.layoutCurrent.error = "Saisissez votre mot de passe actuel"
                newPwd.length < 6 -> ui.layoutNew.error = "6 caractères minimum"
                newPwd == "123456" -> ui.layoutNew.error = "Choisissez un mot de passe différent du mot de passe initial"
                newPwd != ui.inputConfirm.text.toString() -> ui.layoutConfirm.error = "Les mots de passe ne correspondent pas"
                else -> {
                    setLoading(true)
                    lifecycleScope.launch {
                        val error = UserRepository().changePassword(currentPwd, newPwd)
                        setLoading(false)
                        if (error == null) {
                            ApiClient.currentUserHasDefaultPassword = false
                            sheet.dismiss()
                            Snackbar.make(binding.root, "Mot de passe modifié", Snackbar.LENGTH_LONG).show()
                        } else if (error.contains("actuel", ignoreCase = true)) {
                            ui.layoutCurrent.error = error
                        } else {
                            ui.layoutNew.error = error
                        }
                    }
                }
            }
        }

        ui.btnSave.setOnClickListener { submit() }
        ui.btnCancel.setOnClickListener { sheet.dismiss() }
        ui.inputConfirm.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { submit(); true } else false
        }
        // Pas de focus automatique : le clavier s'ouvre au toucher d'un champ, après l'animation de la feuille
        sheet.show()
    }

    private fun logout() {
        ApiClient.clearSession()

        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}
