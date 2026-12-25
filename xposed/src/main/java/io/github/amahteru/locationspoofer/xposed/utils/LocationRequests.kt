package io.github.amahteru.locationspoofer.xposed.utils

import android.os.SystemClock

internal class LocationRequests(
    private val hookListener: (Class<*>) -> Unit,
    private val cancel: (owner: Any, listener: Any) -> Unit = { _, _ -> },
) {
    class Request(val owner: Any, val tag: Any?, val isClient: Boolean) {
        val listeners = mutableListOf<Any>()
        var maxUpdates = UNLIMITED
        var remaining = 0
        var expiresAt = Long.MAX_VALUE

        fun has(listener: Any): Boolean = listeners.any { it === listener }

        fun consume() {
            if (remaining != UNLIMITED) remaining--
        }
    }

    private val requests = mutableListOf<Request>()

    @Volatile private var pushThread: Thread? = null

    private fun prepare(listener: Any) {
        runCatching { hookListener(listener.javaClass) }
    }

    fun start(
        owner: Any,
        listener: Any,
        tag: Any? = null,
        maxUpdates: Int = UNLIMITED,
        expiresAt: Long = Long.MAX_VALUE,
    ): Request {
        prepare(listener)
        val request = Request(owner, tag, isClient = false)
        request.listeners += listener
        request.remaining = maxUpdates
        request.expiresAt = expiresAt
        synchronized(requests) {
            requests.removeAll { it.tag == tag && it.has(listener) }
            requests += request
        }
        return request
    }

    fun drop(request: Request) {
        synchronized(requests) { requests.remove(request) }
    }

    fun remove(listener: Any) {
        synchronized(requests) { requests.removeAll { it.has(listener) } }
    }

    fun attach(client: Any, listener: Any) {
        prepare(listener)
        updateClient(client) { if (!it.has(listener)) it.listeners += listener }
    }

    fun detach(client: Any, listener: Any) =
        updateClient(client) { request -> request.listeners.removeAll { it === listener } }

    fun configure(client: Any, maxUpdates: Int) =
        updateClient(client) {
            it.maxUpdates = maxUpdates
            if (it.remaining > 0) it.remaining = maxUpdates
        }

    fun resume(client: Any) = updateClient(client) { it.remaining = it.maxUpdates }

    fun pause(client: Any) = updateClient(client) { it.remaining = 0 }

    fun forget(client: Any) {
        synchronized(requests) { requests.removeAll { it.isClient && it.owner === client } }
    }

    private fun updateClient(client: Any, update: (Request) -> Unit) {
        synchronized(requests) {
            val request =
                requests.firstOrNull { it.isClient && it.owner === client }
                    ?: Request(client, null, isClient = true).also { requests += it }
            update(request)
            if (
                request.listeners.isEmpty() &&
                    request.remaining <= 0 &&
                    request.maxUpdates == UNLIMITED
            ) {
                requests -= request
            }
        }
    }

    fun delivered(listener: Any?) {
        if (listener == null || Thread.currentThread() === pushThread) return
        synchronized(requests) {
            requests.filter { it.remaining > 0 && it.has(listener) }.forEach { it.consume() }
            discardFinished()
        }
    }

    fun push(deliver: (owner: Any, listener: Any) -> Unit) {
        val due = mutableListOf<Pair<Any, Any>>()
        val finished = mutableListOf<Pair<Any, Any>>()
        synchronized(requests) {
            val now = SystemClock.elapsedRealtime()
            requests.removeAll { it.expiresAt <= now }
            val active = requests.filter { it.remaining > 0 }
            active.forEach { it.consume() }
            for (request in active) {
                for (listener in request.listeners) {
                    if (due.none { it.second === listener }) due += request.owner to listener
                    val isDone = active.none { it.remaining > 0 && it.has(listener) }
                    if (isDone && finished.none { it.second === listener }) {
                        finished += request.owner to listener
                    }
                }
            }
            discardFinished()
        }
        for ((owner, listener) in finished) runCatching { cancel(owner, listener) }
        pushThread = Thread.currentThread()
        try {
            for ((owner, listener) in due) runCatching { deliver(owner, listener) }
        } finally {
            pushThread = null
        }
    }

    private fun discardFinished() {
        requests.removeAll { !it.isClient && it.remaining <= 0 }
    }

    fun save(): Array<Any?> =
        synchronized(requests) {
            requests
                .map {
                    arrayOf(
                        it.owner,
                        it.tag,
                        it.isClient,
                        it.listeners.toTypedArray(),
                        it.maxUpdates,
                        it.remaining,
                        it.expiresAt,
                    )
                }
                .toTypedArray()
        }

    fun restore(state: Any?) {
        for (saved in (state as? Array<*>)?.filterIsInstance<Array<*>>().orEmpty()) {
            val request = Request(saved[0]!!, saved[1], saved[2] as Boolean)
            request.listeners.addAll((saved[3] as Array<*>).filterNotNull())
            request.maxUpdates = saved[4] as Int
            request.remaining = saved[5] as Int
            request.expiresAt = saved[6] as Long
            request.listeners.forEach { prepare(it) }
            synchronized(requests) { requests += request }
        }
    }

    fun clear() {
        synchronized(requests) { requests.clear() }
    }

    companion object {
        const val UNLIMITED = Int.MAX_VALUE
    }
}
