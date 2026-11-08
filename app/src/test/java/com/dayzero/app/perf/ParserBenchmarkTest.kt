package com.dayzero.app.perf

import com.dayzero.app.data.repo.PaymentIngestor
import com.dayzero.app.domain.money.PaymentNotification
import com.dayzero.app.domain.money.PaymentTextAnalyzer
import org.junit.Test
import java.io.File

/** JVM-host micro-benchmark of text analysis and fingerprinting. Not a device measurement. Output: build/perf/parser-bench.txt */
class ParserBenchmarkTest {
    private val samples = listOf(
        "Paid ₹120.00 to Campus Canteen via UPI. UPI Ref No 412345678901. Balance ₹1,204.50",
        "You received ₹500 from Rahul Sharma. UPI transaction successful.",
        "₹75 sent to Metro Recharge using Google Pay. Transaction ID 998877665544",
        "Payment of Rs. 2,340.00 failed. Money will be refunded within 3-5 working days.",
        "Get up to 50% cashback! Scratch card waiting. Offer ends today",
        "Your OTP is 482913. Do not share with anyone.",
    )

    @Test fun run() {
        fun median(label: String, perOp: Boolean = true, block: () -> Unit): String {
            repeat(3000) { block() } // JIT warm-up
            val runs = 25; val iters = 400
            val t = LongArray(runs) { val s = System.nanoTime(); repeat(iters) { block() }; (System.nanoTime() - s) / iters }
            t.sort()
            return "%-44s median %8.1f us/op   p95 %8.1f us/op   max %8.1f us/op\n".format(label, t[runs / 2] / 1e3, t[(runs * 0.95).toInt()] / 1e3, t[runs - 1] / 1e3)
        }
        val sb = StringBuilder()
        sb.append(median("PaymentTextAnalyzer.analyze (6 mixed texts)") { samples.forEach { PaymentTextAnalyzer.analyze(it) } }.replace("us/op", "us/6 texts"))
        val n = PaymentNotification("com.google.android.apps.nbu.paisa.user", "0|pkg|1", 1_700_000_000_000, "Google Pay", samples[0], null, null, emptyList())
        sb.append(median("PaymentIngestor.fingerprint (SHA-256 hex)") { PaymentIngestor.fingerprint(n) })
        File("build/perf").mkdirs(); File("build/perf/parser-bench.txt").writeText(sb.toString())
    }
}
