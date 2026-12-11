package fr.larmoirecommune.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.ImageView
import androidx.compose.ui.viewinterop.AndroidView
import coil.load
import fr.larmoirecommune.app.R
import fr.larmoirecommune.app.model.Bilan
import fr.larmoirecommune.app.model.Evenement
import fr.larmoirecommune.app.network.ApiClient
import fr.larmoirecommune.app.ui.admin.EventFormat
import fr.larmoirecommune.app.utils.BilanFormat

// Palette tirée du logo
private val Teal = Color(0xFF066372)
// Blanc, comme le fond du logo (JPG non détouré) : tout reste au même niveau
private val PageBackground = Color.White
private val Grey = Color(0xFF6B7280)

enum class Tone(val start: Color, val end: Color) {
    TEAL(Color(0xFF0A7C8A), Color(0xFF055563)),
    YELLOW(Color(0xFFEDB544), Color(0xFFD4961C)),
    GREEN(Color(0xFFA2B64A), Color(0xFF7A8C2A)),
    RED(Color(0xFFEF6B5B), Color(0xFFC9392A)),
}

/**
 * Une tuile du tableau de bord.
 * [tone] = couleur imposée (code couleur par type d'action) ; null = alternance automatique
 * turquoise / jaune / vert, utilisée par la vue adhérent classique.
 */
data class DashboardItem(
    val title: String,
    val iconRes: Int,
    val tone: Tone? = null,
    val action: () -> Unit
)

/** Groupe de tuiles. [title] null = pas d'en-tête (vue adhérent classique). */
data class DashboardSection(
    val title: String?,
    val subtitle: String? = null,
    val items: List<DashboardItem>
)

