package com.svet.source

import com.svet.enums.CaptureBackend
import com.svet.pipeline.OutputPipeline
import io.github.oshai.kotlinlogging.KotlinLogging
import java.util.ServiceLoader

private val log = KotlinLogging.logger {}

/**
 * Создание источника экрана по выбранному способу захвата.
 *
 * @property DEFAULT_FRAME_WIDTH ширина кадра нативного захвата по умолчанию
 */
object ScreenSources {

    const val DEFAULT_FRAME_WIDTH = 384

    /**
     * Открывает источник экрана.
     *
     * - [CaptureBackend.AUTO]: нативный, а если его нет или он не запустился - Robot;
     * - [CaptureBackend.NATIVE]: только нативный;
     * - [CaptureBackend.ROBOT]: только Robot.
     *
     * @param backend способ захвата
     * @param frameWidth ширина кадра нативного захвата; Robot всегда отдаёт кадр размером с экран
     * @param fps наибольшая частота кадров нативного захвата
     * @param providers поставщики нативных источников
     * @param robot создаёт источник на Robot
     * @return открытый источник; закрывает его вызывающий
     * @throws IllegalStateException запрошен нативный захват, но он недоступен
     */
    fun open(
        backend: CaptureBackend,
        frameWidth: Int = DEFAULT_FRAME_WIDTH,
        fps: Int = OutputPipeline.DEFAULT_FPS,
        providers: Iterable<ScreenSourceProvider> = ServiceLoader.load(ScreenSourceProvider::class.java),
        robot: () -> ScreenSource = ::RobotScreenSource
    ): ScreenSource {
        val source = when (backend) {
            CaptureBackend.ROBOT -> robot()
            CaptureBackend.NATIVE -> openNative(providers, frameWidth, fps)
                ?: throw IllegalStateException("Native screen capture is not available on this system")
            CaptureBackend.AUTO -> openNative(providers, frameWidth, fps) ?: robot()
        }
        log.info { "Screen capture: ${source.name}, frame ${source.width}x${source.height}" }
        return source
    }

    private fun openNative(providers: Iterable<ScreenSourceProvider>, frameWidth: Int, fps: Int): ScreenSource? {
        for (provider in providers) {
            try {
                if (provider.isSupported()) return provider.create(frameWidth, fps)
            } catch (ex: Exception) {
                log.warn(ex) { "Screen capture ${provider.name} failed to start" }
            } catch (ex: LinkageError) {
                // не загрузилась нативная библиотека
                log.warn(ex) { "Screen capture ${provider.name} failed to load" }
            }
        }
        return null
    }
}
