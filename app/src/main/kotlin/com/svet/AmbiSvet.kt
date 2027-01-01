package com.svet

import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import com.svet.cli.DEFAULT_COMMAND
import com.svet.cli.ambiSvetCommand
import com.svet.cli.withDefaultCommand
import com.svet.config.ConfigException
import com.svet.enums.ExitStatus
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlin.system.exitProcess

private val log = KotlinLogging.logger {}

fun main(args: Array<String>) {
    log.info {
        if (args.isNotEmpty()) { "Ambient svet capture started with params: ${args.joinToString()}" }
        else { "Ambient svet capture started" }
    }

    val command = ambiSvetCommand()
    try {
        command.parse(withDefaultCommand(args, DEFAULT_COMMAND))
    } catch (ex: CliktError) {
        // ошибка в аргументах или запрос справки
        command.echoFormattedHelp(ex)
        exitProcess(if (ex is UsageError) ExitStatus.INVALID_PARAM.status else ex.statusCode)
    } catch (ex: ConfigException) {
        log.error { ex.message }
        exitProcess(ExitStatus.INVALID_PARAM.status)
    }
}
