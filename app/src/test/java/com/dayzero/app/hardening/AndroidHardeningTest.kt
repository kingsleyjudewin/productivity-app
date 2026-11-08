package com.dayzero.app.hardening

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dayzero.app.domain.SingleFlight
import com.dayzero.app.domain.TaskAction
import com.dayzero.app.domain.usage.InterventionAction
import com.dayzero.app.domain.health.HealthEvaluator
import com.dayzero.app.domain.health.InMemoryHealthStore
import com.dayzero.app.data.repo.PaymentAppRepository
import com.dayzero.app.health.DeviceHealthChecker
import com.dayzero.app.monitor.MonitorController
import com.dayzero.app.monitor.MonitorIntents
import com.dayzero.app.monitor.MonitorService
import com.dayzero.app.payments.AndroidBudgetNotifier
import com.dayzero.app.payments.PaymentListenerService
import com.dayzero.app.reminders.BootReceiver
import com.dayzero.app.reminders.Channels
import com.dayzero.app.reminders.TaskIntents
import com.dayzero.app.support.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class AndroidHardeningTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val app get() = ctx as Application
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)
    private lateinit var env: RecoveryEnv

    @Before fun setUp() {
        env = RecoveryEnv()
        MonitorService.running = false; PaymentListenerService.connected = false
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(nm).setNotificationsEnabled(true)
    }
    @After fun tearDown() { env.close(); MonitorService.running = false; PaymentListenerService.connected = false }

    // ---------------------------------------------------------------- notification channels
    @Test fun channelsAreCreatedWithTheRightImportance_andIdempotently() {
        Channels.ensure(ctx); Channels.ensure(ctx)
        val expect = mapOf(
            Channels.CHECK_IN to NotificationManager.IMPORTANCE_HIGH, Channels.OVERDUE to NotificationManager.IMPORTANCE_HIGH,
            Channels.INTERVENTION to NotificationManager.IMPORTANCE_HIGH, Channels.BUDGET to NotificationManager.IMPORTANCE_HIGH,
            Channels.MONITOR to NotificationManager.IMPORTANCE_LOW, Channels.MONITOR_STATUS to NotificationManager.IMPORTANCE_DEFAULT,
        )
        expect.forEach { (id, imp) -> assertEquals(id, imp, nm.getNotificationChannel(id).importance) }
        assertEquals(expect.size, nm.notificationChannels.size)
    }
    @Test fun monitoringNotificationChannelIsSilentAndUnbadged() {
        Channels.ensure(ctx)
        val c = nm.getNotificationChannel(Channels.MONITOR)
        assertFalse(c.canShowBadge())
    }
    @Test fun budgetChannelHidesContentOnLockScreen() {
        Channels.ensure(ctx)
        assertEquals(Notification.VISIBILITY_PRIVATE, nm.getNotificationChannel(Channels.BUDGET).lockscreenVisibility)
    }

    // ---------------------------------------------------------------- PendingIntent security
    private fun assertSafe(pi: PendingIntent, expectedTarget: String, broadcast: Boolean) {
        val sp = shadowOf(pi)
        assertTrue("must be IMMUTABLE", sp.flags and PendingIntent.FLAG_IMMUTABLE != 0)
        assertEquals(broadcast, sp.isBroadcastIntent)
        val intent = sp.savedIntent
        assertEquals("explicit component, never an implicit action others could hijack", expectedTarget, intent.component?.className)
    }
    @Test fun taskNotificationActionsAreImmutableAndExplicit() {
        TaskAction.entries.forEach { a -> assertSafe(TaskIntents.actionPending(ctx, 5, a), "com.dayzero.app.reminders.TaskActionReceiver", true) }
        assertSafe(TaskIntents.openApp(ctx, 5, false), "com.dayzero.app.MainActivity", false)
    }
    @Test fun interventionActionsAreImmutableAndExplicit() {
        InterventionAction.entries.forEach { a -> assertSafe(MonitorIntents.actionPending(ctx, IG, a), "com.dayzero.app.monitor.InterventionActionReceiver", true) }
        assertSafe(MonitorIntents.openApp(ctx), "com.dayzero.app.MainActivity", false)
    }
    @Test fun actionPendingIntentsAreDistinctPerTaskAndAction() {
        val a = shadowOf(TaskIntents.actionPending(ctx, 1, TaskAction.DONE)).savedIntent
        val b = shadowOf(TaskIntents.actionPending(ctx, 2, TaskAction.DONE)).savedIntent
        val c = shadowOf(TaskIntents.actionPending(ctx, 1, TaskAction.IN_PROGRESS)).savedIntent
        assertFalse(a.filterEquals(b)); assertFalse(a.filterEquals(c))
    }
    @Test fun unknownOrForgedActionsAreNotMapped() {
        listOf(null, "", "android.intent.action.VIEW", "com.dayzero.app.action.DONE ", "com.evil.DONE").forEach {
            assertNull(it, TaskIntents.parse(it)); assertNull(it, MonitorIntents.parse(it))
        }
    }
    @Test fun actionOnAMissingTaskOrAppDoesNothing() = runBlocking {
        env.base.processor.handle(424242, TaskAction.DONE)
        assertTrue(env.base.notifier.checkIns.isEmpty())
        env.screen.processor.handle("com.nonexistent", InterventionAction.REMIND)
        assertTrue(env.screen.notifier.shown.isEmpty())
    }
    @Test fun repeatedDoneTapIsHarmless() = runBlocking {
        val id = (env.base.repo.create(draft()) as com.dayzero.app.data.repo.TaskResult.Ok).id
        env.base.processor.handle(id, TaskAction.DONE); env.base.processor.handle(id, TaskAction.DONE)
        assertEquals(com.dayzero.app.domain.TaskStatus.DONE, env.db.taskDao().get(id)!!.status)
    }

    // ---------------------------------------------------------------- lock-screen privacy + cancellation
    @Test fun budgetAlertHidesAmountOnLockScreen_andNeverDuplicates() {
        val n = AndroidBudgetNotifier(ctx)
        n.showExceeded(4000, "INR"); n.showExceeded(4500, "INR")
        val active = shadowOf(nm).allNotifications
        assertEquals("same id: updated, never stacked", 1, active.size)
        val note = active[0]
        assertEquals(Notification.VISIBILITY_PRIVATE, note.visibility)
        assertEquals(Channels.BUDGET, note.channelId)
        val publicText = note.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertFalse("public (lock-screen) version must not show money", publicText.contains("₹") || publicText.any(Char::isDigit))
        assertTrue(note.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("₹45"))
        n.dismissExceeded()
        assertEquals(0, shadowOf(nm).allNotifications.size)
    }
    @Test fun budgetAlertRespectsRevokedNotificationPermission() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AndroidBudgetNotifier(ctx).showExceeded(4000, "INR")
        assertEquals(0, shadowOf(nm).allNotifications.size)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AndroidBudgetNotifier(ctx).showExceeded(4000, "INR")
        assertEquals("permission restored: alerts work again", 1, shadowOf(nm).allNotifications.size)
    }

    // ---------------------------------------------------------------- duplicate service prevention
    @Test fun singleFlight_neverRunsTwoLoops() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        val sf = SingleFlight(scope)
        val live = AtomicInteger(); val peak = AtomicInteger()
        repeat(12) {
            sf.restart { val n = live.incrementAndGet(); peak.accumulateAndGet(n, ::maxOf); try { delay(60_000) } finally { live.decrementAndGet() } }
        }
        runBlocking { delay(400) }
        assertEquals(1, peak.get()); assertEquals(1, live.get()); assertTrue(sf.isActive)
        sf.cancel(); runBlocking { delay(200) }
        assertEquals(0, live.get()); assertFalse(sf.isActive)
    }
    @Test fun controllerDoesNotReEnterARunningService() {
        MonitorService.running = true
        MonitorController(ctx, env.base.settings).start()
        assertNull(shadowOf(app).peekNextStartedService())
    }
    @Test fun controllerStartsTheServiceWhenNotRunning() {
        MonitorController(ctx, env.base.settings).start()
        assertEquals(MonitorService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
    }

    // ---------------------------------------------------------------- permission revocation / restoration
    private fun usageAccess(mode: Int) =
        shadowOf(ctx.getSystemService(AppOpsManager::class.java)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName, mode)

    @Test fun serviceStopsWhenUsageAccessIsRevoked_andStartsAgainWhenRestored() = runBlocking {
        val c = MonitorController(ctx, env.base.settings)
        usageAccess(AppOpsManager.MODE_ALLOWED)
        c.sync(); assertNotNull("allowed + enabled: started", shadowOf(app).nextStartedService)
        usageAccess(AppOpsManager.MODE_IGNORED)
        c.sync(); assertNotNull("revoked: stopped", shadowOf(app).nextStoppedService)
        usageAccess(AppOpsManager.MODE_ALLOWED)
        c.sync(); assertNotNull("restored: started again", shadowOf(app).nextStartedService)
    }
    @Test fun serviceStopsWhenMonitoringIsSwitchedOff() = runBlocking {
        usageAccess(AppOpsManager.MODE_ALLOWED)
        env.base.settings.update { it.copy(monitoringEnabled = false) }
        MonitorController(ctx, env.base.settings).sync()
        assertNull(shadowOf(app).peekNextStartedService()); assertNotNull(shadowOf(app).nextStoppedService)
    }

    private fun checker() = DeviceHealthChecker(ctx, env.db, env.base.settings, PaymentAppRepository(env.db.notificationRuleDao()), InMemoryHealthStore(), env.clock)
    private fun enableListenerAccess(on: Boolean) = Settings.Secure.putString(
        ctx.contentResolver, "enabled_notification_listeners",
        if (on) "${ctx.packageName}/com.dayzero.app.payments.PaymentListenerService" else "",
    )

    @Test fun deviceHealthReadsRealPermissionState_revokeAndRestore() = runBlocking {
        usageAccess(AppOpsManager.MODE_ALLOWED); enableListenerAccess(true)
        var i = checker().inputs()
        assertTrue(i.usageAccess); assertTrue(i.notificationListenerAccess); assertTrue(i.notificationsAllowed)

        usageAccess(AppOpsManager.MODE_IGNORED); enableListenerAccess(false)
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        i = checker().inputs()
        assertFalse(i.usageAccess); assertFalse(i.notificationListenerAccess); assertFalse(i.notificationsAllowed)
        val rows = HealthEvaluator.evaluate(i).associateBy { it.label }
        assertEquals("Needs usage access", rows["Screen monitoring"]!!.value)
        assertEquals("Blocked", rows["Task reminders"]!!.value)

        usageAccess(AppOpsManager.MODE_ALLOWED); enableListenerAccess(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        i = checker().inputs()
        assertTrue(i.usageAccess && i.notificationListenerAccess && i.notificationsAllowed)
    }
    @Test fun healthNeverSaysActiveUnlessServiceAndListenerAreReallyRunning() = runBlocking {
        usageAccess(AppOpsManager.MODE_ALLOWED); enableListenerAccess(true)
        env.db.notificationRuleDao().upsert(com.dayzero.app.data.local.NotificationRuleEntity("com.phonepe.app", "PhonePe", true))
        var rows = HealthEvaluator.evaluate(checker().inputs()).associateBy { it.label }
        assertNotEquals("permission granted but service not running", "Active", rows["Screen monitoring"]!!.value)
        assertNotEquals("access granted but listener not connected", "Active", rows["Payment tracking"]!!.value)
        MonitorService.running = true; PaymentListenerService.connected = true
        rows = HealthEvaluator.evaluate(checker().inputs()).associateBy { it.label }
        assertEquals("Active", rows["Screen monitoring"]!!.value)
        assertNotEquals("connected but no payment ever detected = unverified", "Active", rows["Payment tracking"]!!.value)
    }
    @Test fun exactAlarmDenialIsReported() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertFalse(checker().inputs().exactAlarmsAllowed)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertTrue(checker().inputs().exactAlarmsAllowed)
    }

    // ---------------------------------------------------------------- restart wiring
    @Test fun bootReceiverIgnoresUnrelatedBroadcasts() {
        BootReceiver().onReceive(ctx, Intent("com.evil.FAKE_BOOT"))   // would throw (no WorkManager/Hilt here) if it acted
        BootReceiver().onReceive(ctx, Intent(Intent.ACTION_SCREEN_ON))
        assertEquals(
            setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED),
            BootReceiver.HANDLED,
        )
    }
}
