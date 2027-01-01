package com.svet.config

import com.svet.audio.FilterConst

/**
 * Обработка звука, секция `audio`. Уровни заданы в dBFS: 0 дБ соответствует сигналу полной шкалы.
 *
 * @param sensitivityDb дополнительный подъём уровней полос, дБ: больше - чувствительнее
 * @param floorDb уровень полосы, при котором светодиод погашен; ниже [ceilDb]
 * @param ceilDb уровень полосы, при котором светодиод горит в полную яркость
 * @param gateThresholdDb порог шума: сигнал тише подавляется и не усиливается автоподстройкой
 */
data class AudioConfig(
    val sensitivityDb: Double = 0.0,
    val floorDb: Double = FilterConst.FLOOR_DB,
    val ceilDb: Double = FilterConst.CEIL_DB,
    val gateThresholdDb: Double = FilterConst.GATE_THRESHOLD_DB
)
