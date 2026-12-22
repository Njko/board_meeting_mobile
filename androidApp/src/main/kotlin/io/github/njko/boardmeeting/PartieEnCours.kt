package io.github.njko.boardmeeting

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Service de premier plan tant qu'une partie en ligne est ouverte : sans lui, Android coupe le réseau
 * de l'application quelques secondes après son passage en arrière-plan, et l'adversaire la voit
 * déconnectée. La notification « Partie en cours » ramène à la partie.
 */
class PartieEnCours : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.getStringExtra(CODE) ?: return START_NOT_STICKY.also { stopSelf() }
        val gestionnaire = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            gestionnaire.createNotificationChannel(NotificationChannel(CANAL, "Partie en cours", NotificationManager.IMPORTANCE_LOW))
        }
        val retour = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        @Suppress("DEPRECATION")
        val notification = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CANAL) else Notification.Builder(this))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Partie en cours")
            .setContentText("Touché-coulé, code $code : votre adversaire reste relié.")
            .setContentIntent(retour)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
        return START_NOT_STICKY
    }

    // Application balayée des récentes : la partie n'a plus d'écran, inutile de la garder en ligne.
    override fun onTaskRemoved(rootIntent: Intent?) = stopSelf()

    companion object {
        private const val CANAL = "partie"
        private const val CODE = "code"

        /** À appeler au premier plan (Android refuse de démarrer ce service depuis l'arrière-plan). */
        fun suivre(contexte: Context, code: String?) {
            val intent = Intent(contexte, PartieEnCours::class.java)
            if (code == null) {
                contexte.stopService(intent)
            } else if (Build.VERSION.SDK_INT >= 26) {
                contexte.startForegroundService(intent.putExtra(CODE, code))
            } else {
                contexte.startService(intent.putExtra(CODE, code))
            }
        }
    }
}
