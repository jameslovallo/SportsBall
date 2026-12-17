package com.example.data.remote

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter

/**
 * Moshi adapter that safely reads ESPN fields which vary between String, primitive, and Object
 * across endpoints (for example, `competitors[].score` is a String on `/scoreboard` and
 * `{displayValue, value}` on `/schedule` and `/teams/{id}`, `broadcasts[].market` is a String or
 * `{id, type}`, and `team.logo` may be a String or `{href}`).
 */
class FlexibleStringAdapter : JsonAdapter<String>() {
  override fun fromJson(reader: JsonReader): String? {
    return when (reader.peek()) {
      JsonReader.Token.NULL -> {
        reader.nextNull<Unit>()
        null
      }
      JsonReader.Token.STRING -> reader.nextString()
      JsonReader.Token.NUMBER -> reader.nextString()
      JsonReader.Token.BOOLEAN -> reader.nextBoolean().toString()
      JsonReader.Token.BEGIN_OBJECT -> {
        var preferred: String? = null
        var fallback: String? = null
        reader.beginObject()
        while (reader.hasNext()) {
          when (reader.nextName()) {
            "displayValue", "type", "shortName", "name", "text", "href" -> {
              val value = readScalarOrNull(reader)
              if (preferred == null && !value.isNullOrBlank()) {
                preferred = value
              }
            }
            "value" -> {
              val value = readScalarOrNull(reader)
              if (fallback == null && !value.isNullOrBlank()) {
                fallback = value
              }
            }
            else -> reader.skipValue()
          }
        }
        reader.endObject()
        preferred ?: fallback
      }
      else -> {
        reader.skipValue()
        null
      }
    }
  }

  override fun toJson(writer: JsonWriter, value: String?) {
    writer.value(value)
  }

  private fun readScalarOrNull(reader: JsonReader): String? =
    when (reader.peek()) {
      JsonReader.Token.STRING, JsonReader.Token.NUMBER -> reader.nextString()
      JsonReader.Token.BOOLEAN -> reader.nextBoolean().toString()
      else -> {
        reader.skipValue()
        null
      }
    }
}
