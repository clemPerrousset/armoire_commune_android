package fr.larmoirecommune.app.ui.profile

/** Une carte de texte : emoji + titre, paragraphes libres et puces. */
data class LegalSection(
    val emoji: String,
    val title: String,
    val paragraphs: List<String> = emptyList(),
    val bullets: List<Pair<String, String>> = emptyList() // (libellé en gras, détail)
)

/**
 * Texte de la « Politique de Protection des Données Personnelles » de l'association
 * (document Yapla), reformulé en cartes lisibles dans l'application.
 */
object LegalContent {
    const val CONTACT_EMAIL = "contact@larmoirecommune.fr"

    val privacyIntro =
        "L'association L'Armoire Commune s'engage à protéger la vie privée et les données " +
            "personnelles de ses adhérents. Cette page vous explique comment nous collectons, " +
            "utilisons et partageons les informations que vous nous confiez."

    val privacySections = listOf(
        LegalSection(
            "🏛️", "1. Qui est responsable de vos données ?",
            paragraphs = listOf(
                "Association L'Armoire Commune (RNA : W211006454)\n" +
                    "2 rue des Corroyeurs, BAL U9\n21000 Dijon\n$CONTACT_EMAIL"
            )
        ),
        LegalSection(
            "🗂️", "2. Quelles données collectons-nous ?",
            paragraphs = listOf("Pour faire fonctionner le service, nous avons besoin de :"),
            bullets = listOf(
                "Identité" to "nom, prénom et date de naissance.",
                "Coordonnées" to "adresse postale, e-mail et numéro de téléphone.",
                "Facturation et justificatifs" to "informations liées à votre foyer ou votre structure.",
                "Activité sur l'application" to "historique de vos emprunts, retards éventuels, transactions et messages échangés avec l'association.",
                "Paiement" to "vos coordonnées de carte bancaire sont nécessaires au paiement en ligne et au dépôt de garantie. Elles sont cryptées et gérées de façon entièrement sécurisée par nos partenaires Yapla et Stripe."
            )
        ),
        LegalSection(
            "🎯", "3. Pourquoi utilisons-nous vos données ?",
            bullets = listOf(
                "Bibliothèque d'objets" to "la faire fonctionner et vous permettre d'emprunter.",
                "Communication" to "vous informer sur vos réservations ou la vie de l'association.",
                "Amélioration" to "améliorer notre application mobile et notre site web.",
                "Statistiques" to "produire des chiffres anonymisés pour nos rapports annuels ou nos partenaires financiers."
            )
        ),
        LegalSection(
            "👀", "4. Qui peut voir vos données ?",
            paragraphs = listOf("Vos données restent confidentielles. Nous ne les partageons pas, sauf dans les cas suivants :"),
            bullets = listOf(
                "L'équipe interne" to "salarié·es, membres du CA et bénévoles qui gèrent les permanences ou les ateliers.",
                "Les points-relais partenaires" to "uniquement les informations strictement nécessaires à la remise et à la réception de vos objets.",
                "Nos prestataires techniques" to "hébergement de l'application et prestataires de paiement (Yapla, Stripe), soumis aux mêmes principes de protection.",
                "Obligation légale" to "si la loi nous y oblige, par exemple en cas de vol ou de fraude."
            )
        ),
        LegalSection(
            "⏳", "5. Combien de temps les conservons-nous ?",
            paragraphs = listOf(
                "Le temps nécessaire aux finalités ci-dessus, soit 3 ans à partir de votre dernier contact avec nous.",
                "Au-delà, vos données ne sont conservées que pour respecter nos obligations légales ou réglementaires, ou pour établir la preuve d'un droit ou d'un contrat."
            )
        ),
        LegalSection(
            "✅", "6. Quels sont vos droits ?",
            paragraphs = listOf("Vous gardez le contrôle total sur vos données. Vous pouvez demander à :"),
            bullets = listOf(
                "Voir" to "vos données.",
                "Corriger" to "vos données.",
                "Supprimer" to "vos données.",
                "Exporter" to "vos données vers un tiers (portabilité).",
                "Retirer" to "votre accord à tout moment et renoncer à utiliser le service."
            )
        )
    )

    val cookiesIntro =
        "Lors de votre navigation sur notre site internet et notre espace de paiement (gérés par " +
            "notre partenaire Yapla) ou dans l'application mobile, des cookies ou traceurs peuvent " +
            "être déposés sur votre appareil."

    val cookiesSections = listOf(
        LegalSection(
            "🍪", "Qu'est-ce qu'un cookie ?",
            paragraphs = listOf(
                "Un petit fichier texte enregistré par le navigateur de votre appareil. Il mémorise des informations " +
                    "sur votre visite pour faciliter la navigation, améliorer nos services et mesurer l'impact de nos actions de communication."
            )
        ),
        LegalSection(
            "🔧", "Les cookies que nous utilisons",
            paragraphs = listOf("Les cookies strictement nécessaires au fonctionnement ne peuvent pas être refusés. Les autres sont paramétrables :"),
            bullets = listOf(
                "Techniques et de sécurité" to "indispensables au maintien de votre session ; ils intègrent des outils (comme Sentry) pour surveiller les erreurs techniques.",
                "Mesure d'audience et de performance" to "statistiques de consultation (Analytics), performances du site (Amplitude) et parcours de navigation pour améliorer l'interface (Hotjar).",
                "Publicitaires et réseaux sociaux" to "performance d'éventuelles campagnes (Google Ads) et repérage des visiteurs venant de publications Facebook (Facebook Pixel)."
            )
        ),
        LegalSection(
            "🎛️", "Comment gérer vos préférences ?",
            paragraphs = listOf(
                "L'Armoire Commune respecte vos choix. Lors de votre visite, un bandeau vous permet d'activer ou désactiver chaque catégorie de cookies, " +
                    "ou de choisir « Tout accepter » ou « Tout refuser » (hors cookies strictement nécessaires)."
            )
        )
    )
}
