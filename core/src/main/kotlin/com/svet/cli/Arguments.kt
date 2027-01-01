package com.svet.cli

/**
 * Добавляет команду по умолчанию, если запуск без аргументов или начинается с опции.
 * Запрос общей справки `--help` остаётся без изменений.
 *
 * @param args аргументы запуска
 * @param command команда по умолчанию
 * @return аргументы, начинающиеся с команды
 */
fun withDefaultCommand(args: Array<String>, command: String): List<String> {
    val first = args.firstOrNull() ?: return listOf(command)
    val isHelp = first == "-h" || first == "--help"
    return if (first.startsWith("-") && !isHelp) listOf(command) + args else args.asList()
}
