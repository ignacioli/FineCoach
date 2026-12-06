# FineCoach

FineCoach (精练教练) is a local-first app for one coach. It keeps students, class schedules, course packages, and training logs on the phone, and it can open a read-only personal training archive. There is no account, server, or telemetry. Do not add product behavior the apps do not already implement.

## Stack

- **iOS:** Swift and SwiftUI, iOS 18.0 and later, Apple frameworks only, Core Data on SQLite.
- **Android:** Kotlin and Jetpack Compose, `minSdk 31`, SQLite and Room. `targetSdk` is 36 and `compileSdk` is 37.0. Setup is in `android/README.md`.
- **`shared/`:** fictional test vectors and contract samples for the backup and archive formats, used by both apps.
- **`design/`:** visual source. Colors, type, spacing, radius, and icons are in `design/design-system/README.md`. Component structure is in `design/design-system/components.md`.

## Layout

| Path | Contents |
| --- | --- |
| `ios/` | iPhone app, unit tests, integration tests |
| `android/` | Android app. Run Gradle from here |
| `shared/` | FCBK and FCPA fixtures |
| `design/` | Screens, design system, equipment icons |
| `docs/privacy/` | Store privacy policy |
| `scripts/gates/` | Host build and test wrappers |

An appointment is a scheduled class. A session is the record of a class that happened.

## Build and test

### iOS

From the repository root. The device-SDK build does not need a signing team. Simulator tests need a simulator UDID in `FC_IOS_SIM`.

```sh
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoach \
  -configuration Debug -sdk iphoneos \
  -derivedDataPath /tmp/FineCoachDD-AppDebug \
  CODE_SIGNING_ALLOWED=NO build

DEST="platform=iOS Simulator,id=$FC_IOS_SIM"
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoach \
  -destination "$DEST" -derivedDataPath /tmp/FineCoachDD build
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachTests \
  -destination "$DEST" -derivedDataPath /tmp/FineCoachDD test
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachIntegrationTests \
  -destination "$DEST" -derivedDataPath /tmp/FineCoachDD test
```

`scripts/gates/ios-host.sh` runs the same three steps on a host machine. Format Swift with the repo config:

```sh
xcrun swift-format lint --configuration .swift-format --recursive --strict \
  ios/FineCoachApp ios/FineCoachTests ios/FineCoachIntegrationTests \
  ios/FineCoachUITests ios/TestSupport
```

### Android

From `android/`, after the JDK 21 and SDK setup in `android/README.md`:

```sh
./gradlew assembleDebug lint
./gradlew :app:testDebugUnitTest
```

Device tests use `adb shell am instrument`, not `connectedDebugAndroidTest`. The host wrapper is `scripts/gates/android-host.sh`. The instrument example and the gate task list are in `android/README.md`.

## Constraints

- The apps stay offline. No network permission, network calls, telemetry, or cloud sync.
- Do not put a coach or student identity, body data, injuries, notes, schedules, or training history into logs, notification text, filenames, test fixtures, screenshots, or share files. Tests and docs use fictional data. Body data never appears on a share card, and there is no control that adds it.
- Android sets `android:allowBackup="false"` and excludes cloud backup, device transfer, and iOS cross-platform transfer. Moving to another phone uses an exported encrypted FCBK backup.
- FCBK (full backup) and FCPA (personal archive) are frozen formats shared by both apps. To change either format, update the contract, raise its version, and change both apps together.
- Interface numbers come from `design/design-system/`. Feature code does not invent colors, type, spacing, or corner radii. On iOS, files outside `DesignSystem/` use `FCSemanticColors`, `FCPrimitives`, and `.fcFont(_:)`. On Android, screens use `FcText` and the spacing tokens. Visible numbers follow `design/design-system/README.md` §13.
- A control that changes data must be visible: a button, a swipe action, or a visible menu. A long-press menu by itself is not enough.
- Do not edit `ios/FineCoach.xcodeproj/project.pbxproj` or a Core Data `.xcdatamodel` from two changes at once. Both are XML and merge poorly.
- Files under `android/screenshot-baselines/` change only when a maintainer approves the new baseline.
- Creating a course package does not end the current package by itself. The coach confirms that first.
- `ITSAppUsesNonExemptEncryption` in `ios/FineCoachApp/FineCoach-Info.plist` is `NO`. The apps use only Apple-provided encryption for local files. Another encryption algorithm means revisiting that key before release.

## Commits

One pull request, one concern. Do not commit secrets, signing keys, or real personal data.
