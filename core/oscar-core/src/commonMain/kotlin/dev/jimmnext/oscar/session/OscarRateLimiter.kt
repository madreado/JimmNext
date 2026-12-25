package dev.jimmnext.oscar.session

import dev.jimmnext.oscar.handlers.RateClassParams
import dev.jimmnext.oscar.handlers.RateParamsInfo
import dev.jimmnext.oscar.handlers.SnacPair
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Клиентский Rate Limiter протокола OSCAR (AGENTS.md §4.2).
 *
 * Воспроизводит серверную формулу скользящего окна:
 *   newLevel = min(maxLevel, ((windowSize - 1) * currentLevel + elapsedMs) / windowSize)
 *
 * Предотвращает отключение сервером за флуд при массовых запросах BART/Meta/X-Status.
 */
class OscarRateLimiter(
    private val clockMs: () -> Long,
    private val safetyMarginMs: Long = 150L,
    private val sleepFn: suspend (Long) -> Unit = { ms -> delay(ms) },
) {
    private data class BucketState(
        var params: RateClassParams,
        var currentLevel: Long,
        var lastSentAtMs: Long,
    )

    private val mutex = Mutex()
    private val buckets = mutableMapOf<Int, BucketState>()
    private val snacToClass = mutableMapOf<SnacPair, Int>()
    private var defaultClassId: Int? = null

    suspend fun configure(info: RateParamsInfo) = mutex.withLock {
        val now = clockMs()
        buckets.clear()
        snacToClass.clear()
        for (cls in info.classes) {
            buckets[cls.classId] = BucketState(
                params = cls,
                currentLevel = cls.currentLevel,
                lastSentAtMs = now,
            )
        }
        snacToClass.putAll(info.snacToClass)
        defaultClassId = info.classes.firstOrNull()?.classId
    }

    suspend fun updateClass(updated: RateClassParams) = mutex.withLock {
        val now = clockMs()
        buckets[updated.classId] = BucketState(
            params = updated,
            currentLevel = updated.currentLevel,
            lastSentAtMs = now,
        )
    }

    /**
     * Запрашивает разрешение на отправку SNAC (family, subtype).
     * Если отправка прямо сейчас опустит скользящее среднее ниже safeTarget (alertLevel + margin),
     * приостанавливает корутину на расчётное время и возвращает фактическую задержку в мс.
     */
    suspend fun acquire(family: Int, subtype: Int): Long {
        while (true) {
            val waitMs: Long = mutex.withLock {
                val classId = snacToClass[SnacPair(family, subtype)] ?: defaultClassId ?: return 0L
                val bucket = buckets[classId] ?: return 0L
                val p = bucket.params
                val window = p.windowSize.coerceAtLeast(1L)
                val now = clockMs()
                val elapsed = (now - bucket.lastSentAtMs).coerceAtLeast(0L)

                val projected = computeNewLevel(bucket.currentLevel, elapsed, window, p.maxLevel)
                val safeTarget = (p.alertLevel + safetyMarginMs).coerceAtMost(p.maxLevel)

                if (projected >= safeTarget || bucket.currentLevel == p.maxLevel && elapsed == 0L && projected >= p.limitLevel) {
                    bucket.currentLevel = projected
                    bucket.lastSentAtMs = now
                    return 0L
                }

                // Решаем относительно необходимого elapsed:
                // ((window - 1) * currentLevel + neededElapsed) / window >= safeTarget
                val neededElapsed = (safeTarget * window) - ((window - 1L) * bucket.currentLevel)
                (neededElapsed - elapsed).coerceAtLeast(10L)
            }
            sleepFn(waitMs)
            // После ожидания повторно пересчитываем и фиксируем отправку
            mutex.withLock {
                val classId = snacToClass[SnacPair(family, subtype)] ?: defaultClassId ?: return waitMs
                val bucket = buckets[classId] ?: return waitMs
                val p = bucket.params
                val window = p.windowSize.coerceAtLeast(1L)
                val now = clockMs()
                val elapsed = (now - bucket.lastSentAtMs).coerceAtLeast(0L)
                bucket.currentLevel = computeNewLevel(bucket.currentLevel, elapsed, window, p.maxLevel)
                bucket.lastSentAtMs = now
            }
            return waitMs
        }
    }

    suspend fun currentLevelFor(classId: Int): Long? = mutex.withLock {
        buckets[classId]?.currentLevel
    }

    companion object {
        fun computeNewLevel(currentLevel: Long, elapsedMs: Long, windowSize: Long, maxLevel: Long): Long {
            val w = windowSize.coerceAtLeast(1L)
            val calculated = ((w - 1L) * currentLevel + elapsedMs) / w
            return calculated.coerceIn(0L, maxLevel)
        }
    }
}
