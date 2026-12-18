# On-device AI writing AnySDUI screens (`edge-ai`)

An Android app where a model running **on the phone** designs a screen from a sentence and AnySDUI (`1.0.0-alpha06`) renders it. Nothing leaves the device.

1. You pick an engine, Gemini Nano (ML Kit GenAI Prompt API, through AICore) or a `.litertlm` model (LiteRT-LM, GPU with CPU fallback), and describe a screen.
2. `EdgePrompts` builds a small system prompt with the `anysdui-agent` SDK: a lexical search (`LexicalComponentSearch`) picks the basic-catalog components the request needs, and `ComponentPruningTransformer` / `FunctionPruningTransformer` cut the catalog to them, so the prompt fits a small context window (about 3,000 tokens instead of 7,500).
3. `Generation.prepare` checks the answer against the **whole** basic catalog with the SDK. When that is all that is wrong, two mechanical repairs are tried: `"version": "v1.0"` is written as `"1.0"`, and children written inline are moved into the flat component list (`Judge.flatten`).
4. The accepted messages go into a `SurfaceHost` in `ValidationMode.STRICT` and are drawn by `SduiSurface` with the `compose-foundation` renderer. Tapped actions are logged.

## Run the app

```bash
export ANDROID_HOME=~/Library/Android/sdk
./gradlew -p edge-ai :app:testDebugUnitTest
./gradlew -p edge-ai :app:assembleDebug
adb install -r edge-ai/app/build/outputs/apk/debug/app-debug.apk
adb push <model>.litertlm /data/local/tmp/edge-ai/model.litertlm     # LiteRT-LM only
adb shell am start -n dev.fediim.anysdui.sample.edgeai/.MainActivity
adb logcat -s EdgeAi
```

Gemini Nano needs a device where AICore offers it; the app downloads it on first use. The model file is not committed (`*.litertlm` is ignored).

## Benchmark

`BenchmarkActivity` runs the 20 requests in `app/src/main/assets/requests.json` against each engine and writes `results.csv`, `run.log` and one file per answer:

```bash
adb shell am start -n dev.fediim.anysdui.sample.edgeai/.BenchmarkActivity --es series nano-small,nano-whole
adb pull /sdcard/Android/data/dev.fediim.anysdui.sample.edgeai/files/results.csv edge-ai/benchmark/results.csv
adb pull /sdcard/Android/data/dev.fediim.anysdui.sample.edgeai/files/answers edge-ai/benchmark/
./gradlew -p edge-ai :app:testDebugUnitTest      # RejudgeTest writes app/build/rejudged.csv
python3 edge-ai/benchmark/summarize.py edge-ai/app/build/rejudged.csv
```

`benchmark/` holds the run of 2026-12-04 on a Pixel 11 with Gemini Nano (`nano-v4-full`) and AnySDUI 1.0.0-alpha04: `results.csv` and the 40 answers. Of the 20 small-prompt answers none is valid as written and 7 render after flattening; of the 20 whole-catalog answers 1 is valid and 8 render after flattening (p50 4.4 s and 5.6 s). The rest are real model errors: undefined children, duplicate ids, `components` beside `createSurface` instead of inside it. `GenerationTest` pins 15 screens. No LiteRT-LM model was on the device, so that engine was not measured. AICore refuses with `ErrorCode 9` after about a dozen requests in a row; the benchmark waits a minute and retries, up to 5 times.

| Test | Checks |
|---|---|
| `PromptSizeTest` | every pruned prompt stays under the size bound |
| `RejudgeTest` | re-judges `benchmark/answers/` with the current SDK into `app/build/rejudged.csv` |
| `GenerationTest` | every answer `Generation.prepare` accepts passes STRICT ingress |
