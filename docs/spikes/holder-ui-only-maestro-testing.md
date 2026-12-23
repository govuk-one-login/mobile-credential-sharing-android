# Spike: Holder UI-only automation testing with Maestro

Status: draft for team review. Based on code reading only. No prototype has been built or run, so items marked "confirm in prototype" are unverified.

## 1. Summary

- The Holder UI has one input: `Orchestrator.Holder.holderSessionState`, a `StateFlow<HolderSessionState?>`. Navigation is derived from that flow by `MonitorHolderSessionState`, so emitting a state is enough to reach any screen.
- `Orchestrator.Holder` is already injected at the UI boundary (`CredentialPresenter.orchestrator`, `HolderUiGraph.Factory.create(...)`), and `FakeOrchestrator` already exists in `:orchestration` testFixtures.
- Recommendation: add a new debug-only harness app module that runs the real `ShareCredential` composable against a scripted fake orchestrator. Maestro selects a scenario with a deep link and then drives the UI by tapping. No flavors and no production code paths change.
- Estimate: about 25 person-days (range 20 to 30) for the full Holder suite. A vertical slice (harness, 4 flows, CI job) is about 8 days.

## 2. Findings from the codebase

| Topic | Finding | Location |
|---|---|---|
| State source | Sealed `HolderSessionState` (13 states). It also decides close button, cancel confirmation and back blocking. | `orchestration/.../holder/session/HolderSessionState.kt` |
| State to screen | `convertSessionStateToNavigation` maps each state to a route. | `holder/.../MonitorHolderSessionState.kt` |
| Entry point | `ShareCredential(component: CredentialPresenter)` builds `HolderUiGraph` from `appGraph` and `orchestrator`. | `ui/ui-impl/.../ShareCredential.kt` |
| Existing fakes | `FakeOrchestrator` (writable `MutableStateFlow`, call counters), `FakeCredentialPresenter`, `HolderSessionStateStubs`, `createTestAppGraph`. | `orchestration`, `sdk`, `ui-impl` testFixtures and tests |
| Proof it works | `ShareCredentialNavigationTest` already renders the real `ShareCredential` with `FakeCredentialPresenter`. | `ui/ui-impl/src/test/...` |
| Maestro | No Maestro files or references. | n/a |
| Flavors or debug source sets | None. `:app` is a Hilt test app with `HomeRoute` and a real-BLE Holder journey. | `app/build.gradle.kts` |
| Tags | `testTagsAsResourceId` is not set anywhere. Most buttons have no `testTag`. | holder screens |
| CI | `testing.yml` has unit, instrumentation (managed devices) and screenshot jobs. No Maestro job. | `.github/workflows/testing.yml` |

Holder routes (16) and the state that reaches each:

| Route | State |
|---|---|
| `HolderPrerequisitesRoute` (spinner) | `NotStarted` |
| `GetReadyToShareRoute` | `Preflight` (default) |
| `TurnOnBluetoothRoute` | `Preflight` with `EnableBluetooth` action |
| `DeviceBleDeniedRoute` | `Preflight(enableBluetoothDenied = true)` plus enable action |
| `BluetoothPermissionDeniedRoute` | `Preflight` with `BluetoothState.PermissionNotGranted` |
| `BluetoothPermissionSettingsRoute` | `Preflight` with `BluetoothState.PermissionDeniedPermanently` |
| `BleRestrictedRoute` | `Complete.Failed` with unrecoverable Bluetooth prerequisite |
| `QrCodeRoute` | `PresentingEngagement` (also `qrPayload = null` and `cancelRequiresConfirmation` variants) |
| `LoadingRoute(GettingDetails)` | `ProcessingEstablishment` |
| `LoadingRoute(SharingDetails)` | `ProcessingResponse`, `AwaitingVerifierResolution` |
| `HolderConsentRoute` (and More about DVS) | `AwaitingUserConsent` |
| `AwaitingVerifierResolutionRoute` | `Complete.Success(Approved)` |
| `HolderSuccessRoute` | `Complete.Success(Denied)` |
| `UnfulfillableErrorRoute` | `Complete.Success(UnfulfillableRequest)` |
| `GenericHolderErrorRoute` | `Complete.Failed` (default) |
| Bluetooth connection error (`ErrorScreenTemplate`) | `Complete.Failed(UnrecoverableThrowable(BluetoothDisconnectedException))` |
| `HolderCancellationScreenRoute` | `Complete.Cancelled` |
| Cancel confirmation dialog (not a route) | Close or back while `shouldConfirmCancellation()` |

## 3. Technical proposal: decoupling the UI from the orchestrator

### 3.1 Where to cut

