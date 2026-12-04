package fr.larmoirecommune.app.utils

import java.util.Calendar
import java.util.TimeZone

/** Règle de réservation : possible jusqu'au mercredi 16h (heure de Paris) pour le jeudi suivant. */
object BookingCalendar {
    private val PARIS: TimeZone = TimeZone.getTimeZone("Europe/Paris")

    /** Premier jeudi réservable, à minuit (champs de date de Paris recopiés dans le fuseau local). */
    fun firstBookableThursday(): Calendar {
        val paris = Calendar.getInstance(PARIS)
        val nowFields = Calendar.getInstance()
        nowFields.clear()
        nowFields.set(
            paris.get(Calendar.YEAR), paris.get(Calendar.MONTH), paris.get(Calendar.DAY_OF_MONTH),
            paris.get(Calendar.HOUR_OF_DAY), paris.get(Calendar.MINUTE)
        )
        val candidate = Calendar.getInstance()
        candidate.clear()
        candidate.set(paris.get(Calendar.YEAR), paris.get(Calendar.MONTH), paris.get(Calendar.DAY_OF_MONTH))
        while (candidate.get(Calendar.DAY_OF_WEEK) != Calendar.THURSDAY) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }
        val cutoff = candidate.clone() as Calendar
        cutoff.add(Calendar.DAY_OF_YEAR, -1)
        cutoff.set(Calendar.HOUR_OF_DAY, 16)
        if (!nowFields.before(cutoff)) candidate.add(Calendar.DAY_OF_YEAR, 7)
        return candidate
    }

    fun format(cal: Calendar): String = String.format(
        "%02d/%02d/%04d",
        cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR)
    )
}
