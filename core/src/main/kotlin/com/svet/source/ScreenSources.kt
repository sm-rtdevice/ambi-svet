package com.svet.source

import com.svet.enums.CaptureBackend
import io.github.oshai.kotlinlogging.KotlinLogging
import java.util.ServiceLoader

private val log = KotlinLogging.logger {}

/**
 * Создание источника экрана по выбранному способу захвата.
 */
object ScreenSources {

    /**
     * Открывает источник экрана.
     *
     * - [CaptureBackend.AUTO]: нативный, а если его нет или он не запустился - Robot;
     * - [CaptureBackend.NATIVE]: только нативный;
     * - [CaptureBackend.ROBOT]: только Robot.
     *
     * @param backend способ захвата
     * @param providers поставщики нативных источников
     * @param robot создаёт источник на Robot
     * @return открытый источник; закрывает его вызывающий
     * @throws IllegalStateException запрошен нативный захват, но он недоступен
     */
    fun open(
        backend: CaptureBackend,
        providers: Iterable<ScreenSourceProvider> = ServiceLoader.load(ScreenSourceProvider::class.java),
        robot: () -> ScreenSource = ::RobotScreenSource
    ): ScreenSource {
        val source = when (backend) {
            CaptureBackend.ROBOT -> robot()
            CaptureBackend.NATIVE -> openNative(providers)
                ?: throw IllegalStateException("Native screen capture is not available on this system")
            CaptureBackend.AUTO -> openNative(providers) ?: robot()
        }
        log.info { "Screen capture: ${source.name}, frame ${source.width}x${source.height}" }
        return source
    }

    private fun openNative(providers: Iterable<ScreenSourceProvider>): ScreenSource? {
        for (provider in providers) {
            try {
                if (provider.isSupported()) return provider.create()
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