Fake at `Orchestrator.Holder`. Everything below it (BLE transport, crypto, prerequisite gate, request handling) is out of scope here and belongs to DCMAW-24355. Everything above it (ViewModels, `MonitorHolderSessionState`, `NavHost`, close button, cancel dialog, back handling) runs for real, so navigation regressions are caught.

Rejected alternatives:

| Option | Why not |
|---|---|
| Fake at the BLE transport | Duplicates DCMAW-24355 and keeps the real orchestrator timing in the loop. |
| Render each screen composable directly | Skips `MonitorHolderSessionState`, so navigation, back stack and close behaviour go untested. Roborazzi and the existing accessibility androidTests already cover per-screen rendering. |
| Add a `uiOnly` product flavor to `:app` | Adds a flavor dimension that every script and CI job must handle. Mixes harness code into the app that ships to testers. |
| Debug-only activity in `:app` | Works, but `:app` pulls in Hilt, the real SDK and camera. A separate module has a smaller build and no accidental path to real BLE. |

### 3.2 Harness module

New application module `:holder-ui-harness` (debug only, never published).

- Depends on `:ui:ui-impl`, `:sdk`, and `testFixtures(project(":orchestration"))`, `testFixtures(project(":sdk"))`. Confirm in prototype that an application module can consume `testFixtures` in its main source set (Gradle supports it with `testFixtures(project(...))`).
- Built and verified on an emulator. See `holder-ui-harness/README.md`.
- `ScenarioPickerActivity` is the launcher. Testers pick a scenario by hand.
- `HolderScenarioActivity` handles the deep link `uigov-harness://holder/<scenarioId>[?delayMs=<millis>]`. It builds a `CredentialSharingAppGraph` with a logcat logger and an all-granted `PermissionChecker`, wraps a `ScriptedHolderOrchestrator` in `FakeCredentialPresenter`, and calls `ShareCredential(component = presenter, modifier = Modifier.semantics { testTagsAsResourceId = true })`.
- When a journey ends, the Holder UI closes the activity itself (as in a real host). Flows use `launchApp` then `openLink`, so the picker sits underneath and "journey closed" is asserted by the picker being visible. No extra host screen is needed.
- The release variant is disabled and MockK and ByteBuddy are excluded, because ByteBuddy fails the `lintDebug` InvalidPackage check.

### 3.3 Scripted orchestrator

`FakeOrchestrator.confirmConsent()` and `cancel()` only count calls, so tapping "Agree and share" would not move the journey. The harness needs a small class that implements `Orchestrator.Holder` (or extends `FakeOrchestrator`) with a scenario script:

```kotlin
class ScriptedHolderOrchestrator(private val scenario: HolderScenario) : Orchestrator.Holder {
    private val _state = MutableStateFlow<HolderSessionState?>(null)
    override val holderSessionState: StateFlow<HolderSessionState?> = _state

    override fun start() { _state.value = scenario.onStart(this) }
    override suspend fun confirmConsent() { scenario.onConfirm?.let { _state.value = it } }
    override suspend fun denyConsent()    { _state.value = scenario.onDeny ?: Complete.Success(Denied) }
    override fun cancel()                 { _state.value = Complete.Cancelled }
    override fun reset() {}
    override fun release() {}
}
```

Each `HolderScenario` defines:

- `onStart`: the first state (for example `AwaitingUserConsent(stubRequest, presentation)`).
- Optional transitions for confirm, deny, cancel, and for the `Preflight.onComplete` lambda. `Preflight` carries its own callback, so the scenario builds it to emit the next state.
- Optional timed sequences for loading states, for example `ProcessingEstablishment` for 3 seconds and then `AwaitingUserConsent`. Keep delays configurable, and default to "stay until the user acts" so flows are deterministic.

`HolderSessionStateStubs` and the `ConsentPresentation` preview parameters (`HolderConsentScreenPreviewParameters.kt`) supply ready-made data, including a stub `DeviceRequest`.

### 3.4 Selecting a scenario

Primary: Maestro `openLink: uigov-harness://holder/consent`. Each flow starts with `clearState` and `openLink`, so flows are independent.

Fallback if deep links are awkward on CI: `launchApp` with `arguments` (delivered as intent extras on Android). Confirm in prototype.

### 3.5 Testability changes in production code

Small and optional:

1. `testTagsAsResourceId` is applied in the harness root modifier, so no production change is needed to expose existing tags. The cancel confirmation dialog is a separate window, so it will not inherit it. Use text selectors there.
2. Add `testTag`s to the buttons Maestro must tap that have none today. Candidates: Get ready to share primary button, Turn on Bluetooth, Open settings, Try again, Close on error screens. Existing tags (`confirmConsent`, `denyConsent`, `closeButton`, `MoreAboutDvs`, `progressIndicator`) can be reused.
3. Text selectors are tied to the device locale. Prefer tags for tapping. Use text only to assert content, and run the suite with the English locale pinned.

