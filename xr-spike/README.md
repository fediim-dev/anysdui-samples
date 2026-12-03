# Android XR spike (#365) — throwaway

Hosts two AnySDUI surfaces (the 18 basic components and a `Model3D`) in an Android XR `SpatialPanel`, sized and placed
from the `anysdui_xr_panel` key of `createSurface.metadata.extensions`. With spatial UI off it draws the same column
flat. The report is `docs/plans/spike-android-xr.md` in anysdui-kmp; `docs/plans/` paths below are in that repository. Nothing here is part of the product or of the root build; delete
the directory when the report is no longer being reproduced.

```
export ANDROID_HOME=~/Library/Android/sdk
./gradlew -p xr-spike :app:testDebugUnitTest     # PanelSpecTest, IngressTest
./gradlew -p xr-spike :app:assembleDebug
adb install -r xr-spike/app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n spike.xr/spike.MainActivity
adb logcat -s xr-spike
```

The panel spec is `{"widthDp": dp, "heightDp": dp, "offsetDp": {"x": dp, "y": dp, "z": dp}}`; a field left out takes the
default (1024 x 720 dp, no offset). The default comes from `app/src/main/assets/xr-extensions.json`; the intent extra
`panel` replaces only that key.

## Operator checklist (Android XR emulator)

Save each screenshot under `docs/plans/spike-android-xr/`.

The app opens in home space. The **Full space** and **Home space** buttons above the surfaces switch spaces, and each
switch writes `space <result>` to Logcat. The first text line shows `mode=spatial` or `mode=flat` and the parsed spec.

1. Tap **Full space**, then capture the panel with the default spec: `01-default-spec.png`.
2. Relaunch with a second spec, then tap **Full space** again and capture `02-second-spec.png`. The JSON is quoted twice because `adb shell` passes it through the device shell, and `-S` restarts the app so it reads the new spec:
   `adb shell "am start -S -n spike.xr/spike.MainActivity --es panel '{\"widthDp\":600,\"heightDp\":900,\"offsetDp\":{\"x\":300,\"y\":0,\"z\":-200}}'"`
   The text line must show the new spec.
3. Input: type a name in the TextField with the emulator keyboard, tick the CheckBox, and tap Submit. Capture `03-input.png`, and copy the Logcat line `action submit context={…}`. It must carry the typed name and `accepted=true`. Only Submit sends an event, and only once a name is typed.
4. Move focus with Tab and the arrow keys: `04-focus.png`.
5. The dark agent theme against the system theme: `05-theme.png`.
6. Model3D loads, orbits and is tapped: `06-model3d.png`.
7. Tap **Home space**, which shows the flat fallback: `07-home-space.png`.
8. The movable and resizable behaviour the panel shows without those modifiers (they are not added): `08-no-movable.png`.

Also send the emulator system image name, the Android Studio and emulator versions, and the host OS.

The XR library (`androidx.xr.compose:compose:1.0.0-beta02`) was first approved for this directory only (operator,
2026-10-22). XR-04 then added it to the root version catalog for `anysdui-compose-xr` (`gradle/libs.versions.toml:41-42`).
