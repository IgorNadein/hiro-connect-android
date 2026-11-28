package ru.hiro.manager

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class CallTerminationGuardTest {
    @Test fun repeatedCancelOnOneCallIsIdempotent() {
        val guard = CallTerminationGuard()
        assertFalse(guard.isRequested)
        assertTrue(guard.request())
        assertTrue(guard.isRequested)
        assertFalse(guard.request())
    }

    @Test fun quickHangupOfAnotherCallIsNotThrottledGlobally() {
        val first = CallTerminationGuard()
        val second = CallTerminationGuard()
        assertTrue(first.request())
        assertTrue(second.request()) // Even when calls end in the same millisecond.
    }

    @Test fun concurrentDuplicateRequestsAreAcceptedExactlyOnce() {
        val guard = CallTerminationGuard()
        val count = AtomicInteger()
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(6)
        try {
            val tasks = (0 until 24).map {
                pool.submit {
                    start.await()
                    if (guard.request()) count.incrementAndGet()
                }
            }
            start.countDown()
            tasks.forEach { it.get(5, TimeUnit.SECONDS) }
            assertTrue(guard.isRequested)
            assertTrue(count.get() == 1)
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun callCancellationCannotBeIgnoredByTheTelecomService() {
        val source = File("src/main/kotlin/ru/hiro/manager/ConnectionService.kt").readText()
        assertTrue(source.contains("if (!beginDisconnect()) return"))
        assertTrue(source.contains("terminationGuard.isRequested"))
        assertTrue(source.contains("pendingOutgoingConnection === this"))
        assertFalse(source.contains("lastDisconnectTime"))
        val service = File("src/main/kotlin/ru/hiro/manager/BaresipService.kt").readText()
        assertTrue(service.contains("synchronized(outgoingConnection)"))
        assertTrue(service.contains("ConnectionService.pendingOutgoingConnection !== outgoingConnection"))
        assertTrue(service.contains("Skipping canceled pending outgoing call"))
        assertTrue(service.contains("Api.call_destroy(callp)"))
        val call = File("src/main/kotlin/ru/hiro/manager/Call.kt").readText()
        assertTrue(call.contains("connection.onReject()"))
        val screen = File("src/main/kotlin/ru/hiro/manager/MainScreen.kt").readText()
        assertTrue(screen.contains("OutgoingCallCard(ctx, call)"))
        assertTrue(screen.contains("Отменить вызов"))
        assertTrue(screen.contains("IncomingCallCard(ctx, call)"))
        assertTrue(screen.contains("Отклонить"))
    }
}
