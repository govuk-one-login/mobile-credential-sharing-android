# Holder UI harness

A debug-only tester app that runs the real Holder UI against a scripted fake orchestrator. No
Bluetooth, crypto or credential code runs, so one device is enough to reach any Holder screen.

The release variant is disabled. This app depends on test fixtures and must not be published.

## Build and install

```shell
./gradlew :holder-ui-harness:installDebug
```

The app installs as "Holder UI Harness" with the id `uk.gov.onelogin.sharing.holderuiharness`. It
installs alongside the test app.

## Use by hand

Open the app and tap a scenario. Each scenario shows what it simulates and which actions move the
journey on, for example "Agree and share" on the consent scenario.

Press back once the journey has ended to return to the list.

## Use from automation

Start a scenario with a deep link:

```shell
adb shell am start -a android.intent.action.VIEW -d "uigov-harness://holder/consent"
```

Add `?delayMs=<millis>` to change the pause between states in multi-step scenarios. The default is
1500.

Compose test tags are exposed as Android resource ids, so Maestro can select them with `id:`.

## Scenarios

All scenarios live in `HolderScenarios.kt`. Add a scenario whenever a new `HolderSessionState` or
Holder screen is introduced. Don't rename an `id` that a flow depends on.

## Behaviour to know about

- When a journey ends (decline, cancel), the Holder UI closes the activity, as it does in a real
  host. You return to the screen underneath. Opened from the list, that is the list. For
  automation, start with `launchApp` and then `openLink`, so the list sits underneath and "journey
  closed" can be asserted by the list being visible.
- A new deep link while a scenario is open replaces that scenario.
- System dialogs (Bluetooth permission, enable Bluetooth) and external links (privacy policy, app
  settings) are real. The scripted state does not change when they close.
- Rotating the device may restart the scenario, because the Holder UI resets its orchestrator when
  it leaves the composition. This hasn't been checked yet.
- The permission checker reports every permission as granted. The scenario decides what is missing.
