package com.svet.capture

/**
 * Параметры обработки звука. Уровни заданы в dBFS: 0 дБ соответствует сигналу полной шкалы.
 *
 * @property SAMPLE_RATE частота дискретизации, Гц
 * @property FLOOR_DB уровень полосы, при котором светодиод погашен
 * @property CEIL_DB уровень полосы, при котором светодиод горит в полную яркость
 * @property HIGH_TILT_DB_PER_OCTAVE подъём уровня выше 1 кГц: в музыке верхние частоты заметно слабее
 * @property AGC_TARGET_DB целевой уровень автоподстройки громкости
 * @property AGC_MAX_GAIN_DB максимальное усиление
 * @property AGC_MIN_GAIN_DB максимальное ослабление
 * @property AGC_ATTACK скорость реакции на громкий сигнал
 * @property AGC_RELEASE скорость реакции на тихий сигнал
 * @property EMA_ATTACK сглаживание, когда уровень растёт
 * @property EMA_RELEASE сглаживание, когда уровень падает
 * @property GATE_THRESHOLD_DB порог шума
 * @property GATE_RANGE_DB глубина подавления
 * @property GATE_ATTACK скорость включения подавления
 * @property GATE_RELEASE скорость снятия подавления
 */
object FilterConst {
    const val SAMPLE_RATE = 44100.0

    const val FLOOR_DB = -60.0
    const val CEIL_DB = -10.0
    const val HIGH_TILT_DB_PER_OCTAVE = 2.0

    const val AGC_TARGET_DB = -20.0
    const val AGC_MAX_GAIN_DB = 30.0
    const val AGC_MIN_GAIN_DB = -20.0
    const val AGC_ATTACK = 0.2
    const val AGC_RELEASE = 0.01

    const val EMA_ATTACK = 0.6
    const val EMA_RELEASE = 0.2

    const val GATE_THRESHOLD_DB = -55.0
    const val GATE_RANGE_DB = 40.0
    const val GATE_ATTACK = 0.3
    const val GATE_RELEASE = 0.05
}
