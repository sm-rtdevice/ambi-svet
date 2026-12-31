package com.svet

import com.svet.config.ConfigException
import com.svet.config.ConfigFile
import com.svet.enums.ExitStatus
import com.svet.program.Svet
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlin.system.exitProcess

private val log = KotlinLogging.logger {}

fun main(args: Array<String>) {
    log.info {
        if (args.isNotEmpty()) { "Ambient svet capture started with params: ${args.joinToString()}" }
        else { "Ambient svet capture started" }
    }

    val config = try {
        ConfigFile.load()
    } catch (ex: ConfigException) {
        log.error { ex.message }
        exitProcess(ExitStatus.INVALID_PARAM.status)
    }

    Svet(config).run(args)
}
