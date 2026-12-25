package com.svet.engine

import com.svet.config.CaptureConfig
import com.svet.source.ScreenSource

/**
 * Связка источника экрана и [AmbilightEngine]. Закрытие генератора закрывает источник.
 *
 * @param source источник кадров экрана
 * @param config конфигурация областей захвата в координатах экрана
 */
class ScreenAmbilightGenerator(
    private val source: ScreenSource,
    config: CaptureConfig
) : FrameGenerator, AutoCloseable {

    private val engine = AmbilightEngine(config, source.width, source.height)

    override val name = "Capture"

    override fun generate(frame: IntArray) {
        engine.process(source.capture(), frame)
    }

    override fun close() {
        source.close()
    }
}
