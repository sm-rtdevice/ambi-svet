package com.svet.frame

import io.github.oshai.kotlinlogging.KotlinLogging
import java.awt.Color
import java.awt.Graphics
import java.awt.Rectangle
import java.awt.Window
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.JDialog
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.RootPaneContainer

private val log = KotlinLogging.logger {}

private const val TITLE = "Press ESC to exit"

/**
 * Окна предпросмотра звуковых режимов: по окну на каждую заданную область. В режиме music это узкие полосы
 * светодиодов (центр экрана свободен), в режиме equalizer одно окно на всю свободную область.
 *
 * Первое окно главное, остальные принадлежат ему. ESC в любом из них закрывает все.
 *
 * @param strips области окон в экранных координатах
 * @param panels панели, рисующие кадр, по одной на область
 * @param alwaysOnTop true - держать окна поверх всех остальных
 * @param onClose вызывается после закрытия главного окна
 */
class MusicPreviewWindows(
    strips: List<Rectangle>,
    panels: List<JPanel>,
    alwaysOnTop: Boolean,
    onClose: () -> Unit
) {

    init {
        require(strips.isNotEmpty() && strips.size == panels.size) {
            "Strips count ${strips.size} differs from panels count ${panels.size}"
        }

        val owner = StripFrame(panels.first())
        val windows: List<Window> = listOf(owner) + panels.drop(1).map { StripDialog(owner, it) }

        owner.addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent?) {
                onClose()
            }
        })

        val escListener = object : KeyAdapter() {
            override fun keyPressed(evt: KeyEvent) {
                if (evt.keyCode == KeyEvent.VK_ESCAPE) {
                    log.info { "close frame" }
                    // вместе с главным окном закрываются принадлежащие ему
                    owner.dispose()
                }
            }
        }

        windows.forEachIndexed { i, window ->
            window.bounds = strips[i]
            window.background = Color(0, 0, 0, 0)
            window.isAlwaysOnTop = alwaysOnTop
            // тень прозрачного окна на macOS оставляет следы нарисованного
            (window as RootPaneContainer).rootPane.putClientProperty("Window.shadow", false)
            window.addKeyListener(escListener)
            window.isVisible = true
        }
    }

    // super.paint в окнах не вызывается по той же причине, что и в CaptureConfigFrame
    private class StripFrame(private val panel: JPanel) : JFrame(TITLE) {

        init {
            defaultCloseOperation = EXIT_ON_CLOSE
            isUndecorated = true
            contentPane = panel
        }

        override fun paint(graphics: Graphics) {
            panel.paint(graphics)
        }
    }

    private class StripDialog(owner: JFrame, private val panel: JPanel) : JDialog(owner, TITLE) {

        init {
            // системная команда закрытия окна (Alt+F4, Cmd+W) закрывает весь предпросмотр
            defaultCloseOperation = DO_NOTHING_ON_CLOSE
            addWindowListener(object : WindowAdapter() {
                override fun windowClosing(e: WindowEvent?) {
                    owner.dispose()
                }
            })
            isUndecorated = true
            contentPane = panel
        }

        override fun paint(graphics: Graphics) {
            panel.paint(graphics)
        }
    }

}