@Composable
fun HomeScreen(
    sections: List<DashboardSection>,
    pinnedItem: DashboardItem? = null,
    showPasswordReminder: Boolean = false,
    onPasswordReminderClick: () -> Unit = {},
    bilan: Bilan? = null,
    onSearchClick: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(PageBackground)
            .systemBarsPadding()
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(R.drawable.logo_armoire),
                        contentDescription = "L'Armoire Commune",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .padding(top = 4.dp)
                    )
                }
            }
            // Action la plus fréquente en tournée : épinglée tout en haut, hors catégorie
            if (pinnedItem != null) {
                item(span = { GridItemSpan(maxLineSpan) }) { PinnedBanner(pinnedItem) }
            }
            if (showPasswordReminder) {
                item(span = { GridItemSpan(maxLineSpan) }) { PasswordReminder(onPasswordReminderClick) }
            }
            if (bilan != null) {
                item(span = { GridItemSpan(maxLineSpan) }) { BilanHeader(bilan) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { SearchBar(onSearchClick) }
            // Couleur imposée par l'item (vert = consulter, turquoise = créer, jaune = modifier,
            // rouge = supprimer / alerte) ; sinon turquoise, jaune, vert en alternance.
            val palette = listOf(Tone.TEAL, Tone.YELLOW, Tone.GREEN)
            var autoIndex = 0
            sections.forEach { section ->
                if (section.title != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader(section.title, section.subtitle)
                    }
                }
                val tones = section.items.map { it.tone ?: palette[autoIndex++ % palette.size] }
                itemsIndexed(section.items) { index, item ->
                    DashboardCard(item, tones[index])
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String?) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(
            text = title,
            color = Teal,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = Grey,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/** Bandeau pleine largeur, plus bas qu'une tuile : accès rapide au scanner QR. */
@Composable
private fun PinnedBanner(item: DashboardItem) {
    val shape = RoundedCornerShape(22.dp)
    val tone = item.tone ?: Tone.TEAL
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .shadow(4.dp, shape)
            .clip(shape)
            .background(Brush.linearGradient(listOf(tone.start, tone.end)))
            .clickable(onClick = item.action)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(item.iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(Color.White),
            modifier = Modifier.size(34.dp)
        )
        Text(
            text = item.title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp)
        )
    }
}

/**
 * Entête « Votre bilan » : économies réalisées et CO₂ évité grâce aux emprunts terminés.
 * N'est affiché par l'appelant que si le bilan est chargé (connecté, sans erreur).
 */
@Composable
fun BilanHeader(bilan: Bilan, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(4.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFE3F1F3), Color.White)))
            .border(1.dp, Color(0xFFD3E6E9), shape)
            .padding(16.dp)
    ) {
        Text(
            text = "Votre bilan 🌱",
            color = Teal,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        if (bilan.nbObjets <= 0) {
            Text(
                text = "Empruntez votre premier objet et suivez ici vos économies 🌱",
                color = Color(0xFF1F2937),
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BilanTile(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    emoji = "💶",
                    prefix = null,
                    amount = BilanFormat.euros(bilan.prixEconomise),
                    label = "économisés",
                    hint = "adhésion déduite",
                    tone = Tone.TEAL
                )
                BilanTile(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    emoji = "🌍",
                    prefix = "≈\u00A0", // le CO₂ est une estimation
                    amount = BilanFormat.co2(bilan.co2EconomiseKg),
                    label = "de CO₂ évités",
                    hint = "en empruntant plutôt qu'en achetant neuf",
                    tone = Tone.GREEN
                )
            }
            if (bilan.nbObjetsSansEstimation > 0) {
                Text(
                    text = "Certains objets n'ont pas encore d'estimation.",
                    color = Grey,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun BilanTile(
    modifier: Modifier,
    emoji: String,
    prefix: String?,
    amount: BilanFormat.Amount,
    label: String,
    hint: String,
    tone: Tone
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(tone.start, tone.end)))
            .padding(14.dp)
    ) {
        Text(text = emoji, fontSize = 22.sp)
        Text(
            text = buildAnnotatedString {
                if (prefix != null) withStyle(SpanStyle(fontSize = 16.sp)) { append(prefix) }
                append(amount.number)
                withStyle(SpanStyle(fontSize = 16.sp)) { append("\u00A0${amount.unit}") }
            },
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = hint,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun PasswordReminder(onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFFFFF4D6))
            .border(1.dp, Color(0xFFEDB544), shape)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Text(
            text = "Sécurisez votre compte",
            color = Color(0xFF7A5200),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Vous utilisez encore le mot de passe initial. Touchez ici pour le changer dans votre profil.",
            color = Color(0xFF7A5200),
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun SearchBar(onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, Color(0xFFE5E7EB), shape)
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = Grey,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = "Rechercher un objet...",
            color = Grey,
            fontSize = 15.sp,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun DashboardCard(item: DashboardItem, tone: Tone) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .shadow(4.dp, shape)
            .clip(shape)
            .background(Brush.linearGradient(listOf(tone.start, tone.end)))
            .clickable(onClick = item.action)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(item.iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(Color.White),
            modifier = Modifier.size(38.dp)
        )
        Text(
            text = item.title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp)
        )
    }
}

@Composable
internal fun EventCard(ev: Evenement, onOpenYapla: (String) -> Unit, onAddToCalendar: (Evenement) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, shape)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFE5E7EB), shape)
    ) {
        if (!ev.image.isNullOrBlank()) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        contentDescription = "Image de l'événement ${ev.titre}"
                    }
                },
                update = { it.load(ApiClient.getUrl(ev.image)) { crossfade(true) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clipToBounds()
            )
        }
        // Texte dans un cadre blanc sous la photo (jamais écrit sur l'image)
        Column(Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
            Text(
                text = ev.titre,
                color = Teal,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 2.dp)
            )
            Text(
                text = "📅 " + EventFormat.range(ev.dateDebut, ev.dateFin),
                color = Color(0xFF1F2937),
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
            if (!ev.adresse.isNullOrBlank()) {
                Text("📍 ${ev.adresse}", color = Color(0xFF1F2937), fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
            }
            if (!ev.description.isNullOrBlank()) {
                Text(
                    text = ev.description,
                    color = Grey,
                    fontSize = 14.sp,
                    maxLines = 4,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (!ev.urlYapla.isNullOrBlank()) {
                EventButton("S'inscrire sur Yapla", filled = true) { onOpenYapla(ev.urlYapla) }
            }
            EventButton("Ajouter à l'agenda", filled = false) { onAddToCalendar(ev) }
        }
    }
}

@Composable
private fun EventButton(label: String, filled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (filled) Teal else Color.White)
            .border(1.dp, Teal, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (filled) Color.White else Teal,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}
