# A2UI Restaurant Booking — Server Model (`booking-server`)

A standalone AnySDUI (`1.0.0-alpha06`) sample replicating Google's A2UI `restaurant_finder` table-booking workflow using a **server LLM** (Gemini or Claude, with an offline scripted fallback), `anysdui-agent` (`SemanticSpecFormatFactory`), and Material 3 Compose rendering.

## Screenshots

<p>
  <img src="../screenshots/booking-server-list.png" width="240" alt="Booking Server Restaurant List" />
  <img src="../screenshots/booking-server-form.png" width="240" alt="Booking Server Reservation Form" />
</p>

## Behavior (matching Google's A2UI booking sample)

1. **Search (`get_restaurants`)**: Ask for restaurants (e.g. *"Top 3 Chinese restaurants in New York"*, *"Italian restaurants in New York"*, or *"Show 6 restaurants in New York"*).
   - `RestaurantCatalog.getRestaurants` supplies matching venues to the server model.
   - The model emits a compact `ScreenSpec` (`kind = "list"`), which `SemanticSpecFormatFactory` synthesizes into STRICT A2UI v1.0 and upgrades to Material 3 `M3ElevatedCard` -> `M3ListItem` cards (no nested `LazyColumn` inside the chat feed), each with a **"Book Now"** action button.
2. **Booking Form**: Tapping **"Book Now"** sends the A2UI `Action` over WebSocket to `booking-agent`, which resolves the tapped restaurant and generates a `ScreenSpec` (`kind = "form"`) with Party Size, Date, Time, Dietary Requirements, and **"Submit Reservation"**.
3. **Confirmation**: Submitting the form sends the bound reservation details to `booking-agent`, which generates a `ScreenSpec` (`kind = "detail"`) confirmation screen with a reservation code (`RES-...`), summary rows, and a **"Find Another Restaurant"** button.

## Latency & Layout Optimizations

- **SemanticSpec synthesis (`SemanticSpecFormatFactory`)**: Instead of generating verbose raw A2UI v1.0 JSON directly, the LLM emits compact `ScreenSpec` JSON (~5× fewer output tokens) and `SemanticLayoutSynthesizer` deterministically produces STRICT-valid A2UI v1.0 messages.
- **Fast Gemini defaults (`gemini-3.5-flash-lite`)**: Uses `responseMimeType = "application/json"`, `temperature = 0.2`, `maxOutputTokens = 1024`, and `thinkingConfig.thinkingLevel = "minimal"` (automatically switching to `thinkingBudget = 0` when `GEMINI_MODEL` targets `3.8`), cutting live end-to-end latency from ~14 s (full-catalog DirectJson) to **~2.1 s**.
- **Material 3 card upgrade (`BookingSession.upgradeToMaterial3Cards`)**: Keeps `compose-basic-catalog.json` as the synthesizer's primary catalog (avoiding invalid M3 fallback components) while upgrading synthesized `_item_row` rows post-synthesis to `@catalogId = urn:anysdui:compose-material3:1.13.0` (`M3ElevatedCard` wrapping `M3ListItem`) for native Material 3 padding with zero extra prompt tokens.
- **Live latency & model UI**: `booking-app` shows the connection state, active server model (`ServerFrame.Bot.model`), last round-trip duration, a live loading spinner with elapsed seconds while waiting, and a **Reconnect** button.

## Modules

| Module | Role |
|---|---|
| `booking-wire` | JSON WebSocket envelope shared between server and app (`ClientFrame`, `ServerFrame.Bot(parts, model)`, `ServerFrame.Error`). |
| `booking-agent` | Ktor CIO WebSocket server (`ws://0.0.0.0:8091/chat`) using `anysdui-agent` (`1.0.0-alpha06`) + `SemanticSpecFormatFactory`. Selects `GEMINI_API_KEY` (default `gemini-3.5-flash-lite`, override via `GEMINI_MODEL`), or `ANTHROPIC_API_KEY` (default `claude-haiku-5-5`, override via `AI_CLAUDE_MODEL`), or an offline scripted `ScreenSpec` model if neither is set. |
| `booking-app` | Jetpack Compose Android app connecting to `ws://127.0.0.1:8091/chat` (override via `--es agent_url ...`) and rendering every surface in `ValidationMode.STRICT` with `ComposeMaterial3Renderer` (`1.13.0`) and `ComposeFoundationRenderer`. |

## Running & Testing

```bash
# 1. Run conversation, Material 3 upgrade, and STRICT Compose render tests
./gradlew -p booking-server :booking-agent:test

# 2. Start the server agent (export GEMINI_API_KEY for live Gemini, or omit for offline scripted mode)
export GEMINI_API_KEY="your-key"
# Optional: export GEMINI_MODEL="gemini-3.8-flash"
./gradlew -p booking-server :booking-agent:run

# 3. Build, forward port 8091, install, and launch the Android client app
export ANDROID_HOME=~/Library/Android/sdk
./gradlew -p booking-server :booking-app:assembleDebug
adb reverse tcp:8091 tcp:8091
adb install -r booking-server/booking-app/build/outputs/apk/debug/booking-app-debug.apk
adb shell am start -n dev.fediim.anysdui.sample.booking.server/.MainActivity
```

> **Tip:** `adb reverse tcp:8091 tcp:8091` lets both physical Android phones (over USB) and emulators reach `ws://127.0.0.1:8091/chat` without configuring LAN IPs. You can also override the URL at launch with `--es agent_url ws://<host>:8091/chat`.
