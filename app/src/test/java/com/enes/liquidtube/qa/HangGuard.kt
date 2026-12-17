package com.enes.liquidtube.qa

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.BlockJUnit4ClassRunner
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * A hung test fails with its name instead of stalling the whole run.
 *
 * Unlike JUnit's `Timeout`, the test keeps running on its own thread (Robolectric's main thread must stay the main
 * thread). A watcher waits [limitSec]; then it writes every thread's stack to `build/test-hangs/<test>.txt` and to
 * stderr and interrupts the test thread. If the test still hasn't returned [graceSec] later (it swallowed the
 * interrupt, or waits on something that ignores it), the test JVM is halted: Gradle then reports the worker as crashed
 * and the file names the test.
 */
class HangGuard(
    private val limitSec: Long = System.getProperty("qa.testTimeoutSec")?.toLongOrNull() ?: 240,
    private val graceSec: Long = 20,
) : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            val testThread = Thread.currentThread()
            val name = "${description.className}.${description.methodName}"
            val lock = Object()
            var finished = false
            var timedOut = false
            val watcher = Thread({
                synchronized(lock) {
                    val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(limitSec)
                    while (!finished) {
                        val left = until - System.nanoTime()
                        if (left <= 0) break
                        TimeUnit.NANOSECONDS.timedWait(lock, left)
                    }
                    if (finished) return@Thread
                    timedOut = true
                }
                report(name, "hung for ${limitSec}s, interrupting")
                testThread.interrupt()
                synchronized(lock) {
                    val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(graceSec)
                    while (!finished) {
                        val left = until - System.nanoTime()
                        if (left <= 0) break
                        TimeUnit.NANOSECONDS.timedWait(lock, left)
                    }
                    if (finished) return@Thread
                }
                report(name, "still hung ${graceSec}s after the interrupt, halting the test JVM")
                Runtime.getRuntime().halt(3)
            }, "HangGuard $name").apply { isDaemon = true }
            watcher.start()
            var failure: Throwable? = null
            try {
                base.evaluate()
            } catch (t: Throwable) {
                failure = t
            } finally {
                synchronized(lock) { finished = true; lock.notifyAll() }
                Thread.interrupted() // don't leak the interrupt into the next test on this thread
            }
            if (timedOut) throw AssertionError("$name hung for more than ${limitSec}s (stacks in build/test-hangs)", failure)
            failure?.let { throw it }
        }
    }

    private fun report(name: String, what: String) {
        val text = buildString {
            appendLine("HangGuard: $name $what")
            Thread.getAllStackTraces().forEach { (t, stack) ->
                appendLine("\"${t.name}\" ${t.state}")
                stack.forEach { appendLine("    at $it") }
                appendLine()
            }
        }
        System.err.println(text)
        runCatching { File("build/test-hangs").apply { mkdirs() }.resolve("$name.txt").appendText(text) }
    }
}

/** RobolectricTestRunner with [HangGuard] on every test. */
class QaRunner(klass: Class<*>) : RobolectricTestRunner(klass) {
    override fun getHelperTestRunner(bootstrappedTestClass: Class<*>): HelperTestRunner =
        object : HelperTestRunner(bootstrappedTestClass) {
            override fun getTestRules(target: Any?): MutableList<TestRule> =
                super.getTestRules(target).apply { add(HangGuard()) }
        }
}

/** Plain JUnit runner with [HangGuard] on every test. */
class TimedRunner(klass: Class<*>) : BlockJUnit4ClassRunner(klass) {
    override fun getTestRules(target: Any?): MutableList<TestRule> =
        super.getTestRules(target).apply { add(HangGuard()) }
}
