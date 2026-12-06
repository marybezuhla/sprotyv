package ua.sprotyv.ui

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The tourniquets put on now: one or several people (a strike can wound many). Each has its number,
 * the time it went on and an optional short note ("girl, left arm") to tell people apart.
 *
 * The times are kept outside the encrypted data on purpose, so they work at once from a card, even
 * with "Mine" locked (a decision on record). The notes are about people, so they are encrypted with
 * a key of the phone's keystore that works only while the phone is unlocked, as the database key and
 * the child's copy do (AES-GCM, Android Keystore); no PIN is asked. They are never
 * shown in notifications or widgets, are not in backups, and go when every tourniquet is handed
 * over, or after a day (an alarm clears them even when nothing is opened).
 */
object Tourniquets {
    /** [sealed] is the note as kept on the phone; [note] opens it only when a screen needs the words. */
    data class One(val n: Int, val at: Long, val sealed: String, val told: Int = 0) {
        val note: String get() = open(sealed)
    }

    private const val FILE = "tourniquet"
    private const val DAY = 24 * 3600_000L
    /** A clock moved a little back must not wipe tourniquets that are on. */
    private const val SKEW = 10 * 60_000L
    const val MAX = 12
    const val NOTE_MAX = 60

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun alive(t: One, now: Long) = now - t.at in -SKEW until DAY

    /** The ones on now, the longest first; anything older than a day is removed from the phone. */
    @Synchronized fun all(c: Context, now: Long = System.currentTimeMillis()): List<One> {
        val read = read(c)
        val list = read.filter { alive(it, now) }
        if (list.size != read.size || (list.isEmpty() && prefs(c).all.isNotEmpty())) write(c, list)
        return list.sortedBy { it.at }
    }

    fun earliest(c: Context, now: Long = System.currentTimeMillis()): Long? = all(c, now).firstOrNull()?.at

    /** When the oldest one turns a day old and must be cleared; null when none is on. */
    fun expires(c: Context, now: Long = System.currentTimeMillis()): Long? = all(c, now).minOfOrNull { it.at + DAY }

    /** One more, from now. Returns its number, or null when the list is full. Numbers are never reused until all are gone. */
    @Synchronized fun add(c: Context, now: Long = System.currentTimeMillis()): Int? {
        val list = all(c, now)
        if (list.size >= MAX) return null
        val p = prefs(c)
        val n = maxOf(p.getInt("next", 1), (list.maxOfOrNull { it.n } ?: 0) + 1).coerceAtMost(9_999)
        write(c, list + One(n, now, ""), next = n + 1)
        return n
    }

    /** Written while typing: only this note is sealed again, saved without waiting for the disk. False if it could not be sealed. */
    @Synchronized fun note(c: Context, n: Int, text: String): Boolean {
        val words = clean(text)
        val sealed = seal(words)
        // Not sealed: the note kept before stays as it was
        if (words.isNotEmpty() && sealed.isEmpty()) return false
        write(c, all(c).map { if (it.n == n) it.copy(sealed = sealed) else it }, now = false)
        return true
    }

    /** Put on earlier than the tap: the time moved back (never into the future, never past a day). */
    @Synchronized fun shift(c: Context, n: Int, minutes: Int, now: Long = System.currentTimeMillis()) =
        write(c, all(c, now).map { if (it.n == n) it.copy(at = (it.at + minutes * 60_000L).coerceIn(now - DAY + 60_000L, now)) else it })

    /** Handed over to the medics (or removed by them): gone with its note. */
    @Synchronized fun remove(c: Context, n: Int) = write(c, all(c).filter { it.n != n })

    /**
     * The ones whose next full hour has come and was not yet said, marked as said.
     * However late the alarm comes, each hour is said once, and none is missed.
     */
    @Synchronized fun dueHours(c: Context, now: Long = System.currentTimeMillis()): List<Pair<One, Int>> {
        val list = all(c, now)
        val due = list.mapNotNull { t -> ((now - t.at) / (3600_000L)).toInt().takeIf { it >= 1 && it > t.told }?.let { t to it } }
        if (due.isNotEmpty()) write(c, list.map { t -> due.firstOrNull { it.first.n == t.n }?.let { t.copy(told = it.second) } ?: t })
        return due
    }

