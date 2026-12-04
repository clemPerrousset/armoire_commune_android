package fr.larmoirecommune.app.ui.profile

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import fr.larmoirecommune.app.R
import fr.larmoirecommune.app.databinding.ActivityLegalBinding

/** Base des vues de texte légal : cartes natives (emoji + titre + texte), sans quitter l'application. */
abstract class LegalDocumentActivity : AppCompatActivity() {
    protected abstract val screenTitle: String
    protected abstract val headline: String
    protected abstract val intro: String
    protected abstract val sections: List<LegalSection>

    private lateinit var binding: ActivityLegalBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLegalBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.header.screenTitle.text = screenTitle
        binding.header.btnBack.setOnClickListener { finish() }

        val c = binding.legalContainer
        c.addView(text(headline, 22f, bold = true, color = R.color.mint_dark))
        c.addView(text(intro, 16f, topDp = 8))
        sections.forEach { c.addView(card(it)) }
        c.addView(contactButton())
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun params(topDp: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(topDp) }

    private fun text(
        value: CharSequence, sp: Float, bold: Boolean = false, topDp: Int = 0, color: Int = R.color.text_primary
    ) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(ContextCompat.getColor(context, color))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(0f, 1.15f)
        layoutParams = params(topDp)
    }

    private fun card(section: LegalSection): MaterialCardView {
        val card = MaterialCardView(this).apply {
            radius = dp(16).toFloat()
            cardElevation = dp(2).toFloat()
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.white))
            layoutParams = params(16)
        }
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        inner.addView(text("${section.emoji}  ${section.title}", 18f, bold = true, color = R.color.mint_dark))
        section.paragraphs.forEach { inner.addView(text(it, 16f, topDp = 8)) }
        section.bullets.forEach { (label, detail) ->
            val span = SpannableString("•  $label : $detail")
            span.setSpan(StyleSpan(Typeface.BOLD), 3, 3 + label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            inner.addView(text(span, 16f, topDp = 8))
        }
        card.addView(inner)
        return card
    }

    private fun contactButton() = MaterialButton(this).apply {
        text = "✉️  Nous écrire : ${LegalContent.CONTACT_EMAIL}"
        isAllCaps = false
        minimumHeight = dp(48)
        layoutParams = params(20).apply { bottomMargin = dp(16) }
        setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${LegalContent.CONTACT_EMAIL}")))
            } catch (e: Exception) {
                Toast.makeText(context, LegalContent.CONTACT_EMAIL, Toast.LENGTH_LONG).show()
            }
        }
    }
}

class PrivacyPolicyActivity : LegalDocumentActivity() {
    override val screenTitle = "Confidentialité"
    override val headline = "🔒 Protection de vos données personnelles"
    override val intro = LegalContent.privacyIntro
    override val sections = LegalContent.privacySections
}

class CookiePolicyActivity : LegalDocumentActivity() {
    override val screenTitle = "Cookies"
    override val headline = "🍪 Cookies et traceurs"
    override val intro = LegalContent.cookiesIntro
    override val sections = LegalContent.cookiesSections
}
