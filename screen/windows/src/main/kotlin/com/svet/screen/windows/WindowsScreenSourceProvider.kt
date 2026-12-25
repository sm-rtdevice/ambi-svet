package com.svet.screen.windows

import com.svet.source.ScreenSource
import com.svet.source.ScreenSourceProvider

/**
 * Поставщик захвата через DXGI Desktop Duplication, находится через [java.util.ServiceLoader].
 */
class WindowsScreenSourceProvider : ScreenSourceProvider {

    override val name = "DXGI Desktop Duplication"

    // смещения структур рассчитаны на 64-битную JVM
    override fun isSupported(): Boolean =
        System.getProperty("os.name").startsWith("Windows") &&
            System.getProperty("os.arch") in architectures

    // кадр забирается опросом, поэтому частоту задаёт вызывающий и fps не нужен
    override fun create(frameWidth: Int, fps: Int): ScreenSource {
        val library = DxgiLibrary.instance
        return WindowsScreenSource({ timeout -> DesktopDuplication(library, frameWidth, timeout) })
    }

    private companion object {
        val architectures = setOf("amd64", "aarch64")
    }
}
