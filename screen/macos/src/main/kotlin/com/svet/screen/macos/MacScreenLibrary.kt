package com.svet.screen.macos

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandle
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Вызовы Swift-библиотеки захвата экрана через FFM.
 *
 * @param lookup символы загруженной библиотеки
 */
internal class MacScreenLibrary private constructor(private val lookup: SymbolLookup) {

    private val startHandle = handle(
        "svet_screen_start",
        FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, JAVA_INT)
    )
    private val copyFrameHandle = handle("svet_screen_copy_frame", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT))
    private val stopHandle = handle("svet_screen_stop", FunctionDescriptor.ofVoid())

    /**
     * Запускает захват.
     *
     * @param frameWidth желаемая ширина кадра
     * @param fps наибольшая частота кадров
     * @return ширина и высота кадра
     * @throws IllegalStateException захват не запустился
     */
    fun start(frameWidth: Int, fps: Int): Pair<Int, Int> = Arena.ofConfined().use { arena ->
        val width = arena.allocate(JAVA_INT)
        val height = arena.allocate(JAVA_INT)
        val error = arena.allocate(ERROR_CAPACITY.toLong())

        val status = startHandle.invoke(frameWidth, fps, width, height, error, ERROR_CAPACITY) as Int
        check(status == 0) { error.getString(0) }
        width.get(JAVA_INT, 0) to height.get(JAVA_INT, 0)
    }

    /**
     * Копирует последний кадр в [target].
     *
     * @param target память под пиксели кадра
     * @param capacity размер [target] в пикселях
     * @return 1 - новый кадр, 0 - нового нет, -1 - захват остановлен
     */
    fun copyFrame(target: MemorySegment, capacity: Int): Int = copyFrameHandle.invoke(target, capacity) as Int

    /** Останавливает захват. */
    fun stop() {
        stopHandle.invoke()
    }

    private fun handle(name: String, descriptor: FunctionDescriptor): MethodHandle =
        Linker.nativeLinker().downcallHandle(lookup.findOrThrow(name), descriptor)

    /**
     * @property RESOURCE путь библиотеки в ресурсах модуля
     * @property ERROR_CAPACITY размер буфера под текст ошибки, байт
     * @property instance загруженная библиотека, загружается при первом обращении
     */
    companion object {
        const val RESOURCE = "/native/libsvetscreen.dylib"
        private const val ERROR_CAPACITY = 512

        val instance: MacScreenLibrary by lazy { load() }

        // библиотеку из jar можно загрузить только после копирования в файл
        private fun load(): MacScreenLibrary {
            val file = Files.createTempFile("svetscreen", ".dylib")
            file.toFile().deleteOnExit()
            checkNotNull(MacScreenLibrary::class.java.getResourceAsStream(RESOURCE)) {
                "Library $RESOURCE not found"
            }.use { Files.copy(it, file, StandardCopyOption.REPLACE_EXISTING) }
            return MacScreenLibrary(SymbolLookup.libraryLookup(file, Arena.global()))
        }
    }
}
