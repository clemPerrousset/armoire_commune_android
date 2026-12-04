package fr.larmoirecommune.app.utils

import java.text.NumberFormat
import java.util.Locale

/** Formats français des économies (€) et du CO₂ évité, partagés entre l'accueil et les stats admin. */
object BilanFormat {
    private const val NBSP = "\u00A0"

    /** Nombre + unité séparés, pour permettre une mise en forme différente (grand chiffre, petite unité). */
    data class Amount(val number: String, val unit: String) {
        override fun toString() = "$number$NBSP$unit"
    }

    private fun integer(v: Long): String = NumberFormat.getIntegerInstance(Locale.FRANCE).format(v)

    private fun oneDecimal(v: Double): String = NumberFormat.getNumberInstance(Locale.FRANCE).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 1
    }.format(v)

    /** 93.4 → « 93 € » (arrondi à l'euro). */
    fun euros(value: Double): Amount = Amount(integer(Math.round(value.coerceAtLeast(0.0))), "€")

    /** 56.7 → « 56,7 kg » ; à partir de 1000 kg → tonnes (« 1,2 t »). Sans le préfixe « ≈ ». */
    fun co2(kg: Double): Amount {
        val rounded = Math.round(kg.coerceAtLeast(0.0) * 10) / 10.0
        return if (rounded >= 1000.0) Amount(oneDecimal(rounded / 1000.0), "t")
        else Amount(oneDecimal(rounded), "kg")
    }
}
