package com.svet.pipeline

import java.util.concurrent.atomic.AtomicInteger

/**
 * Тройной буфер "последнее значение" для одного писателя и одного читателя.
 *
 * Писатель и читатель не блокируют друг друга и не создают объектов; непрочитанные кадры пропускаются.
 *
 * @param size количество светодиодов
 */
class FrameBuffer(size: Int) {

    private val buffers = Array(3) { IntArray(size) }
    private val middle = AtomicInteger(1)
    private var back = 0
    private var front = 2
    private var hasFrame = false

    /**
     * @return массив, который писатель заполняет перед вызовом [publish]
     */
    fun backBuffer(): IntArray = buffers[back]

    /** Делает заполненный [backBuffer] последним готовым кадром. */
    fun publish() {
        back = middle.getAndSet(back or FRESH) and INDEX_MASK
    }

    /**
     * @return последний опубликованный кадр или null, если ещё ничего не опубликовано;
     * массив принадлежит читателю до следующего вызова
     */
    fun latest(): IntArray? {
        if (middle.get() and FRESH != 0) {
            front = middle.getAndSet(front) and INDEX_MASK
            hasFrame = true
        }
        return if (hasFrame) buffers[front] else null
    }

    private companion object {
        const val FRESH = 4
        const val INDEX_MASK = 3
    }
}
