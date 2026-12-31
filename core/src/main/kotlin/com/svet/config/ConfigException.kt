package com.svet.config

/**
 * Файл конфигурации не читается или содержит недопустимые значения.
 *
 * @param message описание ошибки для пользователя
 * @param cause исходное исключение
 */
class ConfigException(message: String, cause: Throwable? = null) : Exception(message, cause)
