package com.example.imsg

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import kotlinx.coroutines.flow.MutableStateFlow

object Bus {
    val tick = MutableStateFlow(0)
    fun ping() { tick.value = tick.value + 1 }
}

data class Msg(val id: Long, val threadId: Long, val address: String, val body: String, val date: Long, val mine: Boolean)
data class Convo(val threadId: Long, val address: String, val name: String, val snippet: String, val date: Long, val unread: Boolean)

object Repo {
    private val names = HashMap<String, String>()

    fun nameFor(ctx: Context, number: String): String {
        names[number]?.let { return it }
        var n = number
        try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) n = it.getString(0)
            }
        } catch (_: Exception) {}
        names[number] = n
        return n
    }

    fun convos(ctx: Context): List<Convo> {
        val out = LinkedHashMap<Long, Convo>()
        ctx.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf("_id", "thread_id", "address", "body", "date", "read", "type"),
            null, null, "date DESC LIMIT 3000"
        )?.use { c ->
            while (c.moveToNext()) {
                val t = c.getLong(1)
                if (!out.containsKey(t)) {
                    val a = c.getString(2) ?: ""
                    out[t] = Convo(t, a, nameFor(ctx, a), c.getString(3) ?: "", c.getLong(4), c.getInt(5) == 0 && c.getInt(6) == 1)
                }
            }
        }
        return out.values.toList()
    }

    fun messages(ctx: Context, thread: Long): List<Msg> {
        val list = ArrayList<Msg>()
        ctx.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf("_id", "thread_id", "address", "body", "date", "type"),
            "thread_id=?", arrayOf(thread.toString()), "date ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                list.add(Msg(c.getLong(0), c.getLong(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getLong(4), c.getInt(5) != 1))
            }
        }
        return list
    }

    fun markRead(ctx: Context, thread: Long) {
        try {
            val v = ContentValues().apply { put("read", 1) }
            ctx.contentResolver.update(Telephony.Sms.CONTENT_URI, v, "thread_id=? AND read=0", arrayOf(thread.toString()))
        } catch (_: Exception) {}
    }

    fun send(ctx: Context, to: String, text: String) {
        val sm: SmsManager = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java)
        else @Suppress("DEPRECATION") SmsManager.getDefault()
        try {
            sm.sendMultipartTextMessage(to, null, sm.divideMessage(text), null, null)
        } catch (_: Exception) {}
        try {
            val v = ContentValues().apply {
                put("address", to); put("body", text)
                put("date", System.currentTimeMillis()); put("read", 1); put("type", 2)
            }
            ctx.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, v)
        } catch (_: Exception) {}
        Bus.ping()
    }
}

/** Tapback reactions are stored locally only (SMS can't carry reactions). */
object Tap {
    private fun p(ctx: Context) = ctx.getSharedPreferences("tapbacks", Context.MODE_PRIVATE)
    fun all(ctx: Context): Map<Long, String> =
        p(ctx).all.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v.toString() } }.toMap()
    fun set(ctx: Context, id: Long, e: String?) {
        p(ctx).edit().apply { if (e == null) remove(id.toString()) else putString(id.toString(), e) }.apply()
    }
}
