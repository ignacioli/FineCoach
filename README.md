<p align="center">
  <img src="design/design-system/assets/app-icon-light.png" width="120" alt="FineCoach">
</p>

<h1 align="center">FineCoach</h1>
<p align="center">精练教练</p>

<p align="center"><a href="README.zh.md">中文</a></p>

FineCoach is an app for personal trainers. It keeps students, course packages, class schedules, training logs, and an exercise library on the phone. Nothing is uploaded. There is no account, and the app does not collect data. To move to another phone, export an encrypted backup.

The iPhone app is on the App Store. The Android app is waiting to go on Google Play.

## Main features

### Fast set logging

The coach adjusts weight and reps with − / + buttons, or taps the number to type it. When logging an exercise, the coach can also reuse the weight and reps from the same student's last session with that exercise. FineCoach fills in those numbers as a pending set. The set counts as completed only after the coach confirms it.

<p align="center"><img src="design/experience-p0/screens/P0-a2-training.png" width="280" alt="Training page design: previous session's numbers and the rest timer"></p>

### Rest timer

When the coach confirms a set, FineCoach starts a 120-second rest countdown. The coach can add or subtract 15 seconds, or skip the rest, from the controls at the bottom of the design above. The countdown on the training page is kept in memory and does not come back after the app restarts.

### New-record alerts during training

The coach confirms a set after the student completes it. If the set breaks that student's record for the exercise's main metric, FineCoach labels the set row "New record". The first session with an exercise establishes a baseline and does not count as a new record.

<p align="center"><img src="design/progress-milestones/screens/D-a-record-row.png" width="280" alt="Training page design: a set row marked as a new record"></p>

### Session summary: gains and milestones

After a class, the coach can review "Session gains" to compare the same student's previous and current performance for exercises that improved. FineCoach marks new records on those rows. When a student completes their 10th, 25th, 50th, or 100th class (then every 50 classes), FineCoach shows a milestone. When a student trains at least twice a week for consecutive weeks, FineCoach shows "N consecutive weeks" at 4, 8, 12, 26, and 52 weeks (then every 26 weeks).

<p align="center"><img src="design/progress-milestones/screens/D-b-session-gains.png" width="280" alt="Session summary design: gains, new records, and milestones"></p>

### "Needs attention" reminders

The coach can review "Needs attention" for stalled progress, course packages running low or nearing expiry, and students who have not trained for at least 14 days and have no future appointment. FineCoach flags packages with two credits or fewer, or within seven days of expiry. For students who have never trained, the 14 days start when their record was created. These are prompts for the coach to review, not diagnoses, and they do not send push notifications.

<p align="center"><img src="design/insights/screens/E-a1-today-insights.png" width="280" alt="Today page design: Needs attention reminders"></p>

### Widgets, the lock screen, and shortcuts

Both apps have a home-screen widget for today's classes. The home screen may show student names. The lock screen does not.

On iPhone, Live Activity shows the exercise, the completed set count or the set just confirmed, and the rest countdown. It does not show the student's name, weight, or reps. Android uses an ongoing notification for the same three facts: exercise name, completed set count, and rest countdown. On the lock screen that notification shows only "训练中".

iPhone Shortcuts and the Android launcher shortcuts are "Today", "Start training", and "Continue training". They open a page. They do not create a session. On iPhone they ask for the device to be unlocked first.

<p align="center"><img src="design/system-entry/screens/F-a-widgets.png" width="280" alt="Widget designs: today's classes on the home screen and lock screen"></p>
<p align="center"><img src="design/system-entry/screens/F-b-live-activity.png" width="280" alt="Live Activity designs: training progress and rest countdown"></p>

### 542 exercises with pinyin search

The coach can search for exercises using Chinese, full pinyin, pinyin initials, or aliases. FineCoach provides 542 built-in exercises with Chinese names, muscle groups, and equipment. The coach can favorite, hide, or copy an exercise into their own list. The apps do not include exercise demonstration photos, GIFs, or video.

<p align="center"><img src="design/experience-t2/screens/C2b-recent-group.png" width="560" alt="Exercise library design board: four panels showing recent exercises and exercise groups"></p>

### Train several students at once

The coach can record several students' training at the same time. FineCoach keeps each student's session separate and shows a "Continue" entry for each on Today. Each student can have at most one session in progress.

<p align="center"><img src="design/m1-b-hifi/screens/W08-a-today-multi-session.png" width="280" alt="Today design board: in-progress cards for one, two, or three students training at once"></p>

## Other features

