package org.ctc.api

import org.flywaydb.core.Flyway
import org.flywaydb.core.api.MigrationInfo
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class FlywayMigrationStrategyConfig {

    val logger: Logger = LoggerFactory.getLogger(FlywayMigrationStrategyConfig::class.java)

    @Bean
    fun flywayMigrationStrategy(): FlywayMigrationStrategy {
        return FlywayMigrationStrategy { flyway: Flyway ->
            val currentDb: MigrationInfo? = flyway.info().current()
            val pending = flyway.info().pending()

            currentDb?.let {
                logger.info("Flyway - current db version: ${it.version.version}")
            }
            pending.forEach { p ->
                logger.info("Flyway - pending migration to version: ${p.version.version}")
            }

            flyway.repair()
            flyway.migrate()
        }
    }
}
