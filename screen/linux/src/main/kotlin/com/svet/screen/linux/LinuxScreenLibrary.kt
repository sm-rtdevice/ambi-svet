package com.svet.screen.linux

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
 * Вызовы C-библиотеки захвата экрана через FFM.
 *
 * @param lookup символы загруженной библиотеки
 */
internal class LinuxScreenLibrary private constructor(private val lookup: SymbolLookup) {

    private val createHandle = handle("svet_screen_create", FunctionDescriptor.of(ADDRESS))
    private val startHandle = handle(
        "svet_screen_start",
        FunctionDescriptor.of(
            JAVA_INT,
            ADDRESS, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT
        )
    )
    private val cancelHandle = handle("svet_screen_cancel", FunctionDescriptor.ofVoid(ADDRESS))
    private val copyFrameHandle =
        handle("svet_screen_copy_frame", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT))
    private val destroyHandle = handle("svet_screen_destroy", FunctionDescriptor.ofVoid(ADDRESS))

    /**
     * Результат запуска захвата.
     *
     * @param status [OK], [CANCELLED] или другое значение при ошибке
     * @param width ширина кадра
     * @param height высота кадра
     * @param restoreToken новый токен восстановления, пустой, если портал его не выдал
     * @param error текст ошибки
     */
    class StartResult(
        val status: Int,
        val width: Int,
        val height: Int,
        val restoreToken: String,
        val error: String
    )

    /** Создаёт сеанс захвата; освобождается через [destroy]. */
    fun create(): MemorySegment {
        val session = createHandle.invoke() as MemorySegment
        check(session != MemorySegment.NULL) { "Cannot create screen capture session" }
        return session
    }

    /**
     * Запускает захват сеанса, вызывается один раз.
     *
     * @param session сеанс из [create]
     * @param frameWidth желаемая ширина кадра
     * @param frameHeight высота кадра, 0 - по пропорциям экрана
     * @param fps наибольшая частота кадров
     * @param restoreToken токен прошлого запуска или пустая строка
     * @param timeoutMillis наибольшее ожидание ответа портала
     */
    fun start(
        session: MemorySegment,
        frameWidth: Int,
        frameHeight: Int,
        fps: Int,
        restoreToken: String,
        timeoutMillis: Int
    ): StartResult = Arena.ofConfined().use { arena ->
        val size = arena.allocate(JAVA_INT, 2)
        size.setAtIndex(JAVA_INT, 0, frameWidth)
        size.setAtIndex(JAVA_INT, 1, frameHeight)
        val token = arena.allocate(TOKEN_CAPACITY.toLong())
        val error = arena.allocate(ERROR_CAPACITY.toLong())

        val status = startHandle.invoke(
            session, size, fps, arena.allocateFrom(restoreToken), timeoutMillis,
            token, TOKEN_CAPACITY, error, ERROR_CAPACITY
        ) as Int
        StartResult(
            status,
            size.getAtIndex(JAVA_INT, 0),
            size.getAtIndex(JAVA_INT, 1),
            token.getString(0),
            error.getString(0)
        )
    }

    /** Прерывает идущий [start], можно вызывать из другого потока. */
    fun cancel(session: MemorySegment) {
        cancelHandle.invoke(session)
    }

    /**
     * Копирует последний кадр в [target].
     *
     * @param session запущенный сеанс
     * @param target память под пиксели кадра
     * @param capacity размер [target] в пикселях
     * @return 1 - новый кадр, 0 - нового нет, -1 - захват потерян
     */
    fun copyFrame(session: MemorySegment, target: MemorySegment, capacity: Int): Int =
        copyFrameHandle.invoke(session, target, capacity) as Int

    /** Закрывает и освобождает сеанс. */
    fun destroy(session: MemorySegment) {
        destroyHandle.invoke(session)
    }

    private fun handle(name: String, descriptor: FunctionDescriptor): MethodHandle =
        Linker.nativeLinker().downcallHandle(lookup.findOrThrow(name), descriptor)

    /**
     * @property RESOURCE путь библиотеки в ресурсах модуля
     * @property OK захват запущен
     * @property CANCELLED пользователь отказал в доступе
     * @property TOKEN_CAPACITY размер буфера под токен восстановления, байт
     * @property ERROR_CAPACITY размер буфера под текст ошибки, байт
     * @property instance загруженная библиотека, загружается при первом обращении
     */
    companion object {
        const val RESOURCE = "/native/libsvetscreen.so"
        const val OK = 0
        const val CANCELLED = 1
        private const val TOKEN_CAPACITY = 256
        private const val ERROR_CAPACITY = 512

        val instance: LinuxScreenLibrary by lazy { load() }

        // библиотеку из jar можно загрузить только после копирования в файл
        private fun load(): LinuxScreenLibrary {
            val file = Files.createTempFile("svetscreen", ".so")
            file.toFile().deleteOnExit()
            checkNotNull(LinuxScreenLibrary::class.java.getResourceAsStream(RESOURCE)) {
                "Library $RESOURCE not found"
            }.use { Files.copy(it, file, StandardCopyOption.REPLACE_EXISTING) }
            return LinuxScreenLibrary(SymbolLookup.libraryLookup(file, Arena.global()))
        }
    }
}
