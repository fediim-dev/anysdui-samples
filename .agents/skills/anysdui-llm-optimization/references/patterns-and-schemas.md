# AnySDUI LLM Optimization Patterns & Schemas

Verified Kotlin, Gradle, and JSON Schema snippets extracted from `booking-server` and `booking-ondevice` (AnySDUI `1.0.0-alpha06`).

---

## 1. Gemini `generationConfig` & Thinking Control

```kotlin
putJsonObject("generationConfig") {
    put("temperature", 0.2)
    put("maxOutputTokens", 1024)
    put("responseMimeType", "application/json")
    putJsonObject("thinkingConfig") {
        // gemini-3.8-flash rejects thinkingLevel; gemini-3.5-flash-lite rejects thinkingBudget.
        if (modelId.contains("3.8")) {
            put("thinkingBudget", 0)
        } else {
            put("thinkingLevel", "minimal")
        }
    }
}
```

Unwrap accidental fences and feed raw `ScreenSpec` JSON into `SemanticSpecFormatFactory`:

```kotlin
fun wrapForSemanticParser(raw: String): String {
    var text = raw.trim()
    if (text.startsWith("```")) {
        text = text.substringAfter("\n", text).substringBeforeLast("```").trim()
    }
    text = Regex(""",\s*([}\]])""").replace(text, "$1")
    return if (!text.contains("<a2ui-semantic>", ignoreCase = true) && text.startsWith("{")) {
        "<a2ui-semantic>\n$text\n</a2ui-semantic>"
    } else {
        text
    }
}
```

---

## 2. LiteRT-LM Tensor G6 NPU Configuration

### Gradle (`app/build.gradle.kts`)
```kotlin
android {
    compileSdk = 37
    compileSdkMinor = 2

    packaging {
        jniLibs {
            // Extracts libLiteRtDispatch_GoogleTensor.so to applicationInfo.nativeLibraryDir.
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation("dev.fediim:anysdui-agent:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-runtime:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-foundation:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-material3:1.0.0-alpha06")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.20.1")
    implementation("com.google.ai.edge.litert:litert-npu-runtime-google-tensor:2.4.1")
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta4")
}
```

### Manifest (`AndroidManifest.xml`)
```xml
<application android:largeHeap="true" ...>
```

### Engine & Constrained Decoding (`BookingEngines.kt`)
```kotlin
private const val MAX_CONTEXT_TOKENS = 1_536 // Stays below Tensor G6's 4096 KV-cache cliff
private const val MAX_OUTPUT_TOKENS = 512

val engine = Engine(
    EngineConfig(
        modelPath = modelFile.path,
        backend = Backend.NPU(applicationInfo.nativeLibraryDir),
        maxNumTokens = MAX_CONTEXT_TOKENS,
        cacheDir = cacheDir.path,
    )
).also { it.initialize() }

val config = ConversationConfig(
    systemInstruction = Contents.of(systemPrompt),
    samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.2, seed = 0),
    maxOutputToken = MAX_OUTPUT_TOKENS,
    thinkingConfig = ThinkingConfig(enableThinking = false),
    enableResponseFormat = true,
)

engine.createConversation(config).use { conversation ->
    conversation.sendMessageAsync(
        userPrompt,
        repetitionPenaltyConfig = RepetitionPenaltyConfig(repetitionPenalty = 1.15f),
        thinkingConfig = ThinkingConfig(enableThinking = false),
        responseFormat = ResponseFormat.json(stageSchemaJson),
    ).collect { chunk ->
        output.append(chunk.toString())
    }
}
```

---

## 3. Stage-Tight `ScreenSpec` JSON Schema Template

Keep each stage prompt ~75–180 tokens and constrain the schema to only the sections required for that stage:

```json
{
  "type": "object",
  "additionalProperties": false,
  "required": ["title", "kind", "sections"],
  "properties": {
    "title": { "type": "string", "maxLength": 40 },
    "kind": { "const": "list" },
    "sections": {
      "type": "array",
      "minItems": 2,
      "maxItems": 2,
      "items": {
        "anyOf": [
          {
            "type": "object",
            "additionalProperties": false,
            "required": ["type", "title", "subtitle"],
            "properties": {
              "type": { "const": "header" },
              "title": { "type": "string", "maxLength": 48 },
              "subtitle": { "type": "string", "maxLength": 72 }
            }
          },
          {
            "type": "object",
            "additionalProperties": false,
            "required": ["type", "dataPath", "titlePath", "subtitlePath", "trailingAction", "sampleItems"],
            "properties": {
              "type": { "const": "list" },
              "dataPath": { "const": "/restaurants" },
              "titlePath": { "const": "title" },
              "subtitlePath": { "const": "subtitle" },
              "trailingAction": { "const": "Book Now" },
              "sampleItems": {
                "type": "array",
                "minItems": 1,
                "maxItems": 5,
                "items": {
                  "type": "object",
                  "additionalProperties": false,
                  "required": ["title", "subtitle"],
                  "properties": {
                    "title": { "type": "string", "maxLength": 40 },
                    "subtitle": { "type": "string", "maxLength": 72 }
                  }
                }
              }
            }
          }
        ]
      }
    }
  }
}
```

---

## 4. Post-Synthesis Material 3 Card Upgrade & Renderer Guard Test

### Upgrading Synthesized Basic List Rows to `M3ElevatedCard` -> `M3ListItem`
Keep `compose-basic-catalog.json` as `SemanticSpecFormatFactory`'s primary catalog, then upgrade synthesized `_item_row` components post-synthesis:

```kotlin
private const val M3_CATALOG_ID = "urn:anysdui:compose-material3:1.13.0"

fun enhanceComponents(components: List<JsonObject>): List<JsonObject> {
    val out = mutableListOf<JsonObject>()
    for (raw in components) {
        val id = raw["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val name = raw["component"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (id.endsWith("_item_row") && name == "Row") {
            val children = raw["children"] as? JsonArray
            if (children != null && children.isNotEmpty()) {
                val itemIds = children.mapNotNull { it.jsonPrimitive.contentOrNull }
                val listItemId = "${id}_m3item"
                out += buildJsonObject {
                    put("id", id)
                    put("@catalogId", M3_CATALOG_ID)
                    put("component", "M3ElevatedCard")
                    put("content", buildJsonArray { add(JsonPrimitive(listItemId)) })
                    put("modifier", buildJsonArray {
                        add(buildJsonObject { put("type", "padding"); put("vertical", 6) })
                        add(buildJsonObject { put("type", "fillMaxWidth") })
                    })
                }
                out += buildJsonObject {
                    put("id", listItemId)
                    put("@catalogId", M3_CATALOG_ID)
                    put("component", "M3ListItem")
                    put("headlineContent", itemIds[0])
                    if (itemIds.size >= 2) put("supportingContent", itemIds[1])
                    if (itemIds.size >= 3) put("trailingContent", itemIds[2])
                }
                continue
            }
        }
        val cleaned = if (id.endsWith("_item_title") || id.endsWith("_item_sub")) {
            JsonObject(raw - "weight")
        } else {
            raw
        }
        out += cleaned
    }
    return out
}
```

### Renderer Support Guard (Unit Test)
Catches stale catalog component names or invisible M3 fallback regressions in CI:

```kotlin
private val supportedComponents =
    ComposeMaterial3Renderer.supportedComponentNames +
        ComposeFoundationRenderer.supportedComponentNames

fun assertAllComponentsSupported(messages: List<A2uiMessage>) {
    val comps = messages.flatMap { msg ->
        when (msg) {
            is CreateSurface -> msg.components.orEmpty()
            is UpdateComponents -> msg.components
            else -> emptyList()
        }
    }
    assertTrue(comps.isNotEmpty(), "Expected synthesized components")
    comps.forEach { comp ->
        val name = comp["component"]?.jsonPrimitive?.contentOrNull
        assertTrue(
            name in supportedComponents,
            "Component '$name' is not supported by ComposeMaterial3Renderer/ComposeFoundationRenderer!",
        )
    }
}
```
