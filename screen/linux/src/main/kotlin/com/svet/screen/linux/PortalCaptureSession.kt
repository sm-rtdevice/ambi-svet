package com.svet.screen.linux

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.JAVA_INT

/**
 * Сеанс захвата через XDG Desktop Portal и PipeWire.
 *
 * @param library C-библиотека захвата
 * @param fps наибольшая частота кадров
 * @param tokenStore где хранится токен восстановления доступа
 */
internal class PortalCaptureSession(
    private val library: LinuxScreenLibrary,
    private val fps: Int,
    private val tokenStore: TokenStore
) : CaptureSession {

    private val session = library.create()
    private val arena = Arena.ofShared()
    private var buffer = MemorySegment.NULL
    private var closed = false

    override var width = 0
        private set
    override var height = 0
        private set

    override fun start(frameWidth: Int, frameHeight: Int, timeoutMillis: Int) {
        val result = library.start(session, frameWidth, frameHeight, fps, tokenStore.load(), timeoutMillis)
        // токен одноразовый: сохраняется новый, даже если дальше захват не запустился
        if (result.restoreToken.isNotEmpty()) tokenStore.save(result.restoreToken)
        if (result.status == LinuxScreenLibrary.CANCELLED) throw CaptureCancelledException(result.error)
        check(result.status == LinuxScreenLibrary.OK) { result.error }

        width = result.width
        height = result.height
        buffer = arena.allocate(JAVA_INT, width.toLong() * height)
    }

    override fun grab(target: IntArray): Boolean {
        val status = library.copyFrame(session, buffer, width * height)
        check(status >= 0) { "Screen capture stream stopped" }
        if (status > 0) {
            MemorySegment.copy(buffer, JAVA_INT, 0L, target, 0, width * height)
        }
        return status > 0
    }

    override fun cancel() {
        library.cancel(session)
    }

    override fun close() {
        if (closed) return
        closed = true
        library.destroy(session)
        arena.close()
    }
}
