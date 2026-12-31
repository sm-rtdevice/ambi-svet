package com.svet.engine

import com.svet.layout.CaptureLayout
import com.svet.source.ScreenSource

/**
 * Связка источника экрана и [AmbilightEngine]. Закрытие генератора закрывает источник.
 *
 * @param source источник кадров экрана
 * @param layout области захвата в координатах экрана
 */
class ScreenAmbilightGenerator(
    private val source: ScreenSource,
    layout: CaptureLayout
) : FrameGenerator, AutoCloseable {

    private val engine = AmbilightEngine(layout, source.width, source.height)

    override val name = "Capture"

    override fun generate(frame: IntArray) {
        engine.process(source.capture(), frame)
    }

    override fun close() {
        source.close()
    }
}
