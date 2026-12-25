package com.svet.screen.windows

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandle

/**
 * Ошибка вызова DXGI или Direct3D.
 *
 * @param operation название вызова
 * @param result код HRESULT
 */
internal class DxgiException(operation: String, val result: Int) :
    RuntimeException("$operation failed: 0x%08X".format(result))

/**
 * Указатель на COM-объект. Методы вызываются по номеру в таблице виртуальных функций.
 *
 * @param pointer адрес объекта
 */
internal class ComObject(val pointer: MemorySegment) : AutoCloseable {

    private val table = pointer.reinterpret(ADDRESS.byteSize()).get(ADDRESS, 0)
        .reinterpret(TABLE_LIMIT * ADDRESS.byteSize())

    /**
     * @param index номер метода в таблице
     * @return адрес метода; первым параметром ему передаётся [pointer]
     */
    fun method(index: Int): MemorySegment = table.getAtIndex(ADDRESS, index.toLong())

    /**
     * Запрашивает другой интерфейс объекта.
     *
     * @param iid идентификатор интерфейса
     * @param result память под адрес нового объекта
     * @return новый объект, его нужно закрыть отдельно
     */
    fun query(iid: MemorySegment, result: MemorySegment): ComObject {
        check("QueryInterface", Com.queryInterface.invokeExact(method(QUERY_INTERFACE), pointer, iid, result) as Int)
        return ComObject(result.get(ADDRESS, 0))
    }

    /** Уменьшает счётчик ссылок объекта. */
    override fun close() {
        Com.release.invokeExact(method(RELEASE), pointer) as Int
    }

    private companion object {
        const val QUERY_INTERFACE = 0
        const val RELEASE = 2

        // с запасом больше самой длинной используемой таблицы (ID3D11DeviceContext)
        const val TABLE_LIMIT = 128L
    }
}

/**
 * Дескрипторы FFM для используемых сигнатур COM-методов. Первый параметр каждого - адрес метода, второй - адрес объекта.
 *
 * @property queryInterface `HRESULT (this, REFIID, void**)`
 * @property release `ULONG (this)`
 * @property getByIndex `HRESULT (this, UINT, T**)`
 * @property getStruct `void (this, T*)`
 * @property getDesc `HRESULT (this, T*)`
 * @property noArguments `HRESULT (this)`
 * @property duplicateOutput `HRESULT (this, IUnknown*, IDXGIOutputDuplication**)`
 * @property acquireNextFrame `HRESULT (this, UINT, DXGI_OUTDUPL_FRAME_INFO*, IDXGIResource**)`
 * @property createTexture `HRESULT (this, const desc*, const data*, ID3D11Texture2D**)`
 * @property createView `HRESULT (this, ID3D11Resource*, const desc*, view**)`
 * @property copyRegion `void (this, dst, UINT, UINT, UINT, UINT, src, UINT, const D3D11_BOX*)`
 * @property useObject `void (this, T*)`
 * @property map `HRESULT (this, ID3D11Resource*, UINT, D3D11_MAP, UINT, D3D11_MAPPED_SUBRESOURCE*)`
 * @property unmap `void (this, ID3D11Resource*, UINT)`
 */
internal object Com {

    val queryInterface = method(JAVA_INT, ADDRESS, ADDRESS)
    val release = method(JAVA_INT)
    val getByIndex = method(JAVA_INT, JAVA_INT, ADDRESS)
    val getStruct = method(null, ADDRESS)
    val getDesc = method(JAVA_INT, ADDRESS)
    val noArguments = method(JAVA_INT)
    val duplicateOutput = method(JAVA_INT, ADDRESS, ADDRESS)
    val acquireNextFrame = method(JAVA_INT, JAVA_INT, ADDRESS, ADDRESS)
    val createTexture = method(JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    val createView = method(JAVA_INT, ADDRESS, ADDRESS, ADDRESS)
    val copyRegion = method(null, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS)
    val useObject = method(null, ADDRESS)
    val map = method(JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS)
    val unmap = method(null, ADDRESS, JAVA_INT)

    /**
     * @param text идентификатор вида `770aae78-f26f-4dba-a829-253c83d1b387`
     * @return структура GUID в памяти [arena]
     */
    fun guid(text: String, arena: Arena): MemorySegment {
        val hex = text.replace("-", "")
        require(hex.length == 32) { "Invalid GUID: $text" }
        val result = arena.allocate(16, 4)
        result.set(JAVA_INT, 0, hex.substring(0, 8).toLong(16).toInt())
        // Data2 и Data3 лежат в порядке little-endian: младшим идёт Data2
        result.set(JAVA_INT, 4, (hex.substring(12, 16) + hex.substring(8, 12)).toLong(16).toInt())
        // Data4 - байты по порядку
        result.set(JAVA_LONG, 8, java.lang.Long.reverseBytes(java.lang.Long.parseUnsignedLong(hex.substring(16), 16)))
        return result
    }

    private fun method(result: ValueLayout?, vararg arguments: ValueLayout): MethodHandle {
        val layouts = arrayOf<ValueLayout>(ADDRESS, *arguments)
        val descriptor = if (result == null) {
            FunctionDescriptor.ofVoid(*layouts)
        } else {
            FunctionDescriptor.of(result, *layouts)
        }
        return Linker.nativeLinker().downcallHandle(descriptor)
    }
}

/**
 * @throws DxgiException [result] означает ошибку
 */
internal fun check(operation: String, result: Int) {
    if (result < 0) throw DxgiException(operation, result)
}
