package com.svet.pipeline

import com.svet.engine.FrameGenerator
import com.svet.transport.LedTransport
import io.github.oshai.kotlinlogging.KotlinLogging
import java.util.concurrent.locks.LockSupport
import kotlin.concurrent.thread

private val log = KotlinLogging.logger {}

/**
 * Конвейер вывода: поток движка пишет кадры в [FrameBuffer], поток тикера с заданной частотой
 * берёт последний кадр, обрабатывает и передаёт в транспорт.
 *
 * Экземпляр запускается один раз.
 *
 * @param generator движок эффекта
 * @param transport получатель кадров, уже открытый
 * @param ledsCount количество светодиодов
 * @param postProcessor обработка перед выводом
 * @param fps частота кадров
 * @param onStats получает раз в секунду количество отправленных и созданных кадров
 */
class OutputPipeline(
    private val generator: FrameGenerator,
    private val transport: LedTransport,
    ledsCount: Int,
    private val postProcessor: PostProcessor = PostProcessor(ledsCount),
    private val fps: Int = DEFAULT_FPS,
    private val onStats: (sent: Int, generated: Int) -> Unit = { sent, generated ->
        print("\rsent: $sent fps | generated: $generated fps".padEnd(60))
    }
) {

    private val frameBuffer = FrameBuffer(ledsCount)

    @Volatile
    private var running = false

    @Volatile
    private var producedCount = 0

    private var producer: Thread? = null
    private var ticker: Thread? = null

    fun start() {
        running = true
        producer = thread(name = "frame-producer") {
            runAtFrameRate {
                generator.generate(frameBuffer.backBuffer())
                frameBuffer.publish()
                producedCount++
            }
        }

        var sentCount = 0
        var lastProducedCount = 0
        var statsTime = System.nanoTime()
        ticker = thread(name = "frame-ticker") {
            runAtFrameRate {
                val frame = frameBuffer.latest()
                if (frame != null && transport.send(postProcessor.process(frame))) {
                    sentCount++
                }

                if (System.nanoTime() - statsTime >= NANOS_PER_SECOND) {
                    val produced = producedCount
                    onStats(sentCount, produced - lastProducedCount)
                    lastProducedCount = produced
                    sentCount = 0
                    statsTime = System.nanoTime()
                }
            }
        }
        log.info { "Task ${generator.name} launched at $fps fps" }
    }

    /** Останавливает оба потока и дожидается их завершения. */
    fun stop() {
        running = false
        producer?.join(JOIN_TIMEOUT_MILLIS)
        ticker?.join(JOIN_TIMEOUT_MILLIS)
        log.info { "Task ${generator.name} stopped" }
    }

    private inline fun runAtFrameRate(action: () -> Unit) {
        val period = NANOS_PER_SECOND / fps
        var next = System.nanoTime()
        try {
            while (running) {
                action()
                next += period
                val now = System.nanoTime()
                if (next < now) {
                    next = now
                }
                while (running && System.nanoTime() < next) {
                    LockSupport.parkNanos(next - System.nanoTime())
                }
            }
        } catch (ex: Exception) {
            running = false
            log.error(ex) { "Task ${generator.name} failed, press Enter to exit" }
        }
    }

    /**
     * @property DEFAULT_FPS частота кадров по умолчанию
     */
    companion object {
        const val DEFAULT_FPS = 30
        private const val NANOS_PER_SECOND = 1_000_000_000L
        private const val JOIN_TIMEOUT_MILLIS = 2000L
    }
}
