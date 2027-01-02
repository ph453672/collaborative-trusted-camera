package org.ctc.api

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.ComponentScan

@SpringBootApplication
@ComponentScan(basePackages = ["org.ctc.api", "org.ctc.api.apis", "org.ctc.api.models"])
class Application

fun main(args: Array<String>) {
    runApplication<Application>(*args)
}
