package com.dayzero.app.support

import com.dayzero.app.data.backup.BackupRepository
import com.dayzero.app.data.repo.BudgetRepository
import com.dayzero.app.data.repo.ListenerRebinder
import com.dayzero.app.data.repo.MonitorControl
import com.dayzero.app.data.repo.ReminderEngine
import com.dayzero.app.data.repo.RecoveryCoordinator
import com.dayzero.app.data.repo.ScreenTimeEngine
import com.dayzero.app.data.repo.TransactionRepository
import com.dayzero.app.domain.health.InMemoryHealthStore

class FakeMonitorControl : MonitorControl {
    var syncs = 0
    var fail = false
    override suspend fun sync() { syncs++; if (fail) error("service start refused") }
}

class FakeRebinder : ListenerRebinder {
    var calls = 0
    override fun rebindIfNeeded() { calls++ }
}

/** Everything Phase 5 needs on one real in-memory database; fakes only at the OS edge. */
class RecoveryEnv {
    val screen = ScreenEnv()
    val base get() = screen.base
    val db get() = screen.db
    val clock get() = screen.clock
    val health = InMemoryHealthStore()
    val alerts = FakeBudgetNotifier()
    val monitor = FakeMonitorControl()
    val rebinder = FakeRebinder()
    val budgets = BudgetRepository(db, db.budgetDao(), db.transactionDao(), base.settings, alerts, clock)
    val tx = TransactionRepository(db, db.transactionDao(), base.settings, budgets, clock)

    fun reminderEngine() = ReminderEngine(db, db.taskDao(), base.settings, base.history, base.scheduler, base.notifier, clock, health)
    fun screenEngine() = ScreenTimeEngine(
        db, db.appUsageDao(), db.usageLimitDao(), base.settings, screen.source, screen.access, screen.notifier, screen.scheduler, clock, health,
    )

    fun coordinator(
        reminders: ReminderEngine = reminderEngine(), screenEngine: ScreenTimeEngine = screenEngine(),
    ) = RecoveryCoordinator(
        reminders, screenEngine, monitor, budgets, base.settings, rebinder, db.notificationSeenDao(), db.appUsageDao(), health, clock,
    )

    fun backup(coordinator: RecoveryCoordinator = coordinator()) = BackupRepository(db, base.scheduler, coordinator, clock, health)

    fun close() = screen.close()
}
