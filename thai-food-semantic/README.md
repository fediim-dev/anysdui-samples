# AnySDUI Thai Kitchen — Bespoke Material 3 Demo (`thai-food-semantic`)

Replicates the full demo from **Firebase After Hours #28 (*"Rendering bespoke UIs with A2UI on Android"*)** using AnySDUI (`1.0.0-alpha06`), **`CallSyntaxFormatFactory`**, pruned **`catalog-material3.json`**, built-in **`DesignGuides`**, and **`anysdui-compose-media`** (Media3 ExoPlayer).

> For comprehensive guidance on authoring modes, prompt optimization, server vs. on-device LLMs, styling, and media setup, see **[docs/best-practices.md](../docs/best-practices.md)**.

## Screenshots & Demo Videos

<p>
  <img src="../screenshots/thai-food-semantic-restaurants.png" width="240" alt="London Pad Thai Restaurants" />
  <img src="../screenshots/thai-food-semantic-recipe.png" width="240" alt="Step-by-Step Pad Thai & StarRating" />
</p>

- **Full Streaming Walkthrough** (Restaurants → Step-by-Step Pad Thai + Live Slider → Inline Video Player): [thai-food-semantic-streaming.mp4](../screenshots/thai-food-semantic-streaming.mp4)
- **Restaurants & Table Reservation (Streaming)**: [thai-food-semantic-restaurants.mp4](../screenshots/thai-food-semantic-restaurants.mp4)
- **Recipes & Live Portion Scaling (Streaming)**: [thai-food-semantic-recipes.mp4](../screenshots/thai-food-semantic-recipes.mp4)

## What It Demonstrates

1. **London Pad Thai Restaurants & Live Neighborhood Filter**: *"Show me restaurants in London where I can eat pad Thai"* → Vertical Material 3 `M3OutlinedCard` showcase cards with distinct dish photos, interactive `M3FilterChip` neighborhood filters (`All Areas`, `Soho`, `Spitalfields`) that update the surface in-place, and full-width `M3FilledTonalButton` CTAs (`"Reserve at Som Saa"`).
2. **Interactive Booking Flow**: Tapping a restaurant's Reserve button forwards the action and restaurant context back to Gemini → un-nested Material 3 booking form (`Party Size`, `Date`, `Time`, `Seating Preference`, **"Submit Reservation"**) → **Reservation Confirmed** (`#LDN-4821`) with **"Add to Calendar"**.
3. **Thai Food Recipes (`Tabs`)**: *"Show me some recipes for Thai food"* → Native Compose `Tabs` (**Pad Thai**, **Green Curry**, **Tom Yum Goong**) with `M3OutlinedCard` dish photos and summaries.
4. **Step-by-Step Pad Thai + Live Servings Slider + In-Place Edits**: *"Show me a step-by-step recipe for pad Thai"* → Dish photo, `Slider` (`1–8`) bound to `/servings` alongside custom `ScaledIngredients` (60fps local ingredient scaling with zero LLM round-trips), instructions, and YouTube intent action. Follow-ups like *"Make a maximum of four servings"* update the existing surface in-place via `UpdateComponents`.
5. **Inline Video Playback (`anysdui-compose-media`)**: *"Show me a video of how to cook pad Thai"* → Native Android Media3 ExoPlayer playback via `PlatformVideoRenderer` + `LocalMediaSourcePolicy`.
6. **Custom `StarRating` Component**: *"Show me a rateable recipe of pad Thai"* → Custom `StarRating` widget (`urn:anysdui:thai-custom:1.0.0`) inside `ValidationMode.STRICT` `SurfaceHost`, tasting notes, and **"Submit Rating"**.
7. **Built-in Benchmark**: *"Benchmark CallSyntax vs Raw A2UI"* → Compares pruned Material 3 `CallSyntaxFormatFactory` + `DesignGuides` against full-catalog raw A2UI `DirectJson` on prompt tokens, output tokens, and compile/inference latency.

## Measured Efficiency (`CallSyntax` vs. Raw A2UI `DirectJson`)

- **2.3× smaller system prompt**: `9,665` tokens (pruned Material 3 + full built-in `DesignGuides`) vs. `22,487` tokens (full Material 3 raw A2UI).
- **1.3–1.5× fewer output tokens**: Compact Compose-style `<a2ui-call>` blocks compiling to `ValidationMode.STRICT` A2UI v1.0 in **8–13 ms**.
- **Fast on `gemini-3.5-flash-lite`**: Live end-to-end latencies of **~1.0–2.7 s** for bespoke multi-card Material 3 screens (`thinkingLevel = "minimal"`).

## Running & Testing

```bash
# 1. Run agentic workflow, benchmark, and STRICT Compose UI render tests
./gradlew -p thai-food-semantic :thai-agent:test

# 2. Start the server agent (export GEMINI_API_KEY for live Gemini, or omit for offline scripted mode)
export GEMINI_API_KEY="your-key"
./gradlew -p thai-food-semantic :thai-agent:run

# 3. Build, forward port 8092, install, and launch the Android app
export ANDROID_HOME=~/Library/Android/sdk
./gradlew -p thai-food-semantic :thai-app:assembleDebug
adb reverse tcp:8092 tcp:8092
adb install -r thai-food-semantic/thai-app/build/outputs/apk/debug/thai-app-debug.apk
adb shell am start -n dev.fediim.anysdui.sample.thai.app/.MainActivity
```
