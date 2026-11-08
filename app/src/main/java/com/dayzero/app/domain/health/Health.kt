package com.dayzero.app.domain.health

import java.util.concurrent.ConcurrentHashMap

/** Things the app records so Device Health can say "last worked at ..." instead of guessing. */
enum class HealthKind { MONITOR_OK, REMINDER_SYNC, LISTENER_CONNECTED, PAYMENT_DETECTED, RECOVERY, DB_QUARANTINED }

interface HealthStore {
    fun mark(kind: HealthKind, at: Long)
    fun get(kind: HealthKind): Long?
    fun clear(kind: HealthKind)
}

object NoopHealthStore : HealthStore {
    override fun mark(kind: HealthKind, at: Long) = Unit
    override fun get(kind: HealthKind): Long? = null
    override fun clear(kind: HealthKind) = Unit
}

class InMemoryHealthStore : HealthStore {
    private val m = ConcurrentHashMap<HealthKind, Long>()
    override fun mark(kind: HealthKind, at: Long) { m[kind] = at }
    override fun get(kind: HealthKind): Long? = m[kind]
    override fun clear(kind: HealthKind) { m.remove(kind) }
}

/** A snapshot of facts about the device. Built from real OS state, never from "what should be true". */
data class HealthInputs(
    val now: Long,
    val usageAccess: Boolean,
    val notificationListenerAccess: Boolean,
    val notificationsAllowed: Boolean,
    val batteryUnrestricted: Boolean,
    val monitoringEnabled: Boolean,
    val monitorServiceRunning: Boolean,
    val listenerConnected: Boolean,
    val paymentAppsSelected: Int,
    val exactAlarmsAllowed: Boolean,
    val activeTasks: Int,
    val lastMonitorOk: Long?,
    val lastReminderSync: Long?,
    val lastPaymentDetected: Long?,
    val databaseOk: Boolean,
    /** When a damaged database file was set aside and replaced by an empty one; null if never. */
    val databaseQuarantinedAt: Long? = null,
)

enum class HealthLevel { OK, ATTENTION, OFF, UNVERIFIED }

data class HealthRow(val label: String, val value: String, val level: HealthLevel, val hint: String? = null)

object RelativeTime {
    fun ago(now: Long, t: Long?): String {
        if (t == null) return "never"
        val d = (now - t).coerceAtLeast(0)
        val min = d / 60_000
        return when {
            min < 1 -> "just now"
            min < 60 -> "$min min ago"
            min < 24 * 60 -> "${min / 60} h ago"
            else -> "${min / (24 * 60)} d ago"
        }
    }
}

/**
 * Turns facts into honest labels. The rule throughout: "Active" is only shown when the thing is
 * demonstrably running right now, and permission alone is never presented as working.
 */
object HealthEvaluator {
    /** Monitoring should have checked in this recently while it is supposedly running. */
    const val STALE_MS = 3L * 60 * 60 * 1000

    fun evaluate(i: HealthInputs): List<HealthRow> = listOf(
        screen(i), reminders(i), payments(i),
        HealthRow("Usage access", if (i.usageAccess) "Granted" else "Not granted", if (i.usageAccess) HealthLevel.OK else HealthLevel.ATTENTION),
        HealthRow(
            "Notification access", if (i.notificationListenerAccess) "Granted" else "Not granted",
            when { i.notificationListenerAccess -> HealthLevel.OK; i.paymentAppsSelected > 0 -> HealthLevel.ATTENTION; else -> HealthLevel.OFF },
            if (!i.notificationListenerAccess) "Needed only for automatic payment tracking." else null,
        ),
        HealthRow("Notification permission", if (i.notificationsAllowed) "Granted" else "Denied", if (i.notificationsAllowed) HealthLevel.OK else HealthLevel.ATTENTION,
            if (!i.notificationsAllowed) "Reminders and alerts cannot be shown." else null),
        HealthRow(
            "Battery optimisation", if (i.batteryUnrestricted) "Unrestricted" else "Optimised",
            if (i.batteryUnrestricted) HealthLevel.OK else HealthLevel.ATTENTION,
            if (!i.batteryUnrestricted) "Android may delay background work. Vivo also has its own background-power and auto-start settings that apps cannot read." else null,
        ),
        lastMonitor(i),
        database(i),
    )

