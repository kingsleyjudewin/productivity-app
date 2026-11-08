package com.dayzero.app.hardening

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Guards release hygiene: no secrets in source, keystores ignored, release is minified and uses env/property credentials. */
class ReleaseConfigTest {
    private fun f(p: String) = listOf(p, "app/$p", "../$p").map(::File).first { it.exists() }
    private val gradle get() = f("build.gradle.kts").readText()

    @Test fun signingCredentialsComeFromEnvironmentOnly() {
        assertTrue(gradle.contains("System.getenv"))
        assertFalse("no literal password", Regex("""(storePassword|keyPassword)\s*=\s*"[^"]+"""").containsMatchIn(gradle))
        assertFalse(gradle.contains("measure123"))
    }
    @Test fun keystoresAreGitIgnored() {
        val ignore = f(".gitignore").takeIf { it.exists() } ?: File("../.gitignore")
        val t = ignore.readText()
        listOf("*.jks", "*.keystore", "keystore.properties").forEach { assertTrue("$it ignored", t.contains(it)) }
    }
    @Test fun releaseIsMinifiedAndShrunk() {
        assertTrue(gradle.contains("isMinifyEnabled = true") && gradle.contains("isShrinkResources = true"))
    }
    @Test fun noKeystoreFilesInSourceTree() {
        val root = File(".").canonicalFile.let { if (File(it, "app").exists()) File(it, "app") else it }
        assertTrue(root.walkTopDown().onEnter { it.name != "build" }.none { it.extension in setOf("jks", "keystore", "p12") })
    }
}
