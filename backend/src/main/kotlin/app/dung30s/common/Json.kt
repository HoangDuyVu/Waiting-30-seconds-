package app.dung30s.common

import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.jacksonMapperBuilder
import tools.jackson.module.kotlin.readValue

/** One shared mapper for the JSON text columns and for tool inputs. */
object Json {
  val mapper: JsonMapper = jacksonMapperBuilder().build()

  fun write(value: Any?): String = mapper.writeValueAsString(value)

  fun stringList(text: String?): List<String> =
    if (text.isNullOrBlank()) emptyList() else mapper.readValue<List<String>>(text)

  inline fun <reified T> read(text: String): T = mapper.readValue<T>(text)
}
