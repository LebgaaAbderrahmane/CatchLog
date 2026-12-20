# CatchLog Logo and Splash

## Brand mark

The app mark is a clean, small-size-safe vector: a sleek right-facing fish with swept twin fins, light upper body, teal belly band, amber eye, and two teal water/log strokes over the deep navy brand color. It reads as a modern marine/outdoors app icon without text or tiny detail.

| Color | Hex | Role |
|---|---|---|
| Deep ocean | `#10324A` | Adaptive icon background and system/in-app splash background |
| Soft sea-glass | `#EAF5F6` | Fish silhouette |
| Teal | `#087F8C` / `#35B5B2` | Secondary brand and water lines |
| Warm amber | `#F2B84B` | Small focus accent |

Assets are all native vector resources so they stay crisp and add no raster download or image-loading work:

- `res/drawable/ic_catchlog_foreground.xml` — adaptive icon foreground.
- `res/drawable/ic_catchlog_monochrome.xml` — themed icon layer on Android 13+.
- `res/mipmap-anydpi-v26/ic_launcher.xml` and `v33` override — adaptive launcher icon.
- `res/drawable/ic_catchlog_splash.xml` — uncluttered mark for the system splash and in-app splash.
- `res/drawable/splash_ocean_waves.xml` — decorative low-contrast wave illustration behind the in-app gate.

The Android launcher mark is text-free. The wordmark and tagline are normal text in the app rather than baked into artwork.

## Splash behavior

1. AndroidX Core SplashScreen provides the native OS launch surface using the navy background and vector mark.
2. The existing `SessionGateFragment` is the in-app brand bridge while cached session/membership is resolved.
3. `MainActivity` holds the resolved route for up to 820ms on a fresh Activity start, not on rotation/restoration. That gives the entrance motion time to finish without making session work wait on animation.
4. The logo scales/fades in, then the wordmark/tagline and loading status appear. It plays once for a fresh fragment; restored views show the final state immediately.
5. If Android's animator scale is disabled, all elements appear immediately. The logo and wave art are decorative to screen readers; “Preparing your logbook” is the one spoken loading label.

The splash uses no network, custom fonts, raster decoding, looping animation, or new animation library. Build target remains minSdk 26; API 30+ receives the system splash and earlier supported versions use the AndroidX compatibility surface.

## Verification

- JVM tests, lint, debug assembly, and androidTest APK assembly pass.
- `SessionGateSplashTest` checks the branded loading state while the auth session is unresolved.
- Connected suite on the API 37 emulator: **42/42 tests passed**; test-only containers use a zero splash hold, and stale ambiguous-title matchers were stabilized.
- Smoke-tested the installed debug APK on a Xiaomi API 30 phone; it advances into the existing login screen when the backend is unconfigured.
- Before release, inspect launcher mask appearance on light/dark home screens and check the Android 13+ monochrome icon on a themed launcher.


> **UI palette update:** The Harbor Ledger redesign (`docs/44_HARBOR_LEDGER_UI_REDESIGN.md`) extends this brand palette with Deep Harbor Ink `#092536`, Salt Mist `#F4F8F6`, Working Teal `#097A78`, Signal Amber `#F2B544`, and Alert Coral `#B83A2A`. The fish mark and splash behavior above remain in place.
