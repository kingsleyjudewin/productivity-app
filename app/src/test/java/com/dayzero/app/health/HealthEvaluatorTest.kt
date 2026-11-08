package com.dayzero.app.health

import com.dayzero.app.domain.health.HealthEvaluator
import com.dayzero.app.domain.health.HealthInputs
import com.dayzero.app.domain.health.HealthLevel
import com.dayzero.app.domain.health.RelativeTime
import org.junit.Assert.*
import org.junit.Test

class HealthEvaluatorTest {
    private val NOW = 10_000_000_000L
    private fun base() = HealthInputs(
        now = NOW, usageAccess = true, notificationListenerAccess = true, notificationsAllowed = true, batteryUnrestricted = true,
        monitoringEnabled = true, monitorServiceRunning = true, listenerConnected = true, paymentAppsSelected = 1,
        exactAlarmsAllowed = true, activeTasks = 2, lastMonitorOk = NOW - 60_000, lastReminderSync = NOW - 60_000,
        lastPaymentDetected = NOW - 120_000, databaseOk = true,
    )
    private fun row(i: HealthInputs, label: String) = HealthEvaluator.evaluate(i).first { it.label == label }

    @Test fun everythingHealthy() {
        val rows = HealthEvaluator.evaluate(base())
        assertEquals("Active", rows.first { it.label == "Screen monitoring" }.value)
        assertEquals("Ready", rows.first { it.label == "Task reminders" }.value)
        assertEquals("Active", rows.first { it.label == "Payment tracking" }.value)
        assertTrue(rows.all { it.level == HealthLevel.OK })
    }

    // ---- never claim ACTIVE when it is not running
    @Test fun screenMonitoring_permissionAloneIsNotActive() {
        val r = row(base().copy(monitorServiceRunning = false), "Screen monitoring")
        assertEquals("Not running", r.value); assertEquals(HealthLevel.ATTENTION, r.level)
    }
    @Test fun screenMonitoring_withoutUsageAccess() {
        val r = row(base().copy(usageAccess = false, monitorServiceRunning = true), "Screen monitoring")
        assertEquals("Needs usage access", r.value); assertNotEquals(HealthLevel.OK, r.level)
    }
    @Test fun screenMonitoring_switchedOff() {
        val r = row(base().copy(monitoringEnabled = false, monitorServiceRunning = false), "Screen monitoring")
        assertEquals("Off", r.value); assertEquals(HealthLevel.OFF, r.level)
    }
    @Test fun paymentTracking_accessGrantedButNoPaymentSeen_isUnverifiedNotActive() {
        val r = row(base().copy(lastPaymentDetected = null), "Payment tracking")
        assertEquals(HealthLevel.UNVERIFIED, r.level); assertNotEquals("Active", r.value); assertTrue(r.value.contains("not yet verified"))
    }
    @Test fun paymentTracking_notConnectedIsNotActive() {
        val r = row(base().copy(listenerConnected = false), "Payment tracking")
        assertEquals("Not connected", r.value); assertEquals(HealthLevel.ATTENTION, r.level)
    }
    @Test fun paymentTracking_noAccess_noApps() {
        assertEquals("Needs notification access", row(base().copy(notificationListenerAccess = false), "Payment tracking").value)
        assertEquals("No payment app selected", row(base().copy(paymentAppsSelected = 0), "Payment tracking").value)
    }
    @Test fun paymentTracking_activeOnlyAfterRealDetection() {
        val r = row(base(), "Payment tracking")
        assertEquals("Active", r.value); assertTrue(r.hint!!.contains("2 min ago"))
    }
    @Test fun reminders_blockedWithoutNotifications() {
        assertEquals("Blocked", row(base().copy(notificationsAllowed = false), "Task reminders").value)
    }
    @Test fun reminders_limitedWithoutExactAlarms_onlyWhenTasksExist() {
        assertEquals("Limited", row(base().copy(exactAlarmsAllowed = false), "Task reminders").value)
        assertEquals("Ready", row(base().copy(exactAlarmsAllowed = false, activeTasks = 0), "Task reminders").value)
    }
    @Test fun batteryOptimised_isFlagged() {
        val r = row(base().copy(batteryUnrestricted = false), "Battery optimisation")
        assertEquals("Optimised", r.value); assertEquals(HealthLevel.ATTENTION, r.level); assertTrue(r.hint!!.contains("Vivo"))
    }
    @Test fun permissionRows_reflectState() {
        assertEquals("Not granted", row(base().copy(usageAccess = false), "Usage access").value)
        assertEquals("Denied", row(base().copy(notificationsAllowed = false), "Notification permission").value)
        assertEquals(HealthLevel.OFF, row(base().copy(notificationListenerAccess = false, paymentAppsSelected = 0), "Notification access").level)
        assertEquals(HealthLevel.ATTENTION, row(base().copy(notificationListenerAccess = false), "Notification access").level)
    }
    @Test fun lastMonitoring_freshStaleAndNever() {
        assertEquals(HealthLevel.OK, row(base(), "Last monitoring check").level)
        val stale = row(base().copy(lastMonitorOk = NOW - 4 * 3_600_000), "Last monitoring check")
        assertEquals(HealthLevel.ATTENTION, stale.level); assertEquals("4 h ago", stale.value)
        val never = row(base().copy(lastMonitorOk = null), "Last monitoring check")
        assertEquals("Never", never.value); assertEquals(HealthLevel.ATTENTION, never.level)
        assertEquals(HealthLevel.OFF, row(base().copy(lastMonitorOk = null, usageAccess = false), "Last monitoring check").level)
    }
    @Test fun quarantinedDatabaseTellsTheUserToRestore() {
        val r = row(base().copy(databaseQuarantinedAt = NOW - 120_000), "Database")
        assertEquals("Reset after damage", r.value); assertEquals(HealthLevel.ATTENTION, r.level); assertTrue(r.hint!!.contains("Restore"))
    }
    @Test fun databaseProblemIsSurfaced() {
        assertEquals("Problem detected", row(base().copy(databaseOk = false), "Database").value)
    }
    @Test fun relativeTime() {
        assertEquals("never", RelativeTime.ago(NOW, null)); assertEquals("just now", RelativeTime.ago(NOW, NOW - 10_000))
        assertEquals("2 min ago", RelativeTime.ago(NOW, NOW - 120_000)); assertEquals("3 h ago", RelativeTime.ago(NOW, NOW - 3 * 3_600_000))
        assertEquals("2 d ago", RelativeTime.ago(NOW, NOW - 49 * 3_600_000)); assertEquals("just now", RelativeTime.ago(NOW, NOW + 5_000))
    }
}
