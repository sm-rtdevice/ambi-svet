package com.svet.screen.windows

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandle

/**
 * Функции системных библиотек dxgi.dll и d3d11.dll. Остальное вызывается через COM-объекты.
 *
 * @param dxgi символы dxgi.dll
 * @param d3d11 символы d3d11.dll
 */
internal class DxgiLibrary(dxgi: SymbolLookup, d3d11: SymbolLookup) {

    private val createFactoryHandle: MethodHandle = Linker.nativeLinker().downcallHandle(
        dxgi.findOrThrow("CreateDXGIFactory1"),
        FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS)
    )

    private val createDeviceHandle: MethodHandle = Linker.nativeLinker().downcallHandle(
        d3d11.findOrThrow("D3D11CreateDevice"),
        FunctionDescriptor.of(
            JAVA_INT,
            ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, ADDRESS
        )
    )

    /**
     * @param iid идентификатор IDXGIFactory1
     * @param result получает адрес фабрики
     * @return HRESULT
     */
    fun createFactory(iid: MemorySegment, result: MemorySegment): Int =
        createFactoryHandle.invokeExact(iid, result) as Int

    /**
     * Создаёт устройство Direct3D 11 на заданном видеоадаптере.
     *
     * @param adapter адрес IDXGIAdapter1
     * @param device получает адрес ID3D11Device
     * @param context получает адрес ID3D11DeviceContext
     * @return HRESULT
     */
    fun createDevice(adapter: MemorySegment, device: MemorySegment, context: MemorySegment): Int =
        createDeviceHandle.invokeExact(
            adapter, DRIVER_TYPE_UNKNOWN, MemorySegment.NULL, NO_FLAGS, MemorySegment.NULL, 0,
            SDK_VERSION, device, MemorySegment.NULL, context
        ) as Int

    /**
     * @property DRIVER_TYPE_UNKNOWN обязателен, когда адаптер задан явно
     * @property NO_FLAGS флаги создания устройства не нужны
     * @property SDK_VERSION D3D11_SDK_VERSION
     * @property instance системные библиотеки, загружаются при первом обращении
     */
    companion object {
        private const val DRIVER_TYPE_UNKNOWN = 0
        private const val NO_FLAGS = 0
        private const val SDK_VERSION = 7

        val instance: DxgiLibrary by lazy {
            DxgiLibrary(
                SymbolLookup.libraryLookup("dxgi.dll", Arena.global()),
                SymbolLookup.libraryLookup("d3d11.dll", Arena.global())
            )
        }
    }
}
