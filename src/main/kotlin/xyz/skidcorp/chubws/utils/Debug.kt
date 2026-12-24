package xyz.skidcorp.chubws.utils

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import xyz.skidcorp.chubws.config.ChubwsConfig

object Debug {
    private val LOGGER: Logger = LoggerFactory.getLogger(Constants.MOD_ID)

    fun log(message: String) {
        if (!ChubwsConfig.debugModeEnabled) return

        forceLog(message)
    }

    fun forceLog(message: String) {
        LOGGER.info("[${Constants.MOD_NAME}] $message")
    }
}