    private fun clean(s: String) = s.replace(Regex("[\\r\\n\\t]+"), " ").trim().take(NOTE_MAX)

    private fun read(c: Context): List<One> {
        val p = prefs(c)
        // The single time kept before several were possible becomes number 1
        val old = p.getLong("at", 0L)
        val raw = p.getString("list", null)
        if (raw == null) return if (old > 0) listOf(One(1, old, "")) else emptyList()
        val a = try { JSONArray(raw) } catch (e: Exception) { return emptyList() }
        // One damaged entry is skipped; the others, and their times, stay
        return (0 until minOf(a.length(), MAX)).mapNotNull { i ->
            try {
                val o = a.getJSONObject(i)
                // A note kept in plain words (an early test build) is not kept
                val sealed = o.optString("note").takeIf { it.startsWith("v2:") || it.startsWith("v1:") }.orEmpty()
                One(o.getInt("n").coerceIn(1, 9_999), o.getLong("at"), sealed, o.optInt("told", 0).coerceIn(0, 24))
            } catch (e: Exception) {
                null
            }
        }.distinctBy { it.n }
    }

    private fun write(c: Context, list: List<One>, next: Int? = null, now: Boolean = true) {
        val e = prefs(c).edit().remove("at")
        if (list.isEmpty()) {
            e.clear()
        } else {
            val a = JSONArray()
            list.take(MAX).forEach { a.put(JSONObject().put("n", it.n).put("at", it.at).put("note", it.sealed).put("told", it.told)) }
            e.putString("list", a.toString())
            next?.let { e.putInt("next", it) }
        }
        if (now) e.saveNow() else e.apply()
        if (list.none { it.sealed.startsWith("v1:") }) dropLegacyKey()
    }

    // ---- the notes, sealed with a keystore key that works only while the phone is unlocked
    // (the alarms read only the times, never the notes)

    private const val KEY = "sprotyv_tourniquet_notes_2"

    /** The first key, which also worked on a locked phone: kept only while a note sealed with it is still on (a day at most). */
    private const val LEGACY_KEY = "sprotyv_tourniquet_notes"

    @Volatile private var legacyGone = false

    private fun dropLegacyKey() {
        if (legacyGone) return
        try {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(LEGACY_KEY)) ks.deleteEntry(LEGACY_KEY)
            legacyGone = true
        } catch (e: Exception) {
            // Tried again with the next write; the old key opens only old notes meanwhile
        }
    }

    private fun legacyKey(): SecretKey? = try {
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(LEGACY_KEY, null) as? SecretKey
    } catch (e: Exception) {
        // Gone or unreadable: its old notes are simply empty
        null
    }

    @Volatile private var cached: SecretKey? = null

    @Synchronized private fun forget() { cached = null }

    /** The key, made once and kept in memory; one at a time, so two can never be made. */
    @Synchronized
    private fun key(): SecretKey {
        cached?.let { return it }
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY, null) as? SecretKey)?.let { cached = it; return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                // Not readable while the phone itself is locked (a seized phone after its first unlock); only from
                // Android 15, as Android's documentation advises: on Android 12 to 14 such a key cannot be made on a
                // phone without a screen lock (the note would silently not be kept), and removing the lock deletes it
                .setUnlockedDeviceRequired(Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM)
                .build(),
        )
        return gen.generateKey().also { cached = it }
    }

    /** Empty stays empty; otherwise "v2:" + base64(iv + ciphertext). A note that cannot be sealed is not kept. */
    private fun seal(note: String): String {
        if (note.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val out = cipher.iv + cipher.doFinal(note.toByteArray(Charsets.UTF_8))
            "v2:" + Base64.encodeToString(out, Base64.NO_WRAP)
        } catch (e: Exception) {
            forget()
            ""
        }
    }

    /** A note that does not open (a new phone, a damaged file) is simply empty. */
    internal fun open(sealed: String): String {
        val key = when {
            sealed.startsWith("v2:") -> null
            sealed.startsWith("v1:") -> legacyKey() ?: return ""
            else -> return ""
        }
        return try {
            val bytes = Base64.decode(sealed.substring(3), Base64.NO_WRAP)
            if (bytes.size < 12 + 16) return ""
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key ?: key(), GCMParameterSpec(128, bytes, 0, 12))
            String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }
}
