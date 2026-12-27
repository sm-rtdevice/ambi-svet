package com.svet.screen.macos

import com.svet.source.ScreenSource
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.JAVA_INT

/**
 * Захват основного экрана через ScreenCaptureKit. Поток захвата запускается при создании.
 *
 * Если экран не менялся, [capture] возвращает прежний кадр.
 *
 * @param library Swift-библиотека захвата
 * @param frameWidth желаемая ширина кадра
 * @param fps наибольшая частота кадров
 */
internal class MacScreenSource(
    private val library: MacScreenLibrary,
    frameWidth: Int,
    fps: Int
) : ScreenSource {

    private val size = library.start(frameWidth, fps)

    override val name = "ScreenCaptureKit"
    override val width: Int = size.first
    override val height: Int = size.second

    override var frameNumber = 0L
        private set

    private val pixels = IntArray(width * height)
    private val arena = Arena.ofShared()
    private val buffer = arena.allocate(JAVA_INT, pixels.size.toLong())
    private val lock = Any()
    private var closed = false

    override fun capture(): IntArray = synchronized(lock) {
        check(!closed) { "Screen capture is closed" }
        val status = library.copyFrame(buffer, pixels.size)
        check(status >= 0) { "Screen capture stream stopped" }
        if (status > 0) {
            MemorySegment.copy(buffer, JAVA_INT, 0L, pixels, 0, pixels.size)
            frameNumber++
        }
        pixels
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            library.stop()
            arena.close()
        }
    }
}
