package com.svet.frame

import io.github.oshai.kotlinlogging.KotlinLogging
import java.awt.Color
import java.awt.Graphics
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.JFrame

private val log = KotlinLogging.logger {}

/**
 * Окно предпросмотра на весь основной экран, закрывается по ESC.
 *
 * @param panel панель, рисующая кадр
 * @param onClose вызывается после закрытия окна
 */
class CaptureConfigFrame internal constructor(
    private val panel: CaptureConfigPanel,
    onClose: () -> Unit
) : JFrame("Press ESC to exit") {

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        this.isUndecorated = true
        // панель вместо стандартной contentPane, чтобы под ней не рисовался непрозрачный фон
        this.contentPane = panel
        // тень прозрачного окна на macOS оставляет следы нарисованного
        rootPane.putClientProperty("Window.shadow", false)

        // окно на весь основной экран; если ОС сместит его из-за строки меню или панели задач,
        // панель компенсирует смещение при рисовании
        this.bounds = Rectangle(Toolkit.getDefaultToolkit().screenSize)

        this.background = Color(0, 0, 0, 0)
        this.isVisible = true

        addKeyListener(object : KeyAdapter() {
            override fun keyPressed(evt: KeyEvent) {
                if (evt.keyCode == KeyEvent.VK_ESCAPE) {
                    log.info { "close frame" }
                    dispose()
                }
            }
        })

        addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent?) {
                onClose()
            }
        })
    }

    // super.paint не вызывается намеренно: он стирает прозрачное окно прямо на экране (мерцание на macOS),
    // а панель сама заменяет всё содержимое окна готовым кадром
    override fun paint(graphics: Graphics) {
        panel.paint(graphics)
    }

}
