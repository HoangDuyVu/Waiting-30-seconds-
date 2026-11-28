package app.dung30s.ai

import com.anthropic.core.JsonValue
import com.anthropic.models.messages.Tool

/** Small helpers to declare strict tools from plain maps. */
object Tools {
  fun str(description: String, enum: List<String>? = null): Map<String, Any> =
    buildMap {
      put("type", "string")
      put("description", description)
      if (enum != null) put("enum", enum)
    }

  fun strArray(description: String, enum: List<String>? = null): Map<String, Any> =
    mapOf("type" to "array", "description" to description, "items" to (if (enum != null) mapOf("type" to "string", "enum" to enum) else mapOf("type" to "string")))

  fun tool(name: String, description: String, properties: Map<String, Map<String, Any>> = emptyMap()): Tool =
    Tool.builder()
      .name(name)
      .description(description)
      .strict(true)
      .inputSchema(
        Tool.InputSchema.builder()
          .properties(Tool.InputSchema.Properties.builder().apply { properties.forEach { (k, v) -> putAdditionalProperty(k, JsonValue.from(v)) } }.build())
          .required(properties.keys.toList())
          .putAdditionalProperty("additionalProperties", JsonValue.from(false))
          .build(),
      )
      .build()

  /** JSON schema object for structured outputs: every field required, no extra fields. */
  fun objectSchema(properties: Map<String, Map<String, Any>>): Map<String, Any> =
    mapOf("type" to "object", "properties" to properties, "required" to properties.keys.toList(), "additionalProperties" to false)

  @Suppress("UNCHECKED_CAST")
  fun input(value: JsonValue): Map<String, Any?> = (value.convert(Map::class.java) as Map<String, Any?>?).orEmpty()
}
