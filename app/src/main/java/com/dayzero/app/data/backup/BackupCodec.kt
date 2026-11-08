package com.dayzero.app.data.backup

import android.util.JsonWriter
import com.dayzero.app.data.local.AppUsageEntity
import com.dayzero.app.data.local.BudgetEntity
import com.dayzero.app.data.local.NotificationRuleEntity
import com.dayzero.app.data.local.TaskEntity
import com.dayzero.app.data.local.TaskHistoryEntity
import com.dayzero.app.data.local.TransactionEntity
import com.dayzero.app.data.local.UsageLimitEntity
import com.dayzero.app.data.local.UserSettingsEntity
import com.dayzero.app.domain.Priority
import com.dayzero.app.domain.TaskStatus
import com.dayzero.app.domain.TransactionSource
import com.dayzero.app.domain.TransactionType
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

/**
 * Plain, human-readable JSON. Writing streams row by row (no giant string in memory); reading
 * validates every field and every enum before anything is allowed near the database.
 */
object BackupCodec {
    const val FORMAT = "dayzero-backup"
    const val FORMAT_VERSION = 1
    const val MAX_BYTES = 25L * 1024 * 1024
    private val DAY = Regex("""^\d{4}-\d{2}-\d{2}$""")

    // ---------------------------------------------------------------------------------------- write
    fun write(data: BackupData, out: OutputStream) {
        val w = JsonWriter(out.bufferedWriter(Charsets.UTF_8))
        w.setIndent("  ")
        w.beginObject()
        w.name("format").value(FORMAT)
        w.name("formatVersion").value(FORMAT_VERSION.toLong())
        w.name("dbVersion").value(data.dbVersion.toLong())
        w.name("createdAt").value(data.createdAt)
        val c = data.counts()
        w.name("counts").beginObject()
        w.name("tasks").value(c.tasks.toLong()); w.name("history").value(c.history.toLong())
        w.name("usageLimits").value(c.usageLimits.toLong()); w.name("appUsage").value(c.appUsage.toLong())
        w.name("budgets").value(c.budgets.toLong()); w.name("transactions").value(c.transactions.toLong())
        w.name("paymentApps").value(c.paymentApps.toLong())
        w.endObject()
        list(w, "tasks", data.tasks) { t ->
            l("id", t.id); s("name", t.name); s("priority", t.priority.name); s("category", t.category)
            l("startTime", t.startTime); l("deadline", t.deadline); l("originalDeadline", t.originalDeadline)
            l("estimatedMinutes", t.estimatedMinutes); s("status", t.status.name); l("completedAt", t.completedAt)
            l("createdAt", t.createdAt); l("lastCheckInAt", t.lastCheckInAt); l("reminderCount", t.reminderCount)
            l("nextAlertAt", t.nextAlertAt); l("overdueNotifiedAt", t.overdueNotifiedAt)
        }
        list(w, "history", data.history) { h ->
            l("id", h.id); l("taskId", h.taskId); s("taskName", h.taskName); s("event", h.event)
            s("oldValue", h.oldValue); s("newValue", h.newValue); l("timestamp", h.timestamp); s("dayKey", h.dayKey)
        }
        list(w, "usageLimits", data.usageLimits) { u ->
            s("packageName", u.packageName); s("appLabel", u.appLabel); l("limitMinutes", u.limitMinutes); b("enabled", u.enabled)
        }
        list(w, "appUsage", data.appUsage) { u ->
            l("id", u.id); s("packageName", u.packageName); s("dayKey", u.dayKey); l("usageMs", u.usageMs)
            l("interventions", u.interventions); l("lastInterventionAt", u.lastInterventionAt); l("snoozeUntil", u.snoozeUntil)
        }
        list(w, "budgets", data.budgets) { x ->
            s("dayKey", x.dayKey); l("limitMinor", x.limitMinor); s("currency", x.currency); l("exceededNotifiedAt", x.exceededNotifiedAt)
        }
        list(w, "transactions", data.transactions) { t ->
            l("id", t.id); l("amountMinor", t.amountMinor); s("type", t.type.name); s("merchant", t.merchant)
            l("timestamp", t.timestamp); s("dayKey", t.dayKey); s("sourcePackage", t.sourcePackage); s("source", t.source.name)
            s("note", t.note); s("dedupeKey", t.dedupeKey); s("category", t.category); s("txnRef", t.txnRef)
            l("originalAmountMinor", t.originalAmountMinor); s("originalType", t.originalType?.name); b("userEdited", t.userEdited)
        }
        list(w, "paymentApps", data.paymentApps) { r ->
            s("packageName", r.packageName); s("appLabel", r.appLabel); b("enabled", r.enabled)
            s("spentKeywords", r.spentKeywords); s("receivedKeywords", r.receivedKeywords)
            s("refundKeywords", r.refundKeywords); s("ignoreKeywords", r.ignoreKeywords)
        }
        data.settings?.let { st ->
            w.name("settings").beginObject()
            val f = Fields(w)
            with(f) {
                l("dailyBudgetMinor", st.dailyBudgetMinor); s("currency", st.currency); l("resetMinuteOfDay", st.resetMinuteOfDay)
                l("defaultLimitMinutes", st.defaultLimitMinutes); l("taskReminderIntervalMin", st.taskReminderIntervalMin)
                l("firstReminderMin", st.firstReminderMin); b("persistentTaskNotification", st.persistentTaskNotification)
                b("notificationsEnabled", st.notificationsEnabled); b("overlayInterventions", st.overlayInterventions)
                l("interventionCooldownMin", st.interventionCooldownMin); l("dailyScreenLimitMinutes", st.dailyScreenLimitMinutes)
                b("monitoringEnabled", st.monitoringEnabled)
            }
            w.endObject()
        }
        w.endObject()
        w.flush()
    }

