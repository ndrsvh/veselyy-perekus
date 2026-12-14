package com.razdeli.domain.crdt

import kotlinx.serialization.Serializable

/**
 * Гибридные логические часы (Hybrid Logical Clock) для строгого полного порядка
 * событий CRDT без центрального сервера.
 */
@Serializable
data class Hlc(
    val wallTimeMs: Long,
    val counter: Int,
    val nodeId: String,
) : Comparable<Hlc> {
    override fun compareTo(other: Hlc): Int {
        val timeCmp = wallTimeMs.compareTo(other.wallTimeMs)
        if (timeCmp != 0) return timeCmp
        val counterCmp = counter.compareTo(other.counter)
        if (counterCmp != 0) return counterCmp
        return nodeId.compareTo(other.nodeId)
    }
}

class HlcClock(
    private val nodeId: String,
    initial: Hlc = Hlc(0L, 0, nodeId),
) {
    private var lastWallTimeMs: Long = initial.wallTimeMs
    private var lastCounter: Int = initial.counter

    @Synchronized
    fun tick(nowMs: Long): Hlc {
        if (nowMs > lastWallTimeMs) {
            lastWallTimeMs = nowMs
            lastCounter = 0
        } else {
            lastCounter += 1
        }
        return Hlc(lastWallTimeMs, lastCounter, nodeId)
    }

    @Synchronized
    fun observe(remote: Hlc, nowMs: Long): Hlc {
        val maxWall = maxOf(nowMs, lastWallTimeMs, remote.wallTimeMs)
        lastCounter = when {
            maxWall == lastWallTimeMs && maxWall == remote.wallTimeMs ->
                maxOf(lastCounter, remote.counter) + 1
            maxWall == lastWallTimeMs -> lastCounter + 1
            maxWall == remote.wallTimeMs -> remote.counter + 1
            else -> 0
        }
        lastWallTimeMs = maxWall
        return Hlc(lastWallTimeMs, lastCounter, nodeId)
    }
}
