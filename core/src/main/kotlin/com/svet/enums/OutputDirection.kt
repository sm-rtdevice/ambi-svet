package com.svet.enums

/**
 * Направление вывода цветов на LED ленту. Экран вид спереди.
 **/
enum class OutputDirection {
    CLOCKWISE,       // <---- по часовой стрелке
    COUNTERCLOCKWISE // ----> против часовой стрелки

    /**
     *    CLOCKWISE:
     * ----------------->
     * |      SVET      |
     * <---[*]  ||  <----
     *      ======
     *
     * COUNTERCLOCKWISE:
     * <---- ------------
     * |      SVET      |
     * ---->  ||  [*]--->
     *      ======
     */

}
