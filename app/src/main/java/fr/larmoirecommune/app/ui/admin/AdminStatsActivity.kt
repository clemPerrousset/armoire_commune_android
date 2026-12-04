package fr.larmoirecommune.app.ui.admin

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.google.android.material.datepicker.MaterialDatePicker
import fr.larmoirecommune.app.R
import fr.larmoirecommune.app.databinding.ActivityAdminStatsBinding
import fr.larmoirecommune.app.databinding.ItemKpiBinding
import fr.larmoirecommune.app.databinding.ItemStatRowBinding
import fr.larmoirecommune.app.model.NomCount
import fr.larmoirecommune.app.model.StatsResponse
import fr.larmoirecommune.app.repository.AdminRepository
import fr.larmoirecommune.app.ui.common.BarChartView
import fr.larmoirecommune.app.utils.BilanFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Vue statistiques (admin) : filtre semaine / mois / trimestre / année / dates libres, chiffres clés, graphique
 * dans le temps, classements, et export PDF envoyé par e-mail par le serveur.
 */
class AdminStatsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAdminStatsBinding
    private val repository = AdminRepository()
    private var periode = "mois"
    // Plage choisie via « Dates… » (YYYY-MM-DD), utilisée quand periode == "custom"
    private var customDebut: String? = null
    private var customFin: String? = null
    // Dernier bouton de période « classique » : sert à annuler l'ouverture du sélecteur de dates
    private var previousButtonId = R.id.btnMois
    private var restoringToggle = false
    // Libellé de la période pour l'objet du mail
    private var exportLabel = ""

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminStatsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.header.screenTitle.text = "Statistiques"
        binding.header.btnBack.setOnClickListener { finish() }

        binding.periodToggle.check(R.id.btnMois)
        binding.periodToggle.addOnButtonCheckedListener { _, id, checked ->
            // « Dates… » est géré par son clic (chargement une fois la plage validée)
            if (!checked || restoringToggle || id == R.id.btnDates) return@addOnButtonCheckedListener
            periode = when (id) {
                R.id.btnSemaine -> "semaine"
                R.id.btnTrimestre -> "trimestre"
                R.id.btnAnnee -> "annee"
                else -> "mois"
            }
            previousButtonId = id
            load()
        }
        binding.btnDates.setOnClickListener { pickDateRange() }
        binding.btnExport.setOnClickListener { exportPdf() }
        load()
    }

    private fun load() {
        binding.progressBar.visibility = View.VISIBLE
        binding.content.visibility = View.GONE
        lifecycleScope.launch {
            val stats = repository.getStats(periode, customDebut, customFin)
            binding.progressBar.visibility = View.GONE
            if (stats == null) {
                Toast.makeText(this@AdminStatsActivity, "Impossible de charger les statistiques", Toast.LENGTH_LONG).show()
                return@launch
            }
            render(stats)
            binding.content.visibility = View.VISIBLE
        }
    }

    private fun render(s: StatsResponse) {
        val range = "du ${frDate(s.debut)} au ${frDate(s.fin)}"
        if (periode == "custom") {
            binding.periodLabel.text = "Période personnalisée · $range"
            exportLabel = range
        } else {
            binding.periodLabel.text = "${s.periodeLabel} · $range"
            exportLabel = s.periodeLabel
        }
        val a = s.activite
        val n = s.snapshot

        fillKpis(
            binding.kpiActivity, listOf(
                Kpi(a.reservations.toString(), "Objets réservés"),
                Kpi(a.objetsRendus.toString(), "Objets rendus"),
                Kpi(a.semainesReservees.toString(), "Semaines réservées"),
                Kpi(a.creditsConsommes.toString(), "Crédits consommés"),
                Kpi("${a.annulations} (${"%.0f".format(a.tauxAnnulation)} %)", "Annulations"),
                Kpi(a.emprunteursActifs.toString(), "Emprunteurs actifs"),
                Kpi(a.objetsDistinctsReserves.toString(), "Objets différents réservés"),
                Kpi(a.nouveauxInscrits.toString(), "Nouveaux inscrits"),
                Kpi(BilanFormat.euros(a.prixEconomiseEur).toString(), "Économie réalisée"),
                Kpi("≈\u00A0${BilanFormat.co2(a.co2EconomiseKg)}", "CO₂ évité"),
            )
        )
        fillKpis(
            binding.kpiSnapshot, listOf(
                Kpi(n.utilisateursInscrits.toString(), "Utilisateurs inscrits"),
                Kpi(n.pointsRelais.toString(), "Points relais"),
                Kpi(n.objetsTotal.toString(), "Objets au catalogue"),
                Kpi(n.objetsEmpruntes.toString(), "Empruntés en ce moment"),
                Kpi(n.objetsEnVerification.toString(), "En vérification (révision)"),
                Kpi(n.objetsEnMaintenance.toString(), "En maintenance"),
                Kpi(n.objetsEnRetard.toString(), "En retard", alert = n.objetsEnRetard > 0),
                Kpi(n.lieux.toString(), "Lieux de retrait"),
            )
        )

        binding.chart.setData(
            s.series.labels,
            listOf(
                BarChartView.Series("Réservations", getColor(R.color.mint_primary), s.series.reservations),
                BarChartView.Series("Retours", getColor(R.color.status_reserved), s.series.retours),
            )
        )

        fillRows(binding.statusList, n.reservationsParStatut.map { it.label to it.nombre })
        fillList(binding.titleTop, binding.cardTop, binding.topList, a.topObjets)
        fillList(binding.titleCategories, binding.cardCategories, binding.categoriesList, a.parCategorie)
        fillList(binding.titleLieux, binding.cardLieux, binding.lieuxList, a.parLieu)

        binding.footnote.text = "Généré le ${s.genereLe}. « Réservations » est compté à la date de début du prêt, " +
            "« retours » à la date de fin prévue des prêts restitués. " +
            "Les nouveaux inscrits ne comptent que les comptes créés depuis l'ajout de cette statistique. " +
            "L'économie réalisée et le CO₂ évité sont des estimations : le total compte chaque objet une seule fois " +
            "par emprunteur et exclut les adhésions." +
            (if (a.objetsSansEstimation > 0) " ${a.objetsSansEstimation} objet(s) sans estimation ne sont pas comptés." else "")
    }

    // --- Période personnalisée ---

    private val isoFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    // Le sélecteur de dates travaille en millisecondes UTC à minuit
    private fun utcMillisToIso(ms: Long): String = isoFormat.format(Date(ms))

    private fun isoToUtcMillis(iso: String): Long? = try {
        isoFormat.parse(iso)?.time
    } catch (e: ParseException) {
        null
    }

    /** Remet le bouton de période précédent si l'utilisateur abandonne le choix de dates. */
    private fun restoreToggle() {
        if (periode == "custom") return // une plage valide est déjà affichée
        restoringToggle = true
        binding.periodToggle.check(previousButtonId)
        restoringToggle = false
    }

    private fun pickDateRange() {
        val builder = MaterialDatePicker.Builder.dateRangePicker().setTitleText("Choisir la période")
        val d = customDebut
        val f = customFin
        if (periode == "custom" && d != null && f != null) {
            val start = isoToUtcMillis(d)
            val end = isoToUtcMillis(f)
            if (start != null && end != null) builder.setSelection(androidx.core.util.Pair(start, end))
        }
        val picker = builder.build()
        picker.addOnPositiveButtonClickListener { selection ->
            val start = selection.first
            val end = selection.second
            if (start == null || end == null) {
                restoreToggle()
            } else {
                customDebut = utcMillisToIso(start)
                customFin = utcMillisToIso(end)
                periode = "custom"
                load()
            }
        }
        picker.addOnNegativeButtonClickListener { restoreToggle() }
        picker.addOnCancelListener { restoreToggle() }
        picker.show(supportFragmentManager, "stats_date_range")
    }

    private data class Kpi(val value: String, val label: String, val alert: Boolean = false)

    private fun fillKpis(container: LinearLayout, kpis: List<Kpi>) {
        container.removeAllViews()
        kpis.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }
            pair.forEachIndexed { i, k ->
                val card = ItemKpiBinding.inflate(layoutInflater, row, false)
                card.kpiValue.text = k.value
                card.kpiLabel.text = k.label
                if (k.alert) card.kpiValue.setTextColor(getColor(R.color.status_unavailable))
                (card.root.layoutParams as LinearLayout.LayoutParams).apply {
                    if (i == 0) marginEnd = dp(4) else marginStart = dp(4)
                }
                row.addView(card.root)
            }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f)) // garde la largeur
            container.addView(row)
        }
    }

    private fun fillRows(container: LinearLayout, rows: List<Pair<String, Int>>) {
        container.removeAllViews()
        rows.forEach { (label, value) ->
            val row = ItemStatRowBinding.inflate(layoutInflater, container, false)
            row.rowLabel.text = label
            row.rowValue.text = value.toString()
            container.addView(row.root)
        }
    }

    private fun fillList(title: TextView, card: MaterialCardView, container: LinearLayout, items: List<NomCount>) {
        val visible = if (items.isEmpty()) View.GONE else View.VISIBLE
        title.visibility = visible
        card.visibility = visible
        fillRows(container, items.map { it.nom to it.reservations })
    }

    // --- Export PDF : généré par le serveur, envoyé depuis l'application e-mail du téléphone ---

    private fun exportPdf() {
        binding.btnExport.isEnabled = false
        binding.progressBar.visibility = View.VISIBLE
        lifecycleScope.launch {
            val pdf = repository.downloadStatsPdf(periode, customDebut, customFin)
            binding.progressBar.visibility = View.GONE
            binding.btnExport.isEnabled = true
            if (pdf == null) {
                Toast.makeText(this@AdminStatsActivity, "Impossible de générer le rapport", Toast.LENGTH_LONG).show()
                return@launch
            }
            val dir = File(cacheDir, "reports").apply { mkdirs() }
            val d = customDebut
            val f = customFin
            val suffix = if (periode == "custom" && d != null && f != null) "$d-au-$f" else periode
            val file = File(dir, "statistiques-$suffix.pdf")
            withContext(Dispatchers.IO) { file.writeBytes(pdf) }
            sendByEmail(file)
        }
    }

    /** Ouvre l'application e-mail du téléphone : destinataire, objet, texte et PDF en pièce jointe sont préremplis. */
    private fun sendByEmail(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val label = exportLabel
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822" // limite le choix aux applications e-mail
            putExtra(Intent.EXTRA_EMAIL, arrayOf(CONTACT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, "L'Armoire Commune - statistiques ($label)")
            putExtra(
                Intent.EXTRA_TEXT,
                "Bonjour,\n\nVeuillez trouver ci-joint le rapport d'activité de l'Armoire Commune ($label).\n"
            )
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("rapport", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(intent, "Envoyer le rapport avec"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Aucune application e-mail trouvée sur ce téléphone", Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val CONTACT_EMAIL = "contact@larmoirecommune.fr"
    }

    /** « 2030-01-15 » → « 15/01/2030 » */
    private fun frDate(iso: String): String {
        val p = iso.split("-")
        return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso
    }
}
