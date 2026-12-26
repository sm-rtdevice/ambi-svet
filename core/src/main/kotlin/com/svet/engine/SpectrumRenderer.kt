package com.svet.engine

/**
 * Раскладка уровней спектра по кадру.
 */
fun interface SpectrumRenderer {

    /**
     * @param levels уровни полос 0..1 от низких частот к высоким
     * @param frame кадр, заполняется целиком цветами 0xRRGGBB
     */
    fun render(levels: FloatArray, frame: IntArray)
}
