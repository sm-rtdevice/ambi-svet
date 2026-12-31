package com.svet.screen.linux

import com.svet.config.StateStore
import com.svet.source.ScreenSource
import com.svet.source.ScreenSourceProvider

/**
 * Поставщик захвата через XDG Desktop Portal и PipeWire, находится через [java.util.ServiceLoader].
 */
class LinuxScreenSourceProvider : ScreenSourceProvider {

    override val name = "PipeWire"

    // библиотека собирается только на Linux, портал нужен в графическом сеансе
    override fun isSupported(): Boolean =
        System.getProperty("os.name") == "Linux" &&
            System.getenv("XDG_SESSION_TYPE") == "wayland" &&
            javaClass.getResource(LinuxScreenLibrary.RESOURCE) != null

    override fun create(frameWidth: Int, fps: Int): ScreenSource {
        val library = LinuxScreenLibrary.instance
        val tokenStore = TokenStore(StateStore::screenCastToken, StateStore::screenCastToken)
        return LinuxScreenSource({ PortalCaptureSession(library, fps, tokenStore) }, frameWidth)
    }
}
