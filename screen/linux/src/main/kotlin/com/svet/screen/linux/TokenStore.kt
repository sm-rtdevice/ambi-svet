package com.svet.screen.linux

/**
 * Хранилище токена восстановления доступа к экрану.
 *
 * @param load читает токен; пустая строка, если его нет
 * @param save сохраняет новый токен
 */
internal class TokenStore(
    val load: () -> String,
    val save: (String) -> Unit
)