## 4. Complications and how to handle them in Maestro

| Item | Where | Approach |
|---|---|---|
| Bluetooth runtime permission dialog | `PrerequisiteActionContract` launches `ACTION_REQUEST_PERMISSIONS` from the Preflight screens | Default: tap the button, assert the system dialog appears, press `back`, then assert the app is still on the same screen. State changes come from the scripted orchestrator, not the dialog result. Optional smoke flow: tap "Allow" using regex text matching. Text varies by API level, so keep it to one pinned emulator image. |
| Enable Bluetooth dialog | `BluetoothAdapter.ACTION_REQUEST_ENABLE` | Same as above. Confirm in prototype that the emulator image shows this dialog. If it does not, run this one flow on a physical device or skip it. |
| App settings | `PermanentPermissionDenialButton` opens `ACTION_APPLICATION_DETAILS_SETTINGS` | Tap, assert the app left the foreground (`assertNotVisible` on harness text), then `back`. Do not assert on Settings content. It varies by OEM and API level. |
| Privacy policy link | `HolderConsentScreen` opens a Chrome Custom Tab. The URL comes from `ConsentPresentation.privacyPolicyUrl`, which the scenario controls. | Same pattern: tap, assert the app left the foreground, `back`. On a fresh emulator Chrome shows a first-run screen. Disable it with a `/data/local/tmp/chrome-command-line` file (`--no-first-run --disable-fre`) in the CI setup step. |
| In-app link in More about DVS | `openUri` tag in `BodyHelper.kt` | Same as the privacy link. |
| Screenshot detection (QR screen) | `DETECT_SCREEN_CAPTURE`, Android 14+ only | Out of scope for Maestro. Keep covered by the existing unit and Robolectric tests. |
| Animations | Close animates the surface downward (`ShareCredential.kt`), loading spinners | Disable system animations in the CI emulator (`settings put global ...animation_scale 0`). |
| Camera, location, notifications | Not used in the Holder journey | None needed. |
| Accessibility | Maestro reads the accessibility tree. It can assert `contentDescription` (for example "Close", "QR Code") and visibility, but does not run accessibility audits. | Keep the existing `*AccessibilityTest` androidTests for automated checks. Use Maestro for navigation and content assertions only. |
| Visual design | Maestro is not a pixel-diff tool | Keep Roborazzi for design regressions. |

## 5. Scenario mapping

Every flow starts with `clearState`, `launchApp`, `openLink: uigov-harness://holder/<id>`.

| ID | Scenario id | Scripted states | Maestro steps and assertions |
|---|---|---|---|
| H01 | `notStarted` | `NotStarted` | Assert spinner tag `progressIndicator`. |
| H02 | `getReady` | `Preflight` (default) | Assert heading and primary button. Tap primary, assert system dialog or next state. |
| H03 | `turnOnBluetooth` | `Preflight` + enable action | Assert screen. Tap enable. Assert dialog. `back`. |
| H04 | `bleDenied` | `Preflight(enableBluetoothDenied)` | Assert screen. No close button (`hideCloseButton`). Assert settings action. |
| H05 | `permissionDenied` | `Preflight` + `PermissionNotGranted` | Assert screen. Tap allow. Assert permission dialog. |
| H06 | `permissionSettings` | `Preflight` + `PermissionDeniedPermanently` | Assert screen. Tap open settings. Assert app left foreground. `back`. |
| H07 | `bleRestricted` | `Failed` + unrecoverable BT prerequisite | Assert screen and error icon description. |
| H08 | `qrCode` | `PresentingEngagement` | Assert "QR Code" description visible. Tap Close. Assert journey closed. |
| H09 | `qrCodeExpired` | `PresentingEngagement(qrPayload = null)` | Assert QR hidden state. |
| H10 | `engagementToConsent` | `PresentingEngagement` then `ProcessingEstablishment` then `AwaitingUserConsent` (timed) | Assert QR, then loading text, then consent. Proves back stack and `popUpTo`. |
| H11 | `loadingGettingDetails` | `ProcessingEstablishment` | Assert text. Close visible. Tap Close, assert confirmation dialog, tap "Keep going", assert still on loading. |
| H12 | `loadingSharing` | `ProcessingResponse` | Assert text. Close hidden. `back` does nothing (`blocksSystemBack`). |
| H13 | `consent` | `AwaitingUserConsent` | Assert organisation name, attribute card. Close hidden. Tap `MoreAboutDvs`, assert content, tap `MoreAboutDvsDismiss`. |
| H14 | `consentPrivacyLink` | `AwaitingUserConsent` | Tap privacy link. Assert app left foreground. `back`. Assert consent still shown. |
| H15 | `consent` (agree) | consent, then `ProcessingResponse`, then `AwaitingVerifierResolution`, then `Success(Approved)` | Tap `confirmConsent`. Assert sharing text, then awaiting resolution screen. |
| H16 | `consent` (decline) | consent then `Success(Denied)` | Tap `denyConsent`. Assert the journey closes (picker visible). |
| H17 | `consent` (cancel dialog) | `AwaitingUserConsent` | Press `back`. Assert dialog. Dismiss, assert consent. Press `back`, confirm stop, assert deny result. |
| H18 | `unfulfillable` | `Success(UnfulfillableRequest)` | Assert screen. |
| H19 | `genericError` | `Failed` (default) | Assert screen, error icon. |
| H20 | `btDisconnected` | `Failed(BluetoothDisconnectedException)` | Assert Bluetooth connection error title. |
| H21 | `cancelled` | `Cancelled` | Assert cancellation screen. |
| H22 | `preflightRecovery` | `Preflight(permission)` then `Preflight(enable)` then `PresentingEngagement` via `onComplete` | Walk the prerequisite chain with the system dialogs dismissed with `back`. |
| H23 | `rotation` | `PresentingEngagement` | `setOrientation: landscape`. Assert QR is still visible (`LandscapeQrContent`). |
| H24 | `fontScale` / `darkMode` (optional) | any | Set device font scale or dark mode via adb in CI setup, assert key controls remain visible. |

