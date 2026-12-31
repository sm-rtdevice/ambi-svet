package com.svet.config

import com.fasterxml.jackson.annotation.JsonIgnore
import com.svet.enums.OutputDirection

/**
 * Светодиодная лента, секция `strip`. Стороны - физические стороны экрана, вид спереди.
 *
 * @param topCount количество светодиодов сверху
 * @param leftCount количество светодиодов слева
 * @param rightCount количество светодиодов справа
 * @param bottomCountL количество светодиодов снизу слева
 * @param bottomCountR количество светодиодов снизу справа
 * @param outputDirection направление ленты от нижнего центра
 */
data class StripConfig(
    val topCount: Int = 32,
    val leftCount: Int = 18,
    val rightCount: Int = 18,
    val bottomCountL: Int = 13,
    val bottomCountR: Int = 13,
    val outputDirection: OutputDirection = OutputDirection.CLOCKWISE
) {

    /** Общее количество светодиодов. */
    @get:JsonIgnore
    val ledsCount: Int
        get() = topCount + leftCount + rightCount + bottomCountL + bottomCountR
}
