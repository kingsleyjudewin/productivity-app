package com.dayzero.app.data.backup

import androidx.room.withTransaction
import com.dayzero.app.data.local.DayZeroDatabase
import com.dayzero.app.data.repo.RecoveryCoordinator
import com.dayzero.app.domain.Clock
import com.dayzero.app.domain.ReminderScheduler
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepository @Inject constructor(
    private val db: DayZeroDatabase,
    private val scheduler: ReminderScheduler,
    private val recovery: RecoveryCoordinator,
    private val clock: Clock,
    private val health: com.dayzero.app.domain.health.HealthStore = com.dayzero.app.domain.health.NoopHealthStore,
) {
    /** A consistent snapshot: all tables are read inside one transaction. */
    suspend fun snapshot(): BackupData = db.withTransaction {
        BackupData(
            createdAt = clock.now(), dbVersion = DayZeroDatabase.VERSION,
            tasks = db.taskDao().getAll(), history = db.taskHistoryDao().getAll(), usageLimits = db.usageLimitDao().getAll(),
            appUsage = db.appUsageDao().getAll(), budgets = db.budgetDao().getAll(), transactions = db.transactionDao().getAll(),
            paymentApps = db.notificationRuleDao().getAll(), settings = db.settingsDao().get(),
        )
    }

    suspend fun export(out: OutputStream): BackupCounts {
        val data = snapshot()
        BackupCodec.write(data, out)
        return data.counts()
    }

    /** Parses and validates only. Nothing is changed. */
    fun read(input: InputStream): BackupData = BackupCodec.read(input, DayZeroDatabase.VERSION)

    /**
     * Replaces ALL current data with [data]. The caller must have obtained explicit confirmation.
     * All-or-nothing: if anything fails the transaction rolls back and existing data is untouched.
     */
    suspend fun restore(data: BackupData) {
        val oldTaskIds = db.taskDao().getAll().map { it.id }
        db.withTransaction {
            db.taskDao().clear(); db.taskHistoryDao().clear(); db.usageLimitDao().clear(); db.appUsageDao().clear()
            db.budgetDao().clear(); db.transactionDao().clear(); db.notificationRuleDao().clear(); db.settingsDao().clear()
            db.taskDao().insertAll(data.tasks); db.taskHistoryDao().insertAll(data.history)
            db.usageLimitDao().insertAll(data.usageLimits); db.appUsageDao().insertAll(data.appUsage)
            db.budgetDao().insertAll(data.budgets); db.transactionDao().insertAll(data.transactions)
            db.notificationRuleDao().insertAll(data.paymentApps)
            data.settings?.let { db.settingsDao().save(it) }
        }
        health.clear(com.dayzero.app.domain.health.HealthKind.DB_QUARANTINED)   // the user has restored their data
        oldTaskIds.forEach { scheduler.cancel(it) }   // alarms of tasks that no longer exist
        recovery.recover()                             // re-arm alarms, monitoring and budget from the restored data
    }
}
