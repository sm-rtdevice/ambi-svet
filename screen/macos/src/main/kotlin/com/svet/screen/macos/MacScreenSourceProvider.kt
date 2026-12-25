package com.svet.screen.macos

import com.svet.source.ScreenSource
import com.svet.source.ScreenSourceProvider

/**
 * Поставщик захвата через ScreenCaptureKit, находится через [java.util.ServiceLoader].
 */
class MacScreenSourceProvider : ScreenSourceProvider {

    override val name = "ScreenCaptureKit"

    // библиотека собирается только на macOS и только под Apple Silicon
    override fun isSupported(): Boolean =
        System.getProperty("os.name").startsWith("Mac") &&
            System.getProperty("os.arch") == "aarch64" &&
            javaClass.getResource(MacScreenLibrary.RESOURCE) != null

    override fun create(frameWidth: Int, fps: Int): ScreenSource =
        MacScreenSource(MacScreenLibrary.instance, frameWidth, fps)
}