    private class Fields(val w: JsonWriter) {
        fun s(k: String, v: String?) { if (v != null) w.name(k).value(v) }
        fun l(k: String, v: Number?) { if (v != null) w.name(k).value(v.toLong()) }
        fun b(k: String, v: Boolean) { w.name(k).value(v) }
    }

    private fun <T> list(w: JsonWriter, name: String, items: List<T>, f: Fields.(T) -> Unit) {
        w.name(name).beginArray()
        val fields = Fields(w)
        for (i in items) { w.beginObject(); fields.f(i); w.endObject() }
        w.endArray()
    }

    // ----------------------------------------------------------------------------------------- read
    /** Reads at most [MAX_BYTES]; anything larger is rejected before parsing. */
    fun read(input: InputStream, currentDbVersion: Int): BackupData {
        val bytes = readLimited(input)
        val root = try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (e: JSONException) {
            throw BackupException("This is not a valid DAYZERO backup (the file is damaged or incomplete).")
        }
        return decode(root, currentDbVersion)
    }

    private fun readLimited(input: InputStream): ByteArray {
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(chunk); if (n < 0) break
            total += n
            if (total > MAX_BYTES) throw BackupException("This file is too large to be a DAYZERO backup.")
            buf.write(chunk, 0, n)
        }
        return buf.toByteArray()
    }

    fun decode(root: JSONObject, currentDbVersion: Int): BackupData = try {
        if (root.optString("format") != FORMAT) throw BackupException("This is not a DAYZERO backup file.")
        val fv = root.optInt("formatVersion", -1)
        if (fv < 1) throw BackupException("Backup format version is missing.")
        if (fv > FORMAT_VERSION) throw BackupException("This backup was made by a newer version of DAYZERO. Update the app first.")
        val dbv = root.optInt("dbVersion", -1)
        if (dbv < 1 || dbv > currentDbVersion) throw BackupException("This backup was made by a newer version of DAYZERO. Update the app first.")
        val counts = root.optJSONObject("counts") ?: throw BackupException("Backup is missing its summary.")

        val tasks = rows(root, "tasks", counts) { o ->
            TaskEntity(
                id = id(o), name = text(o, "name", 1, 500), priority = enum<Priority>(o, "priority"), category = optText(o, "category"),
                startTime = nonNeg(o, "startTime"), deadline = nonNeg(o, "deadline"), originalDeadline = nonNeg(o, "originalDeadline"),
                estimatedMinutes = range(o, "estimatedMinutes", 1, 24 * 60 * 7), status = enum<TaskStatus>(o, "status"),
                completedAt = optLong(o, "completedAt"), createdAt = nonNeg(o, "createdAt"), lastCheckInAt = optLong(o, "lastCheckInAt"),
                reminderCount = range(o, "reminderCount", 0, 10_000), nextAlertAt = optLong(o, "nextAlertAt"),
                overdueNotifiedAt = optLong(o, "overdueNotifiedAt"),
            )
        }
        val history = rows(root, "history", counts) { o ->
            TaskHistoryEntity(
                id = id(o), taskId = nonNeg(o, "taskId"), taskName = text(o, "taskName", 0, 500), event = text(o, "event", 1, 100),
                oldValue = optText(o, "oldValue"), newValue = optText(o, "newValue"), timestamp = nonNeg(o, "timestamp"), dayKey = day(o, "dayKey"),
            )
        }
        val limits = rows(root, "usageLimits", counts) { o ->
            UsageLimitEntity(text(o, "packageName", 1, 300), text(o, "appLabel", 0, 300), range(o, "limitMinutes", 1, 1440), bool(o, "enabled"))
        }
        val usage = rows(root, "appUsage", counts) { o ->
            AppUsageEntity(
                id = id(o), packageName = text(o, "packageName", 1, 300), dayKey = day(o, "dayKey"), usageMs = nonNeg(o, "usageMs"),
                interventions = range(o, "interventions", 0, 100_000), lastInterventionAt = optLong(o, "lastInterventionAt"), snoozeUntil = optLong(o, "snoozeUntil"),
            )
        }
        val budgets = rows(root, "budgets", counts) { o ->
            BudgetEntity(day(o, "dayKey"), nonNeg(o, "limitMinor"), currency(o, "currency"), optLong(o, "exceededNotifiedAt"))
        }
        val txs = rows(root, "transactions", counts) { o ->
            TransactionEntity(
                id = id(o), amountMinor = nonNeg(o, "amountMinor"), type = enum<TransactionType>(o, "type"), merchant = optText(o, "merchant"),
                timestamp = nonNeg(o, "timestamp"), dayKey = day(o, "dayKey"), sourcePackage = optText(o, "sourcePackage"),
                source = enum<TransactionSource>(o, "source"), note = optText(o, "note"), dedupeKey = optText(o, "dedupeKey"),
                category = optText(o, "category"), txnRef = optText(o, "txnRef"), originalAmountMinor = optLong(o, "originalAmountMinor"),
                originalType = if (o.has("originalType")) enum<TransactionType>(o, "originalType") else null, userEdited = bool(o, "userEdited"),
            )
        }
        val apps = rows(root, "paymentApps", counts) { o ->
            NotificationRuleEntity(
                text(o, "packageName", 1, 300), text(o, "appLabel", 0, 300), bool(o, "enabled"),
                text(o, "spentKeywords", 0, 2000), text(o, "receivedKeywords", 0, 2000), text(o, "refundKeywords", 0, 2000), text(o, "ignoreKeywords", 0, 2000),
            )
        }
        val settings = root.optJSONObject("settings")?.let { o ->
            UserSettingsEntity(
                dailyBudgetMinor = nonNeg(o, "dailyBudgetMinor"), currency = currency(o, "currency"),
                resetMinuteOfDay = range(o, "resetMinuteOfDay", 0, 1439), defaultLimitMinutes = range(o, "defaultLimitMinutes", 1, 1440),
                taskReminderIntervalMin = range(o, "taskReminderIntervalMin", 1, 1440), firstReminderMin = range(o, "firstReminderMin", 1, 1440),
                persistentTaskNotification = bool(o, "persistentTaskNotification"), notificationsEnabled = bool(o, "notificationsEnabled"),
                overlayInterventions = bool(o, "overlayInterventions"), interventionCooldownMin = range(o, "interventionCooldownMin", 1, 1440),
                dailyScreenLimitMinutes = range(o, "dailyScreenLimitMinutes", 0, 1440), monitoringEnabled = bool(o, "monitoringEnabled"),
            )
        }

        // Cross-checks that catch hand-edited or damaged files.
        unique("task ids", tasks.map { it.id }); unique("history ids", history.map { it.id }); unique("usage ids", usage.map { it.id })
        unique("transaction ids", txs.map { it.id }); unique("app limits", limits.map { it.packageName })
        unique("daily budgets", budgets.map { it.dayKey }); unique("payment apps", apps.map { it.packageName })
        unique("usage rows", usage.map { it.packageName + "|" + it.dayKey })
        unique("payment references", txs.mapNotNull { it.dedupeKey })

        BackupData(root.optLong("createdAt", 0), dbv, tasks, history, limits, usage, budgets, txs, apps, settings)
    } catch (e: BackupException) {
        throw e
    } catch (e: Exception) {   // JSONException, ClassCast, NumberFormat... all mean "damaged file"
        throw BackupException("The backup file is damaged or has unexpected content.")
    }

    // -------------------------------------------------------------------------------------- helpers
    private fun <T> rows(root: JSONObject, key: String, counts: JSONObject, f: (JSONObject) -> T): List<T> {
        val arr: JSONArray = root.optJSONArray(key) ?: throw BackupException("Backup is missing its \"$key\" section.")
        if (counts.optInt(key, -1) != arr.length()) throw BackupException("The \"$key\" section is incomplete (expected ${counts.optInt(key, -1)}, found ${arr.length()}).")
        return List(arr.length()) { i ->
            val o = arr.optJSONObject(i) ?: throw BackupException("Row ${i + 1} of \"$key\" is not valid.")
            try { f(o) } catch (e: BackupException) { throw BackupException("$key #${i + 1}: ${e.message}") }
        }
    }

    private fun unique(what: String, v: List<Any>) { if (v.size != v.toSet().size) throw BackupException("Duplicate $what in backup.") }
    private fun need(o: JSONObject, k: String) { if (!o.has(k) || o.isNull(k)) throw BackupException("missing \"$k\"") }
    private fun id(o: JSONObject): Long = nonNeg(o, "id").also { if (it == 0L) throw BackupException("invalid \"id\"") }
    private fun nonNeg(o: JSONObject, k: String): Long { need(o, k); val v = o.get(k); if (v !is Number || v is Double && v % 1.0 != 0.0) throw BackupException("\"$k\" must be a whole number"); return v.toLong().also { if (it < 0) throw BackupException("\"$k\" is negative") } }
    private fun optLong(o: JSONObject, k: String): Long? = if (o.has(k) && !o.isNull(k)) nonNeg(o, k) else null
    private fun range(o: JSONObject, k: String, lo: Int, hi: Int): Int { val v = nonNeg(o, k); if (v < lo || v > hi) throw BackupException("\"$k\" out of range"); return v.toInt() }
    private fun bool(o: JSONObject, k: String): Boolean { need(o, k); val v = o.get(k); if (v !is Boolean) throw BackupException("\"$k\" must be true or false"); return v }
    private fun text(o: JSONObject, k: String, min: Int, max: Int): String { need(o, k); val v = o.get(k); if (v !is String) throw BackupException("\"$k\" must be text"); if (v.length !in min..max) throw BackupException("\"$k\" has invalid length"); return v }
    private fun optText(o: JSONObject, k: String): String? = if (o.has(k) && !o.isNull(k)) text(o, k, 0, 2000) else null
    private fun day(o: JSONObject, k: String): String = text(o, k, 10, 10).also { if (!DAY.matches(it)) throw BackupException("\"$k\" is not a date") }
    private fun currency(o: JSONObject, k: String): String = text(o, k, 3, 3).also { if (!it.all(Char::isUpperCase)) throw BackupException("\"$k\" is not a currency code") }
    private inline fun <reified E : Enum<E>> enum(o: JSONObject, k: String): E =
        enumValues<E>().firstOrNull { it.name == text(o, k, 1, 50) } ?: throw BackupException("unknown value for \"$k\"")
}
