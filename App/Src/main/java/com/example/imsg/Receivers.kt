package com.example.imsg

import android.app.*
import android.content.*
import android.os.IBinder
import android.provider.Telephony
import androidx.core.app.NotificationCompat

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(i) ?: return
        if (msgs.isEmpty()) return
        val from = msgs[0].originatingAddress ?: return
        val body = msgs.joinToString("") { it.messageBody ?: "" }
        try {
            val v = ContentValues().apply {
                put("address", from); put("body", body)
                put("date", System.currentTimeMillis()); put("read", 0); put("type", 1)
            }
            c.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, v)
        } catch (_: Exception) {}
        Notifier.show(c, Repo.nameFor(c, from), body)
        Bus.ping()
    }
}

class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {}
}

class RespondService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}

object Notifier {
    fun show(c: Context, title: String, text: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sms", "Messages", NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(c, "sms")
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(pi).setAutoCancel(true).build()
        try { nm.notify(System.currentTimeMillis().toInt(), n) } catch (_: SecurityException) {}
    }
}
