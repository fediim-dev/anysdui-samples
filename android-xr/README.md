# AnySDUI on Android XR (`android-xr`)

An Android app that renders AnySDUI surfaces as Android XR spatial panels with `anysdui-compose-xr` (`1.0.0-alpha06`). Each surface goes through `XrSpatialSurface`: with spatial UI on it becomes its own `SpatialPanel`, sized and placed from the agent's `createSurface.metadata.extensions.anysdui_xr_panel`; on a phone, or in home space, it draws as an ordinary flat surface.

## Screenshot

<p>
  <img src="../screenshots/android-xr.png" width="240" alt="Android XR 3D Model & Orbiter Panels" />
</p>

| Surface | Catalog | Shows |
|---|---|---|
| `surf_basic_all` | `compose-foundation` | all 18 basic components, in a 1024 x 720 dp movable, resizable panel with a dark `anysdui_theme` |
| `surf_model3d` | `compose-3d` | a `Model3D` loaded from an allow-listed origin (`ModelSourcePolicy`) |
| `xr_workspace` | `compose-xr` + `compose-foundation` | an `XrOrbiter` anchoring a toolbar to the panel's top edge, falling back inline on 2D |

All three are validated in `ValidationMode.STRICT` and rendered with one `CompositeCatalogRenderer`. Tapped actions are logged by an `ActionInterceptor`.

## Run

```bash
export ANDROID_HOME=~/Library/Android/sdk
./gradlew -p android-xr :app:testDebugUnitTest     # IngressTest
./gradlew -p android-xr :app:assembleDebug
adb install -r android-xr/app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n dev.fediim.anysdui.sample.xr/.MainActivity
adb logcat -s anysdui-xr
```

The app opens in home space. **Full space** and **Home space** switch spaces and log `space <result>`; the first line shows `mode=spatial` or `mode=flat`.

## The panel extension

```json
"metadata": {"extensions": {"anysdui_xr_panel": {
  "widthDp": 1024, "heightDp": 720, "offsetDp": {"x": 0, "y": 0, "z": 0},
  "movable": true, "resizable": true, "passthrough": "inherit"
}}}
```

Every key is optional; the schema is `contract/catalogs/anysdui_xr_panel.schema.json` (width and height 200–4096 dp, offsets ±2000 dp, `passthrough` one of `inherit`, `preferred`, `disabled`). A panel outside it is refused at ingress. The default comes from `app/src/main/assets/xr-extensions.json`; the intent extra `panel` replaces just that key, and `-S` restarts the app so it reads it:

```bash
adb shell "am start -S -n dev.fediim.anysdui.sample.xr/.MainActivity --es panel '{\"widthDp\":600,\"heightDp\":900,\"offsetDp\":{\"x\":300,\"y\":0,\"z\":-200}}'"
```

A host that must keep its own passthrough setting passes `ignoreAgentPassthrough = true` to `XrSpatialSurface`.

## Notes

- `anysdui-compose-xr` brings the beta `androidx.xr.compose` to Android consumers.
- XR displays such as wired glasses are additive: black renders transparent, so a theme must not depend on it.
- The catalogs and fixtures are read from this repository's `contract/` copies, which the build adds as asset directories.
