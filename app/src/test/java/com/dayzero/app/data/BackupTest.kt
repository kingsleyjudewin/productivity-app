package com.dayzero.app.data

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dayzero.app.data.backup.BackupCodec
import com.dayzero.app.data.backup.BackupData
import com.dayzero.app.data.backup.BackupException
import com.dayzero.app.data.local.*
import com.dayzero.app.data.local.DayZeroDatabase
import com.dayzero.app.domain.*
import com.dayzero.app.support.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class BackupTest {
    private lateinit var a: RecoveryEnv
    private val toClose = mutableListOf<RecoveryEnv>()
    @Before fun setUp() { a = RecoveryEnv(); toClose += a }
    @After fun tearDown() { toClose.forEach { it.close() } }

    private fun fill(e: RecoveryEnv) = runBlocking {
        val db = e.db
        db.taskDao().insert(TaskEntity(id = 7, name = "Ship phase 5 \"quoted\" ✓", priority = Priority.CRITICAL, category = "Work", startTime = 1, deadline = 5, originalDeadline = 4, estimatedMinutes = 45, status = TaskStatus.IN_PROGRESS, createdAt = 2, lastCheckInAt = 3, reminderCount = 2, nextAlertAt = 9, overdueNotifiedAt = null))
        db.taskDao().insert(TaskEntity(id = 8, name = "Done one", startTime = 1, deadline = 2, originalDeadline = 2, status = TaskStatus.DONE, completedAt = 2, createdAt = 1))
        db.taskHistoryDao().insert(TaskHistoryEntity(id = 3, taskId = 7, taskName = "Ship", event = "CREATED", oldValue = null, newValue = "x", timestamp = 10, dayKey = "2026-11-08"))
        db.taskHistoryDao().insert(TaskHistoryEntity(id = 4, taskId = 99, taskName = "Deleted task", event = "DELETED", timestamp = 11, dayKey = "2026-11-08"))
        db.usageLimitDao().upsert(UsageLimitEntity(IG, "Instagram", 15, true))
        db.appUsageDao().upsert(AppUsageEntity(id = 5, packageName = IG, dayKey = "2026-11-08", usageMs = 600_000, interventions = 2, lastInterventionAt = 77, snoozeUntil = 88))
        db.budgetDao().upsert(BudgetEntity("2026-11-08", 30000, "INR", exceededNotifiedAt = 5))
        db.transactionDao().insert(TransactionEntity(id = 11, amountMinor = 25000, type = TransactionType.EXPENSE, merchant = "Swiggy", timestamp = 100, dayKey = "2026-11-08", sourcePackage = "com.phonepe.app", source = TransactionSource.AUTO, dedupeKey = "ref:com.phonepe.app:123456789", category = "FOOD", txnRef = "123456789", originalAmountMinor = 20000, originalType = TransactionType.UNKNOWN, userEdited = true))
        db.transactionDao().insert(TransactionEntity(id = 12, amountMinor = 900, type = TransactionType.REFUND, timestamp = 101, dayKey = "2026-11-08"))
        db.notificationRuleDao().upsert(NotificationRuleEntity("com.phonepe.app", "PhonePe", true))
        e.base.settings.update { it.copy(dailyBudgetMinor = 30000, currency = "INR", resetMinuteOfDay = 240, firstReminderMin = 45, monitoringEnabled = false, dailyScreenLimitMinutes = 120) }
        db.notificationSeenDao().insert(NotificationSeenEntity("FINGERPRINT-SHOULD-NOT-LEAK", e.clock.now()))
    }

    private fun exported(e: RecoveryEnv = a): ByteArray = runBlocking { ByteArrayOutputStream().also { e.backup().export(it) }.toByteArray() }
    private fun decode(bytes: ByteArray) = BackupCodec.read(ByteArrayInputStream(bytes), DayZeroDatabase.VERSION)
    private fun mutated(f: (JSONObject) -> Unit): Result<BackupData> {
        val root = JSONObject(String(exported()))
        f(root)
        return runCatching { BackupCodec.decode(root, DayZeroDatabase.VERSION) }
    }
    private fun rejected(f: (JSONObject) -> Unit) { val r = mutated(f); assertTrue("expected rejection", r.isFailure); assertTrue(r.exceptionOrNull() is BackupException) }

    // ---- creation
    @Test fun exportRoundTrip_preservesEveryField() {
        fill(a)
        val original = runBlocking { a.backup().snapshot() }
        val back = decode(exported())
        assertEquals(original.copy(createdAt = 0), back.copy(createdAt = 0))
        assertEquals(2, back.tasks.size); assertEquals("Ship phase 5 \"quoted\" ✓", back.tasks[0].name)
        assertEquals(20000L, back.transactions[0].originalAmountMinor); assertEquals(TransactionType.UNKNOWN, back.transactions[0].originalType)
        assertEquals(240, back.settings!!.resetMinuteOfDay); assertFalse(back.settings!!.monitoringEnabled)
    }
    @Test fun backupContainsOnlyStructuredFields_neverNotificationFingerprintsOrText() {
        fill(a)
        val text = String(exported())
        assertFalse(text.contains("FINGERPRINT-SHOULD-NOT-LEAK")); assertFalse(text.contains("notification_seen"))
        assertEquals("dayzero-backup", JSONObject(text).getString("format"))
    }
    @Test fun emptyDatabaseBacksUpAndRestores() {
        val back = decode(exported())
        assertEquals(0, back.tasks.size); assertNull(back.settings)
        runBlocking { a.backup().restore(back) }
    }

    // ---- restoration
    @Test fun restoreIntoAnotherDeviceReproducesTheData_andReplacesWhatWasThere() {
        fill(a)
        val b = RecoveryEnv().also { toClose += it }
        runBlocking {
            b.db.taskDao().insert(TaskEntity(id = 1, name = "Will be replaced", startTime = 1, deadline = 2, originalDeadline = 2))
            b.db.transactionDao().insert(TransactionEntity(id = 50, amountMinor = 1, type = TransactionType.EXPENSE, timestamp = 1, dayKey = "2026-01-01"))
            b.backup().restore(b.backup().read(ByteArrayInputStream(exported())))
            // Recovery runs right after a restore and legitimately re-reconciles time-dependent fields
            // (next alert, history entries, the exceeded flag), so compare the user-owned data.
            val s = b.backup().snapshot(); val o = a.backup().snapshot()
            assertEquals(o.transactions, s.transactions); assertEquals(o.usageLimits, s.usageLimits)
            assertEquals(o.paymentApps, s.paymentApps); assertEquals(o.settings, s.settings)
            assertEquals("usage is recomputed from the OS after recovery; the row for the app survives", IG, s.appUsage.first { it.id == 5L }.packageName)
            assertEquals(o.tasks.map { it.id to it.name }, s.tasks.map { it.id to it.name })
            assertTrue(s.history.map { it.id }.containsAll(o.history.map { it.id }))
            assertEquals(o.budgets.map { it.dayKey to it.limitMinor }, s.budgets.map { it.dayKey to it.limitMinor })
            assertNull(b.db.taskDao().get(1)); assertEquals(7L, b.db.taskDao().get(7)!!.id)
            assertEquals(30000L, b.budgets.limitFor("2026-11-08"))
            assertEquals(240, b.base.settings.current().resetMinuteOfDay)
        }
        assertTrue("alarms for the replaced task are cancelled", 1L in b.base.scheduler.cancelled)
    }
    @Test fun restoreRearmsRemindersAndRunsRecovery() {
        fill(a)
        val b = RecoveryEnv().also { toClose += it }
        runBlocking { b.backup().restore(decode(exported())) }
        assertTrue(b.base.scheduler.scheduled.any { it.id == 7L })
        assertEquals(1, b.monitor.syncs)
    }
    @Test fun restoreNeverRequiresOrTouchesNotificationFingerprints() {
        fill(a); runBlocking { a.backup().restore(decode(exported())) }
        assertEquals(-1L, runBlocking { a.db.notificationSeenDao().insert(NotificationSeenEntity("FINGERPRINT-SHOULD-NOT-LEAK", 2)) })
    }

    // ---- corrupt / hostile input is rejected, and nothing is changed
    @Test fun notJson() { assertThrows(BackupException::class.java) { decode("hello".toByteArray()) } }
    @Test fun emptyFile() { assertThrows(BackupException::class.java) { decode(ByteArray(0)) } }
    @Test fun truncatedFile() { fill(a); val b = exported(); assertThrows(BackupException::class.java) { decode(b.copyOf(b.size / 2)) } }
    @Test fun wrongFormatMarker() = rejected { it.put("format", "something-else") }
    @Test fun missingFormatVersion() = rejected { it.remove("formatVersion") }
    @Test fun newerFormatVersion() = rejected { it.put("formatVersion", 99) }
    @Test fun newerDatabaseVersion() = rejected { it.put("dbVersion", DayZeroDatabase.VERSION + 1) }
    @Test fun missingSection() = rejected { it.remove("transactions") }
    @Test fun rowsDroppedFromSection_countMismatch() { fill(a); rejected { it.getJSONArray("transactions").remove(0) } }
    @Test fun negativeAmount() { fill(a); rejected { it.getJSONArray("transactions").getJSONObject(0).put("amountMinor", -5) } }
    @Test fun fractionalAmountIsNotAccepted() { fill(a); rejected { it.getJSONArray("transactions").getJSONObject(0).put("amountMinor", 12.5) } }
    @Test fun amountAsTextIsNotAccepted() { fill(a); rejected { it.getJSONArray("transactions").getJSONObject(0).put("amountMinor", "100") } }
    @Test fun unknownEnumValue() { fill(a); rejected { it.getJSONArray("transactions").getJSONObject(0).put("type", "HACKED") } }
    @Test fun badDate() { fill(a); rejected { it.getJSONArray("history").getJSONObject(0).put("dayKey", "yesterday") } }
    @Test fun badCurrency() { fill(a); rejected { it.getJSONObject("settings").put("currency", "rupees") } }
    @Test fun resetMinuteOutOfRange() { fill(a); rejected { it.getJSONObject("settings").put("resetMinuteOfDay", 5000) } }
    @Test fun limitMinutesOutOfRange() { fill(a); rejected { it.getJSONArray("usageLimits").getJSONObject(0).put("limitMinutes", 0) } }
    @Test fun duplicateIds() { fill(a); rejected { val t = it.getJSONArray("tasks"); t.getJSONObject(1).put("id", t.getJSONObject(0).getLong("id")) } }
    @Test fun duplicatePaymentReference() {
        fill(a)
        rejected { val t = it.getJSONArray("transactions"); t.getJSONObject(1).put("dedupeKey", t.getJSONObject(0).getString("dedupeKey")) }
    }
    @Test fun blankTaskName() { fill(a); rejected { it.getJSONArray("tasks").getJSONObject(0).put("name", "") } }
    @Test fun rowIsNotAnObject() { fill(a); rejected { it.getJSONArray("tasks").put(0, 5) } }
    @Test fun oversizedFileIsRejectedBeforeParsing() {
        val huge = object : InputStream() { var n = 0L; override fun read(): Int = if (n++ < 26L * 1024 * 1024) ' '.code else -1 }
        val ex = assertThrows(BackupException::class.java) { BackupCodec.read(huge, DayZeroDatabase.VERSION) }
        assertTrue(ex.message!!.contains("too large"))
    }

    @Test fun rejectedBackupLeavesExistingDataUntouched() {
        fill(a)
        val before = runBlocking { a.backup().snapshot() }
        assertThrows(BackupException::class.java) { a.backup().read(ByteArrayInputStream("{\"format\":\"dayzero-backup\"}".toByteArray())) }
        assertEquals(before.copy(createdAt = 0), runBlocking { a.backup().snapshot() }.copy(createdAt = 0))
    }
    @Test fun failureMidRestore_rollsBackEverything() {
        fill(a)
        val before = runBlocking { a.backup().snapshot() }
        val good = decode(exported())
        // Bypasses the validator on purpose: simulates the database itself refusing a row halfway through.
        val bad = good.copy(transactions = good.transactions + good.transactions[0].copy(id = 999))   // same unique dedupeKey
        assertThrows(Exception::class.java) { runBlocking { a.backup().restore(bad) } }
        assertEquals("tasks/history/everything is as it was", before.copy(createdAt = 0), runBlocking { a.backup().snapshot() }.copy(createdAt = 0))
    }
    @Test fun restoreClearsTheDamagedDatabaseMarker() {
        a.health.mark(com.dayzero.app.domain.health.HealthKind.DB_QUARANTINED, 1)
        fill(a); runBlocking { a.backup().restore(decode(exported())) }
        assertNull(a.health.get(com.dayzero.app.domain.health.HealthKind.DB_QUARANTINED))
    }
}