Shared subflows (`launch-scenario.yaml`, `dismiss-system-dialog.yaml`, `assert-left-app.yaml`) keep each flow short.

## 6. CI

New job in `testing.yml` (or a new `maestro.yml` called from `pull-request.yml`):

1. Build the harness APK (`:holder-ui-harness:assembleDebug`).
2. Start an emulator (pinned API image, animations off, Chrome first-run disabled). The repo uses Gradle managed devices for instrumentation tests. Maestro needs a running adb device, so use an emulator-runner action instead.
3. Install Maestro CLI, run `maestro test .maestro/holder/`, upload the JUnit report and failure screenshots as artifacts.
4. Run on pull requests that touch `holder/`, `ui/`, `orchestration/` state classes or `.maestro/`. Nightly run for the full suite, if PR runtime is too long.

Expected runtime: about 12 to 20 minutes including emulator boot (estimate, to confirm).

## 7. High-level estimate

| Work item | Days |
|---|---|
| Harness module, `ScriptedHolderOrchestrator`, scenario catalogue, deep link, graph wiring | 4 |
| Add missing `testTag`s to Holder buttons, confirm selectors | 1 |
| Maestro setup: folder layout, shared subflows, naming conventions, README | 1 |
| CI job: emulator setup, Maestro install, artifacts, caching | 3 |
| Spikes inside implementation: system dialogs on emulator, Chrome first-run, enable-Bluetooth dialog | 2 |
| Write and stabilise about 24 flows (about 0.4 day each, simple ones faster) | 10 |
| Subtotal | 21 |
| Contingency (about 20%, mainly CI flakiness) | 4 |
| Total | about 25 (range 20 to 30) |

Suggested phasing:

1. Slice 1 (about 8 days): harness, H01, H08, H13, H15, and a CI job. Proves the approach end to end.
2. Slice 2 (about 8 days): remaining Preflight and error screens (H02 to H07, H18 to H21).
3. Slice 3 (about 9 days): multi-step journeys, dialogs, links, rotation (H09 to H12, H14, H17, H22 to H24).

## 8. Risks and open questions

- `FakeOrchestrator` and `HolderSessionStateStubs` are testFixtures. If Gradle will not expose them to an application module, move the needed classes to a small `:orchestration-fakes` module.
- The Preflight screens default their launcher to `rememberLauncherForActivityResult`. Confirm what the resolver does with the result, and that a dismissed system dialog leaves the screen unchanged.
- The real host app removes `ShareCredential` on exit. The harness needs equivalent behaviour. Confirm what the SDK consumer does after `Cancelled`.
- The scripted orchestrator can drift from the real orchestrator's state order. Mitigation: a unit test in `:orchestration` that asserts the legal transitions used by the scenarios, or reuse the same state builders as `HolderStateToNavigationRoute`.
- Maestro behaviour to confirm: `openLink` with a custom scheme, `launchApp` `arguments`, `setOrientation`, handling of the Chrome Custom Tab on the CI image.
- Welsh or other locales are not covered. Pin the device to English for this suite.
- The Verifier journey is out of scope. The same harness pattern applies to `Orchestrator.Verifier` later.
- Business logic and BLE transport mocking are covered by DCMAW-24355.
