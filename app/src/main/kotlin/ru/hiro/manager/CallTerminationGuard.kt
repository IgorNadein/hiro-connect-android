package ru.hiro.manager

import java.util.concurrent.atomic.AtomicBoolean

/**
 * A termination request belongs to one Telecom connection, not to a global
 * time window. Never drop a user's hangup because a different call just ended.
 */
internal class CallTerminationGuard {
    private val requested = AtomicBoolean(false)

    fun request(): Boolean = requested.compareAndSet(false, true)

    val isRequested: Boolean
        get() = requested.get()
}
