package app.dung30s

import app.dung30s.config.AppProperties
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.runApplication

@SpringBootApplication
@EnableConfigurationProperties(AppProperties::class)
class Dung30sApplication

fun main(args: Array<String>) {
  runApplication<Dung30sApplication>(*args)
}
