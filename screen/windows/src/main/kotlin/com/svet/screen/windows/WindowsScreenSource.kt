package com.svet.screen.windows

import com.svet.source.ScreenSource
import io.github.oshai.kotlinlogging.KotlinLogging

private val log = KotlinLogging.logger {}

/**
 * Захват основного экрана через DXGI Desktop Duplication.
 *
 * Если экран не менялся, [capture] возвращает прежний кадр. Система отзывает доступ при смене режима экрана,
 * переходе в полноэкранный режим, на экране блокировки и запросе UAC: тогда [capture] тоже возвращает прежний
 * кадр и периодически открывает сеанс заново. Размер кадра не меняется за всё время работы.
 *
 * @param openSession открывает сеанс захвата; параметр - наибольшее ожидание первого кадра, мс
 * @param nanoTime часы для паузы между попытками, нс
 */
internal class WindowsScreenSource(
    private val openSession: (firstFrameTimeout: Int) -> DesktopSession,
    private val nanoTime: () -> Long = System::nanoTime
) : ScreenSource {

    private var session: DesktopSession? = openSession(START_TIMEOUT)

    override val name = "DXGI Desktop Duplication"
    override val width: Int = session!!.width
    override val height: Int = session!!.height

    override var frameNumber = 0L
        private set

    private val pixels = IntArray(width * height)
    private val lock = Any()
    private var closed = false
    private var retryTime = 0L

    override fun capture(): IntArray = synchronized(lock) {
        check(!closed) { "Screen capture is closed" }
        val current = session ?: reopen()
        if (current != null) {
            try {
                if (current.grab(pixels, width, height)) frameNumber++
            } catch (ex: RuntimeException) {
                log.warn { "Screen capture interrupted: ${ex.message}" }
                current.close()
                session = null
                retryTime = nanoTime() + RETRY_NANOS
            }
        }
        pixels
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            session?.close()
            session = null
        }
    }

    // пока доступ не вернулся, попытки идут не чаще раза в RETRY_NANOS
    private fun reopen(): DesktopSession? {
        if (nanoTime() - retryTime < 0) return null
        return try {
            openSession(RETRY_TIMEOUT).also {
                session = it
                log.info { "Screen capture restored" }
            }
        } catch (ex: RuntimeException) {
            log.debug { "Screen capture is still unavailable: ${ex.message}" }
            retryTime = nanoTime() + RETRY_NANOS
            null
        }
    }

    private companion object {
        const val START_TIMEOUT = 2000
        const val RETRY_TIMEOUT = 200
        const val RETRY_NANOS = 500_000_000L
    }
}
