package fr.larmoirecommune.app.ui.profile

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import fr.larmoirecommune.app.databinding.ActivityCreditsBinding
import fr.larmoirecommune.app.repository.UserRepository
import kotlinx.coroutines.launch

class CreditsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCreditsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCreditsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.btnBack.setOnClickListener { finish() }
        binding.tvCreditsRemaining.text = "…"
    }

    override fun onResume() {
        super.onResume()
        // Solde lu sur le serveur à chaque affichage (jamais la valeur gardée en mémoire)
        lifecycleScope.launch {
            val user = UserRepository().refreshMe()
            binding.tvCreditsRemaining.text = user?.credits?.toString() ?: "—"
        }
    }
}
