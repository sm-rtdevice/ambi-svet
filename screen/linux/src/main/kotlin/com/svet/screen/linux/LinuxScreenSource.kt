package com.svet.screen.linux

import com.svet.source.ScreenSource
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlin.concurrent.thread

private val log = KotlinLogging.logger {}

/**
 * Захват экрана Wayland через XDG Desktop Portal. Монитор выбирает пользователь в системном диалоге.
 *
 * Если экран не менялся, [capture] возвращает прежний кадр. Система закрывает сеанс на экране блокировки, при
 * отключении монитора и по кнопке остановки демонстрации экрана: тогда [capture] тоже возвращает прежний кадр,
 * а новый сеанс открывается в фоне с растущей паузой. Отказ пользователя в диалоге прекращает попытки.
 * Размер кадра не меняется за всё время работы.
 *
 * @param createSession создаёт незапущенный сеанс захвата
 * @param frameWidth желаемая ширина кадра
 * @param nanoTime часы для паузы между попытками, нс
 * @param runInBackground выполняет повторный запуск, не задерживая цикл захвата
 */
internal class LinuxScreenSource(
    private val createSession: () -> CaptureSession,
    frameWidth: Int,
    private val nanoTime: () -> Long = System::nanoTime,
    private val runInBackground: (() -> Unit) -> Unit = { task ->
        thread(isDaemon = true, name = "screen-capture-restore") { task() }
    }
) : ScreenSource {

    private var session: CaptureSession? = startFirst(frameWidth)

    override val name = "PipeWire"
    override val width: Int = session!!.width
    override val height: Int = session!!.height

    override var frameNumber = 0L
        private set

    private val pixels = IntArray(width * height)
    private val lock = Any()
    private var pending: CaptureSession? = null
    private var closed = false
    private var gaveUp = false
    private var retryTime = 0L
    private var retryDelay = FIRST_RETRY_NANOS

    override fun capture(): IntArray = synchronized(lock) {
        check(!closed) { "Screen capture is closed" }
        val current = session
        if (current != null) {
            try {
                if (current.grab(pixels)) frameNumber++
            } catch (ex: IllegalStateException) {
                log.warn { "Screen capture interrupted: ${ex.message}" }
                current.close()
                session = null
                retryDelay = FIRST_RETRY_NANOS
                retryTime = nanoTime() + retryDelay
            }
        } else if (pending == null && !gaveUp && nanoTime() - retryTime >= 0) {
            reopen()
        }
        pixels
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            // незапущенный сеанс закрывает поток, который его запускает
            pending?.cancel()
            session?.close()
            session = null
        }
    }

    private fun startFirst(frameWidth: Int): CaptureSession {
        val first = createSession()
        try {
            log.info { "Waiting for screen access; choose a monitor if the system dialog is shown" }
            first.start(frameWidth, 0, START_TIMEOUT)
        } catch (ex: RuntimeException) {
            first.close()
            throw ex
        }
        return first
    }

    // вызывается под lock
    private fun reopen() {
        val next = createSession()
        pending = next
        runInBackground {
            val failure = runCatching { next.start(width, height, RETRY_TIMEOUT) }.exceptionOrNull()
            synchronized(lock) {
                pending = null
                if (failure == null && !closed) {
                    session = next
                    log.info { "Screen capture restored" }
                } else {
                    next.close()
                    onFailure(failure)
                }
            }
        }
    }

    // вызывается под lock
    private fun onFailure(failure: Throwable?) {
        if (failure == null || closed) return
        if (failure is CaptureCancelledException) {
            gaveUp = true
            log.warn { "Screen capture stopped: ${failure.message}" }
        } else {
            log.debug { "Screen capture is still unavailable: ${failure.message}" }
            retryDelay = minOf(retryDelay * 2, LAST_RETRY_NANOS)
            retryTime = nanoTime() + retryDelay
        }
    }

    private companion object {
        const val START_TIMEOUT = 120_000
        const val RETRY_TIMEOUT = 30_000
        const val FIRST_RETRY_NANOS = 2_000_000_000L
        const val LAST_RETRY_NANOS = 30_000_000_000L
    }
}
