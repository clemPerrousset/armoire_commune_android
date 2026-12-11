package fr.larmoirecommune.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.larmoirecommune.app.R
import fr.larmoirecommune.app.model.ReservationStatus
import fr.larmoirecommune.app.network.ApiClient
import fr.larmoirecommune.app.repository.ObjectRepository
import fr.larmoirecommune.app.ui.objects.ReservationListActivity
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Rappel de fin de réservation : une notification la veille au soir et une le jour même,
 * programmées dès la confirmation de la réservation (WorkManager survit au redémarrage du téléphone).
 */
object ReservationReminders {
    const val CHANNEL_ID = "reminder_channel"
    private const val EVE_HOUR = 18
    private const val DAY_HOUR = 9

    private const val KEY_RESERVATION_ID = "reservation_id"
    private const val KEY_OBJECT_NAME = "object_name"
    private const val KEY_KIND = "kind"
    const val KIND_EVE = "eve"
    const val KIND_DAY = "day"

    /** [dateFin] : date de fin renvoyée par le serveur (« 2026-12-16T… » ; seule la date compte). */
    fun schedule(context: Context, reservationId: Int, objectName: String, dateFin: String) {
        val end = parseDate(dateFin) ?: return
        val now = System.currentTimeMillis()
        val wm = WorkManager.getInstance(context)

        listOf(KIND_EVE to atHour(end, -1, EVE_HOUR), KIND_DAY to atHour(end, 0, DAY_HOUR)).forEach { (kind, at) ->
            if (at <= now) return@forEach // moment déjà passé
            val request = OneTimeWorkRequestBuilder<ReservationReminderWorker>()
                .setInitialDelay(at - now, TimeUnit.MILLISECONDS)
                .setInputData(
                    Data.Builder()
                        .putInt(KEY_RESERVATION_ID, reservationId)
                        .putString(KEY_OBJECT_NAME, objectName)
                        .putString(KEY_KIND, kind)
                        .build()
                )
                .addTag(tag(reservationId))
                .build()
            wm.enqueueUniqueWork(uniqueName(reservationId, kind), ExistingWorkPolicy.REPLACE, request)
        }
    }

    /** À appeler quand la réservation est annulée. */
    fun cancel(context: Context, reservationId: Int) {
        WorkManager.getInstance(context).cancelAllWorkByTag(tag(reservationId))
    }

    internal fun inputReservationId(d: Data) = d.getInt(KEY_RESERVATION_ID, -1)
    internal fun inputObjectName(d: Data) = d.getString(KEY_OBJECT_NAME).orEmpty()
    internal fun inputKind(d: Data) = d.getString(KEY_KIND) ?: KIND_DAY

    private fun tag(id: Int) = "reservation_reminder_$id"
    private fun uniqueName(id: Int, kind: String) = "reservation_reminder_${id}_$kind"

    private fun parseDate(iso: String): Calendar? = try {
        val (y, m, d) = iso.substringBefore("T").split("-").map { it.toInt() }
        Calendar.getInstance().apply { clear(); set(y, m - 1, d) }
    } catch (e: Exception) { null }

    private fun atHour(day: Calendar, dayOffset: Int, hour: Int): Long =
        (day.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, hour)
        }.timeInMillis

    /** Vrai si l'app peut afficher des notifications (permission Android 13+ ET réglage système). */
    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}

class ReservationReminderWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (ApiClient.token == null) return Result.success()

        val reservationId = ReservationReminders.inputReservationId(inputData)
        // Réservation annulée ou déjà rendue entre-temps : plus de rappel. Échec réseau : on rappelle quand même.
        val closed = listOf(
            ReservationStatus.ANNULEE, ReservationStatus.TERMINEE,
            ReservationStatus.RESTITUE, ReservationStatus.EN_VERIFICATION
        )
        val stillOpen = try {
            val res = ObjectRepository().getMyReservations().firstOrNull { it.id == reservationId }
            res == null || res.status !in closed
        } catch (e: Exception) { true }
        if (!stillOpen) return Result.success()

        showNotification(
            ReservationReminders.inputObjectName(inputData),
            ReservationReminders.inputKind(inputData),
            reservationId
        )
        return Result.success()
    }

    private fun showNotification(objectName: String, kind: String, reservationId: Int) {
        if (!ReservationReminders.canNotify(context)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                ReservationReminders.CHANNEL_ID, "Rappels", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Rappels pour vos réservations" }
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }

        val what = objectName.ifBlank { "votre objet" }
        val text = if (kind == ReservationReminders.KIND_EVE)
            "Demain, c'est la fin de votre réservation : pensez à rapporter « $what »."
        else
            "Aujourd'hui, dernier jour de votre réservation : rapportez « $what »."

        val open = PendingIntent.getActivity(
            context, reservationId,
            Intent(context, ReservationListActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, ReservationReminders.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("L'Armoire Commune")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        // Un identifiant par réservation et par type : le rappel du soir et celui du jour ne s'écrasent pas
        val notifId = 10_000 + reservationId * 2 + if (kind == ReservationReminders.KIND_EVE) 0 else 1
        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (e: SecurityException) { /* permission retirée entre-temps */ }
    }
}
