package com.dayzero.app.hardening

import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Reads the real source manifest, so a new permission or exported component fails the build until reviewed. */
class ManifestAuditTest {
    private val ns = "http://schemas.android.com/apk/res/android"
    private val root: Element = run {
        val f = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml").map(::File).first { it.exists() }
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(f).documentElement
    }
    private fun names(tag: String) = (0 until root.getElementsByTagName(tag).length).map { root.getElementsByTagName(tag).item(it) as Element }
    private fun Element.a(n: String) = getAttributeNS(ns, n)

    @Test fun permissionsAreExactlyTheDocumentedSet_andThereIsNoInternet() {
        val perms = names("uses-permission").map { it.a("name").substringAfterLast('.') }.toSet()
        assertEquals(
            setOf("POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED", "SCHEDULE_EXACT_ALARM", "PACKAGE_USAGE_STATS", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_SPECIAL_USE"),
            perms,
        )
        val forbidden = listOf("INTERNET", "ACCESS_NETWORK_STATE", "READ_SMS", "RECEIVE_SMS", "READ_CONTACTS", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE",
            "QUERY_ALL_PACKAGES", "SYSTEM_ALERT_WINDOW", "BIND_ACCESSIBILITY_SERVICE", "RECORD_AUDIO", "CAMERA", "ACCESS_FINE_LOCATION", "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS")
        forbidden.forEach { assertFalse("$it must not be requested", it in perms) }
    }
    @Test fun noAccessibilityService_noInternetCapableComponents() {
        assertTrue(names("service").none { it.a("permission").contains("ACCESSIBILITY") })
        // The only provider is the library's startup provider, declared solely to remove WorkManager's auto-initializer
        // (it is initialised on demand instead). It must stay private; any other provider fails this test.
        val providers = names("provider")
        assertEquals(listOf("androidx.startup.InitializationProvider"), providers.map { it.a("name") })
        assertEquals("false", providers.single().a("exported"))
    }
    @Test fun profileInstallReceiverIsStrippedFromTheMergedManifest() {
        assertTrue(names("receiver").any {
            it.a("name") == "androidx.profileinstaller.ProfileInstallReceiver" &&
                it.getAttributeNS("http://schemas.android.com/tools", "node") == "remove"
        })
    }
    @Test fun systemBackupIsDisabled_userBackupIsLocalOnly() {
        assertEquals("false", names("application").single().a("allowBackup"))
    }
    @Test fun everyReceiverIsPrivate() {
        // Entries marked tools:node="remove" strip a library receiver from the merged manifest; they are not components.
        names("receiver").filter { it.getAttributeNS("http://schemas.android.com/tools", "node") != "remove" }.forEach { assertEquals("${it.a("name")} must not be exported", "false", it.a("exported")) }
    }
    @Test fun onlyTheLauncherActivityAndNotificationListenerAreExported() {
        val activities = names("activity")
        assertEquals(listOf(".MainActivity"), activities.filter { it.a("exported") == "true" }.map { it.a("name") })
        val exportedServices = names("service").filter { it.a("exported") == "true" }
        assertEquals(listOf(".payments.PaymentListenerService"), exportedServices.map { it.a("name") })
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", exportedServices.single().a("permission"))
        assertEquals("false", names("service").first { it.a("name") == ".monitor.MonitorService" }.a("exported"))
    }
    @Test fun foregroundServiceDeclaresItsTypeAndJustification() {
        val s = names("service").first { it.a("name") == ".monitor.MonitorService" }
        assertEquals("specialUse", s.a("foregroundServiceType"))
        assertTrue(s.getElementsByTagName("property").length == 1)
    }
    @Test fun bootReceiverListensForRestartAndClockEvents() {
        val boot = names("receiver").first { it.a("name") == ".reminders.BootReceiver" }
        val actions = (0 until boot.getElementsByTagName("action").length).map { (boot.getElementsByTagName("action").item(it) as Element).a("name") }.toSet()
        assertEquals(setOf("android.intent.action.BOOT_COMPLETED", "android.intent.action.MY_PACKAGE_REPLACED", "android.intent.action.TIME_SET", "android.intent.action.TIMEZONE_CHANGED"), actions)
    }
}
