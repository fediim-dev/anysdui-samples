# Edge AI spike (#366) — throwaway

Runs 20 basic-catalog requests on an Android phone against Gemini Nano (ML Kit Prompt API) and a LiteRT-LM model, and
checks each answer with the agent SDK. The report is `docs/plans/spike-edge-ai.md` in anysdui-kmp; `docs/plans/` paths below are in that repository. Nothing here is part of the
product or of the root build; delete the directory when the report is no longer being reproduced.

```
export ANDROID_HOME=~/Library/Android/sdk
./gradlew -p edge-ai-spike :app:testDebugUnitTest     # prompt sizes; re-judges answers/ into app/build/rejudged.csv
./gradlew -p edge-ai-spike :app:assembleDebug
adb install -r edge-ai-spike/app/build/outputs/apk/debug/app-debug.apk
adb push <model>.litertlm /data/local/tmp/edge-spike/model.litertlm     # LiteRT-LM series only
adb shell am start -n spike.edgeai/spike.MainActivity --es series nano-small,nano-whole,litert-small,litert-cpu-small
adb pull /sdcard/Android/data/spike.edgeai/files/results.csv docs/plans/spike-edge-ai-results.csv
adb pull /sdcard/Android/data/spike.edgeai/files/answers edge-ai-spike/
./gradlew -p edge-ai-spike :app:testDebugUnitTest     # RejudgeTest adds the sdk_outcome and flattened_outcome columns
python3 edge-ai-spike/summarize.py edge-ai-spike/app/build/rejudged.csv
```

`summarize.py` reads the re-judged CSV, not the one the device writes. The committed data is `docs/plans/spike-edge-ai-results.csv` (re-judged) and `answers/` (the 69 answers of the run of 2026-10-12). A CSV from a new device run already holds the strict outcome in `outcome`; `RejudgeTest` would label that column `sdk_outcome`.

The two model libraries were approved for this directory only. The model file is not committed.
