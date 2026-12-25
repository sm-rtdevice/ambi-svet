package com.svet.screen.windows

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG

/**
 * Сеанс DXGI Desktop Duplication основного экрана.
 *
 * Изображение уменьшается видеокартой через mip-уровни и только после этого копируется в обычную память.
 * Обратных вызовов нет: кадр забирается при вызове [grab]. Все вызовы должны идти не более чем из одного
 * потока одновременно. При создании ждёт первый кадр.
 *
 * @param library системные библиотеки
 * @param frameWidth желаемая ширина кадра
 * @param firstFrameTimeout наибольшее ожидание первого кадра, мс
 * @throws DxgiException захват не запустился
 * @throws IllegalStateException экран не найден или не пришёл ни один кадр
 */
internal class DesktopDuplication(
    private val library: DxgiLibrary,
    private val frameWidth: Int,
    firstFrameTimeout: Int
) : DesktopSession {

    // всё в arena и все COM-объекты освобождаются в close
    private val arena = Arena.ofShared()
    private val objects = ArrayList<ComObject>()

    private val result = arena.allocate(ADDRESS)
    private val frameInfo = arena.allocate(FRAME_INFO_SIZE, 8)
    private val textureDesc = arena.allocate(TEXTURE_DESC_SIZE, 4)
    private val mapped = arena.allocate(MAPPED_SIZE, 8)
    private val textureIid = Com.guid(IID_TEXTURE_2D, arena)

    private lateinit var device: ComObject
    private lateinit var context: ComObject
    private lateinit var duplication: ComObject

    private var rotation = 0
    private var sourceWidth = 0
    private var sourceHeight = 0
    private var mipLevel = 0
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var surface = IntArray(0)

    private var mipTexture: ComObject? = null
    private var mipView: ComObject? = null
    private lateinit var stagingTexture: ComObject

    // первый кадр уже лежит в stagingTexture и ждёт первого grab
    private var pending = false

    override var width = 0
        private set
    override var height = 0
        private set

    init {
        try {
            open()
            awaitFirstFrame(firstFrameTimeout)
        } catch (ex: Throwable) {
            close()
            throw ex
        }
    }

    override fun grab(target: IntArray, targetWidth: Int, targetHeight: Int): Boolean {
        if (pending) {
            pending = false
        } else if (!acquire(0, requirePresent = true)) {
            return false
        }
        read()
        FrameSampler.sample(surface, surfaceWidth, surfaceHeight, rotation, target, targetWidth, targetHeight)
        return true
    }

    override fun close() {
        // в обратном порядке создания
        for (i in objects.indices.reversed()) {
            objects[i].close()
        }
        objects.clear()
        if (arena.scope().isAlive) arena.close()
    }

    // выбор основного экрана, создание устройства на его видеоадаптере и начало дублирования
    private fun open() {
        check("CreateDXGIFactory1", library.createFactory(Com.guid(IID_FACTORY_1, arena), result))
        val factory = keep(ComObject(result.get(ADDRESS, 0)))
        val (adapter, output) = primaryOutput(factory)

        val contextResult = arena.allocate(ADDRESS)
        check("D3D11CreateDevice", library.createDevice(adapter.pointer, result, contextResult))
        device = keep(ComObject(result.get(ADDRESS, 0)))
        context = keep(ComObject(contextResult.get(ADDRESS, 0)))

        val output1 = keep(output.query(Com.guid(IID_OUTPUT_1, arena), result))
        check(
            "DuplicateOutput",
            Com.duplicateOutput.invokeExact(
                output1.method(DUPLICATE_OUTPUT), output1.pointer, device.pointer, result
            ) as Int
        )
        duplication = keep(ComObject(result.get(ADDRESS, 0)))

        val desc = arena.allocate(DUPLICATION_DESC_SIZE, 4)
        Com.getStruct.invokeExact(duplication.method(DUPLICATION_GET_DESC), duplication.pointer, desc)
        rotation = desc.get(JAVA_INT, DUPLICATION_DESC_ROTATION)
    }

    // монитор 0: основной, его левый верхний угол в начале координат рабочего стола
    private fun primaryOutput(factory: ComObject): Pair<ComObject, ComObject> {
        val desc = arena.allocate(OUTPUT_DESC_SIZE, 8)
        var fallback: Pair<ComObject, ComObject>? = null

        var adapterIndex = 0
        while (true) {
            val adapter = item(factory, ENUM_ADAPTERS_1, adapterIndex++) ?: break
            var outputIndex = 0
            while (true) {
                val output = item(adapter, ENUM_OUTPUTS, outputIndex++) ?: break
                check("GetDesc", Com.getDesc.invokeExact(output.method(OUTPUT_GET_DESC), output.pointer, desc) as Int)
                if (desc.get(JAVA_INT, OUTPUT_DESC_ATTACHED) == 0) continue
                val primary = desc.get(JAVA_INT, OUTPUT_DESC_LEFT) == 0 && desc.get(JAVA_INT, OUTPUT_DESC_TOP) == 0
                if (primary) return adapter to output
                if (fallback == null) fallback = adapter to output
            }
        }
        return checkNotNull(fallback) { "No display found" }
    }

    // элемент перечисления адаптеров или экранов, null после последнего
    private fun item(owner: ComObject, method: Int, index: Int): ComObject? {
        val status = Com.getByIndex.invokeExact(owner.method(method), owner.pointer, index, result) as Int
        if (status == ERROR_NOT_FOUND) return null
        check("Enumeration", status)
        return keep(ComObject(result.get(ADDRESS, 0)))
    }

    private fun awaitFirstFrame(timeout: Int) {
        val deadline = System.nanoTime() + timeout * NANOS_PER_MILLI
        while (System.nanoTime() < deadline) {
            if (acquire(FIRST_FRAME_WAIT, requirePresent = true)) {
                pending = true
                return
            }
        }
        // на неподвижном экране может прийти только кадр без отметки времени показа
        pending = acquire(FIRST_FRAME_WAIT, requirePresent = false)
        check(pending) { "No frames received from the screen" }
    }

    /**
     * Забирает очередной кадр и оставляет его уменьшенную копию в stagingTexture.
     *
     * @param requirePresent пропускать обновления, в которых менялся только курсор
     */
    private fun acquire(timeout: Int, requirePresent: Boolean): Boolean {
        val status = Com.acquireNextFrame.invokeExact(
            duplication.method(ACQUIRE_NEXT_FRAME), duplication.pointer, timeout, frameInfo, result
        ) as Int
        if (status == ERROR_WAIT_TIMEOUT) return false
        check("AcquireNextFrame", status)

        val resource = ComObject(result.get(ADDRESS, 0))
        try {
            if (requirePresent && frameInfo.get(JAVA_LONG, FRAME_INFO_PRESENT_TIME) == 0L) return false
            resource.query(textureIid, result).use { texture ->
                prepareTextures(texture)
                // пока кадр не отпущен, копируется только в память видеокарты
                copy(mipTexture ?: stagingTexture, texture, 0)
            }
        } finally {
            resource.close()
            check(
                "ReleaseFrame",
                Com.noArguments.invokeExact(duplication.method(RELEASE_FRAME), duplication.pointer) as Int
            )
        }

        mipTexture?.let { mips ->
            Com.useObject.invokeExact(context.method(GENERATE_MIPS), context.pointer, mipView!!.pointer)
            copy(stagingTexture, mips, mipLevel)
        }
        return true
    }

    // текстуры создаются по первому кадру: только его размер не зависит от поворота и масштаба экрана
    private fun prepareTextures(texture: ComObject) {
        Com.getStruct.invokeExact(texture.method(TEXTURE_GET_DESC), texture.pointer, textureDesc)
        val textureWidth = textureDesc.get(JAVA_INT, TEXTURE_DESC_WIDTH)
        val textureHeight = textureDesc.get(JAVA_INT, TEXTURE_DESC_HEIGHT)
        if (sourceWidth != 0) {
            check(textureWidth == sourceWidth && textureHeight == sourceHeight) { "Screen size changed" }
            return
        }

        val swapped = FrameSampler.swapsSides(rotation)
        mipLevel = FrameSampler.mipLevel(if (swapped) textureHeight else textureWidth, frameWidth)
        surfaceWidth = maxOf(1, textureWidth shr mipLevel)
        surfaceHeight = maxOf(1, textureHeight shr mipLevel)
        surface = IntArray(surfaceWidth * surfaceHeight)
        width = if (swapped) surfaceHeight else surfaceWidth
        height = if (swapped) surfaceWidth else surfaceHeight

        if (mipLevel > 0) {
            val mips = createTexture(
                textureWidth, textureHeight, mipLevel + 1, USAGE_DEFAULT,
                BIND_SHADER_RESOURCE or BIND_RENDER_TARGET, 0, MISC_GENERATE_MIPS
            )
            mipTexture = mips
            check(
                "CreateShaderResourceView",
                Com.createView.invokeExact(
                    device.method(CREATE_SHADER_RESOURCE_VIEW), device.pointer,
                    mips.pointer, MemorySegment.NULL, result
                ) as Int
            )
            mipView = keep(ComObject(result.get(ADDRESS, 0)))
        }
        stagingTexture = createTexture(surfaceWidth, surfaceHeight, 1, USAGE_STAGING, 0, CPU_ACCESS_READ, 0)

        // размер запоминается последним: при ошибке выше сеанс всё равно закрывается
        sourceWidth = textureWidth
        sourceHeight = textureHeight
    }

    private fun createTexture(
        textureWidth: Int,
        textureHeight: Int,
        mipLevels: Int,
        usage: Int,
        bindFlags: Int,
        cpuAccess: Int,
        miscFlags: Int
    ): ComObject {
        // порядок полей D3D11_TEXTURE2D_DESC
        MemorySegment.copy(
            intArrayOf(
                textureWidth, textureHeight, mipLevels, 1, FORMAT_B8G8R8A8_UNORM, 1, 0,
                usage, bindFlags, cpuAccess, miscFlags
            ), 0, textureDesc, JAVA_INT, 0, TEXTURE_DESC_FIELDS
        )
        check(
            "CreateTexture2D",
            Com.createTexture.invokeExact(
                device.method(CREATE_TEXTURE_2D), device.pointer, textureDesc, MemorySegment.NULL, result
            ) as Int
        )
        return keep(ComObject(result.get(ADDRESS, 0)))
    }

    // копирует указанный mip-уровень source в нулевой уровень target
    private fun copy(target: ComObject, source: ComObject, sourceLevel: Int) {
        Com.copyRegion.invokeExact(
            context.method(COPY_SUBRESOURCE_REGION), context.pointer,
            target.pointer, 0, 0, 0, 0, source.pointer, sourceLevel, MemorySegment.NULL
        )
    }

    // BGRA в памяти читается как Int 0xAARRGGBB: тот же 0xRRGGBB, что ждёт AmbilightEngine
    private fun read() {
        check(
            "Map",
            Com.map.invokeExact(
                context.method(MAP), context.pointer, stagingTexture.pointer, 0, MAP_READ, 0, mapped
            ) as Int
        )
        try {
            val rowPitch = mapped.get(JAVA_INT, MAPPED_ROW_PITCH).toLong()
            val data = mapped.get(ADDRESS, 0).reinterpret(rowPitch * surfaceHeight)
            // строки выровнены, поэтому копируются по одной
            for (row in 0 until surfaceHeight) {
                MemorySegment.copy(data, JAVA_INT, row * rowPitch, surface, row * surfaceWidth, surfaceWidth)
            }
        } finally {
            Com.unmap.invokeExact(context.method(UNMAP), context.pointer, stagingTexture.pointer, 0)
        }
    }

    private fun keep(value: ComObject): ComObject {
        objects.add(value)
        return value
    }

    private companion object {
        const val IID_FACTORY_1 = "770aae78-f26f-4dba-a829-253c83d1b387"
        const val IID_OUTPUT_1 = "00cddea8-939b-4b83-a340-a685226666cc"
        const val IID_TEXTURE_2D = "6f15aaf2-d208-4e89-9ab4-489535d34f9c"

        // номера методов в таблицах виртуальных функций
        const val ENUM_OUTPUTS = 7
        const val OUTPUT_GET_DESC = 7
        const val DUPLICATION_GET_DESC = 7
        const val ACQUIRE_NEXT_FRAME = 8
        const val ENUM_ADAPTERS_1 = 12
        const val RELEASE_FRAME = 14
        const val DUPLICATE_OUTPUT = 22
        const val CREATE_TEXTURE_2D = 5
        const val CREATE_SHADER_RESOURCE_VIEW = 7
        const val TEXTURE_GET_DESC = 10
        const val MAP = 14
        const val UNMAP = 15
        const val COPY_SUBRESOURCE_REGION = 46
        const val GENERATE_MIPS = 54

        // размеры структур и смещения полей, байт
        const val OUTPUT_DESC_SIZE = 96L
        const val OUTPUT_DESC_LEFT = 64L
        const val OUTPUT_DESC_TOP = 68L
        const val OUTPUT_DESC_ATTACHED = 80L
        const val DUPLICATION_DESC_SIZE = 36L
        const val DUPLICATION_DESC_ROTATION = 28L
        const val FRAME_INFO_SIZE = 48L
        const val FRAME_INFO_PRESENT_TIME = 0L
        const val TEXTURE_DESC_SIZE = 44L
        const val TEXTURE_DESC_FIELDS = 11
        const val TEXTURE_DESC_WIDTH = 0L
        const val TEXTURE_DESC_HEIGHT = 4L
        const val MAPPED_SIZE = 16L
        const val MAPPED_ROW_PITCH = 8L

        const val FORMAT_B8G8R8A8_UNORM = 87
        const val USAGE_DEFAULT = 0
        const val USAGE_STAGING = 3
        const val BIND_SHADER_RESOURCE = 0x8
        const val BIND_RENDER_TARGET = 0x20
        const val CPU_ACCESS_READ = 0x20000
        const val MISC_GENERATE_MIPS = 0x1
        const val MAP_READ = 1

        const val ERROR_NOT_FOUND = 0x887A0002.toInt()
        const val ERROR_WAIT_TIMEOUT = 0x887A0027.toInt()

        const val FIRST_FRAME_WAIT = 100
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