- **Scheduling and month calendar:** the coach can create single appointments or weekly series ending on a date or after a set number of repeats, edit one occurrence or that occurrence and all later ones, and handle overdue classes by starting, rescheduling, cancelling, or marking an absence.
- **Course packages and credit records:** each student has at most one active package with a balance and end date, a record of charges, returns, and manual corrections, and no block on logging when credits run out or the package expires.
- **Automatic saving and recovery:** meaningful edits are saved automatically, confirmed sets and unfinished drafts return after backgrounding, force-quit, or restart, drafts do not count in statistics, and a failed save keeps an error and retry available while blocking session completion.
- **Training history and exercise trends:** the coach can filter history by date, training focus, and exercise, compare the same student's records with a compatible focus, and review compatible weight, reps, duration, and volume trends, with reduced assistance treated separately from added load; some barbell exercises offer an estimated one-rep max (1RM) trend from completed sets with positive weight and 1–10 whole-number reps, which is an estimate rather than a measured maximum.
- **Body data:** recording is optional, with built-in height, weight, body fat, and common girths plus custom measures, one entry per measure per day, and unit changes that affect display without changing stored values.
- **Share cards:** the coach can generate a read-only image from a completed session, review the final preview, and use the system share sheet, with sensitive fields excluded as listed under Privacy.
- **Read-only student archive:** the coach selects and previews content for one student's encrypted snapshot, which the student view can browse offline with search and filters, without editing, adding sessions, or generating share cards.
- **Encrypted backup and restore:** the coach initiates a full backup with a password the app does not remember, and restore replaces current data only after password, integrity, and compatibility checks pass, preserving it if the password is wrong or the file is damaged or incompatible.
- **Training templates:** the coach can reuse exercises and planned sets, with an independent snapshot kept in the session after applying a template, and organize exercises into sections.

## Privacy

- Records stay on the device; there is no account, server, or telemetry.
- Appointment reminders go only to the coach and contain generic wording and a time, without student names.
- Rest notifications can include the exercise name.
- On iPhone, Live Activity does not show student names, weight, or reps. On Android, the ongoing training notification shows the exercise name, completed set count, and rest countdown; its lock-screen version says only "训练中".
- Lock screen widgets omit student names; home screen widgets may show them.
- Share cards never include sex, body data, injuries, private notes, phone numbers, or WeChat IDs, and no option enables those fields; each card starts with minimal disclosure and does not reuse the previous card's temporary options.
- Student archives never include injuries, private notes, course packages, appointments, or contact details; body data can be included if the coach selects it for export.
- Share-card and archive filenames omit student identity; archive passwords must be at least 8 characters and are not stored, uploaded, or recoverable by the app.
- A cancelled or failed share is not recorded as sent; the app cannot edit or recall an image after it has left through the system share sheet.

## What this version is

- Simplified Chinese, phone portrait, light interface.
- One coach, one phone. Several students can each have a session in progress. In a small studio, each coach uses their own phone.
- On one installation the coach view and the read-only student view are a one-time choice. An archive cannot be imported while coach records are on the phone.
- iPad, Apple Watch, dark mode, group classes, payments, cloud sync, and in-app booking or chat are not in the app.

## Build

Developer setup, commands, and constraints are in [AGENTS.md](AGENTS.md).

iOS, from the repository root. Set `FC_IOS_SIM` to a simulator UDID before the test commands.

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

Android, from `android/` after the JDK 21 and SDK setup in [android/README.md](android/README.md):

```sh
./gradlew assembleDebug lint
./gradlew :app:testDebugUnitTest
```

## License

Code and the design files in `design/` (hi-fi screens, the design system, and equipment icons) are [MIT](LICENSE). Copyright (c) 2026 Ignacio Li.

Brand assets are not MIT. The names FineCoach and 精练教练, the app icon, and the rabbit mascot and images based on it are all rights reserved, including where those files sit inside `design/`. See [BRAND.md](BRAND.md).

The exercise library draws from free-exercise-db (Unlicense), [wger](https://wger.de) (CC-BY-SA 3.0/4.0 and CC0), and FineCoach originals (MIT). Per-exercise sources and licenses are recorded in [`provenance.json`](ios/FineCoachApp/Resources/ExerciseCatalog/provenance.json) and in the Android copy at [`android/app/src/main/assets/exercises/provenance.json`](android/app/src/main/assets/exercises/provenance.json). When an archive includes built-in exercises, the student view shows their attribution. Each entry retains its source license; the repository's MIT license does not replace those licenses.
