package fr.larmoirecommune.app.ui.auth

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import fr.larmoirecommune.app.databinding.ActivityLoginBinding
import fr.larmoirecommune.app.ui.home.MainActivity
import fr.larmoirecommune.app.viewmodel.LoginViewModel

class LoginActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLoginBinding
    private val viewModel: LoginViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        viewModel.loginResult.observe(this) { success ->
            if (success) {
                val finishOnly = intent.getBooleanExtra("FINISH_ONLY", false)
                if (finishOnly) {
                    finish()
                } else {
                    val mainIntent = Intent(this, MainActivity::class.java)
                    mainIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(mainIntent)
                    finish()
                }
            } else {
                Toast.makeText(this, "Erreur de connexion", Toast.LENGTH_SHORT).show()
            }
        }

        binding.loginButton.setOnClickListener {
            val email = binding.emailInput.text.toString()
            val password = binding.passwordInput.text.toString()
            viewModel.login(email, password)
        }

        // Plus d'inscription dans l'application : l'adhésion se fait sur le site (Yapla)
        binding.goToSignup.setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Pas de compte ?")
                .setMessage(
                    "Adhérez à l'association sur notre site, cela peut prendre plusieurs minutes " +
                        "pour prendre en compte l'inscription."
                )
                .setPositiveButton("Adhérer sur le site") { _, _ ->
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(ADHESION_URL)))
                    } catch (e: Exception) {
                        Toast.makeText(this, "Impossible d'ouvrir le site", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Annuler", null)
                .show()
        }
    }

    private companion object {
        const val ADHESION_URL = "https://l-armoire-commune.s2.yapla.com/fr/espace-membres"
    }
}