    private fun database(i: HealthInputs): HealthRow = when {
        i.databaseQuarantinedAt != null -> HealthRow(
            "Database", "Reset after damage", HealthLevel.ATTENTION,
            "The data file was damaged (${RelativeTime.ago(i.now, i.databaseQuarantinedAt)}) and set aside. Restore your latest backup under Backup & restore.",
        )
        !i.databaseOk -> HealthRow("Database", "Problem detected", HealthLevel.ATTENTION, "Export a backup now, then restore it if problems continue.")
        else -> HealthRow("Database", "OK", HealthLevel.OK)
    }

    private fun screen(i: HealthInputs): HealthRow = when {
        !i.usageAccess -> HealthRow("Screen monitoring", "Needs usage access", HealthLevel.ATTENTION)
        !i.monitoringEnabled -> HealthRow("Screen monitoring", "Off", HealthLevel.OFF, "Switched off on the SCREEN tab.")
        i.monitorServiceRunning -> HealthRow("Screen monitoring", "Active", HealthLevel.OK)
        else -> HealthRow(
            "Screen monitoring", "Not running", HealthLevel.ATTENTION,
            "Live monitoring is stopped. Periodic checks still run about every 15 minutes; open DAYZERO to restart it.",
        )
    }

    private fun reminders(i: HealthInputs): HealthRow = when {
        !i.notificationsAllowed -> HealthRow("Task reminders", "Blocked", HealthLevel.ATTENTION, "Notifications are off, so reminders cannot appear.")
        i.activeTasks > 0 && !i.exactAlarmsAllowed ->
            HealthRow("Task reminders", "Limited", HealthLevel.ATTENTION, "Exact alarms are off, so reminders may arrive late. ${i.activeTasks} active task(s).")
        i.activeTasks > 0 -> HealthRow("Task reminders", "Ready", HealthLevel.OK, "${i.activeTasks} active task(s) scheduled.")
        else -> HealthRow("Task reminders", "Ready", HealthLevel.OK, "No active tasks.")
    }

    private fun payments(i: HealthInputs): HealthRow = when {
        !i.notificationListenerAccess -> HealthRow("Payment tracking", "Needs notification access", HealthLevel.ATTENTION)
        i.paymentAppsSelected == 0 -> HealthRow("Payment tracking", "No payment app selected", HealthLevel.ATTENTION)
        !i.listenerConnected -> HealthRow(
            "Payment tracking", "Not connected", HealthLevel.ATTENTION,
            "Access is granted but Android has not connected the listener. Toggling Notification access off and on usually fixes this.",
        )
        i.lastPaymentDetected == null -> HealthRow(
            "Payment tracking", "Listening — not yet verified", HealthLevel.UNVERIFIED,
            "No payment has been detected yet. Permission alone does not prove detection works; see the device testing guide.",
        )
        else -> HealthRow("Payment tracking", "Active", HealthLevel.OK, "Last payment detected ${RelativeTime.ago(i.now, i.lastPaymentDetected)}.")
    }

    private fun lastMonitor(i: HealthInputs): HealthRow {
        val t = i.lastMonitorOk
        val expected = i.usageAccess && i.monitoringEnabled
        val stale = expected && (t == null || i.now - t > STALE_MS)
        return HealthRow(
            "Last monitoring check", if (t == null) "Never" else RelativeTime.ago(i.now, t),
            when { !expected -> HealthLevel.OFF; stale -> HealthLevel.ATTENTION; else -> HealthLevel.OK },
            if (stale) "No successful check for a while. The system may be pausing DAYZERO in the background." else null,
        )
    }
}
