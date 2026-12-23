package com.svet.engine

import com.svet.config.CaptureConfig
import com.svet.source.ScreenCapturer

/**
 * Связка источника экрана и [AmbilightEngine].
 *
 * @param capturer источник кадров экрана
 * @param config конфигурация областей захвата
 */
class ScreenAmbilightGenerator(
    private val capturer: ScreenCapturer,
    config: CaptureConfig
) : FrameGenerator {

    private val engine = AmbilightEngine(config)

    init {
        require(capturer.width == config.width && capturer.height == config.height) {
            "Screen size ${capturer.width}x${capturer.height} differs from config ${config.width}x${config.height}"
        }
    }

    override val name = "Capture"

    override fun generate(frame: IntArray) {
        engine.process(capturer.capture(), frame)
    }
}
