# Changelog

Notable changes to FineCoach are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and version numbers follow [Semantic Versioning](https://semver.org/). The version is the app's `MARKETING_VERSION`.

Versioning rule: PATCH (x.y.Z) is for fixes and small interaction corrections; MINOR (x.Y.0) is for new capabilities, new screens or a new language, with backward-compatible data migration; MAJOR (X.0.0) is for incompatible changes, such as a new version of the FCBK or FCPA format or dropping support for an older system. iOS and Android follow the same rule but are numbered independently. The English interface ships in iOS 1.1.0.

## [iOS 1.1.0] - 2026-12-15

First English release. Build 1.1.0 (6).

#### Added

- English interface. The app follows the system language: English or Simplified Chinese. Pages, dialogs, notifications, widgets, the Live Activity, share cards, shortcuts and the app name are all translated, and numbers, dates and durations use the matching format. Durations can be typed in either language.
- English names for all 542 built-in exercises, with the original English source name kept. The exercise library shows names in the current language and still shows the coach's own alias first. Search finds an exercise by its English name, source name, Chinese name or pinyin, and body-part and equipment filters work in both languages.
- Backups (FCBK) and personal archives (FCPA) work across languages and platforms: data created under a Chinese interface reads correctly under an English one and the other way round. The file formats are unchanged.
- Trend charts show a teal line with a soft area fill. Press and hold on a chart to read a value; with more than eight points only the last one keeps a marker.

#### Changed

- Long English text and large Dynamic Type sizes no longer clip or overlap in segmented switches, filter chips, set rows, the calendar header and appointment rows, the Today page, share cards, widgets and the Live Activity. Where a segmented switch does not fit, it turns into a capsule. The default Chinese layout is unchanged.
- Confirmation dialogs use tighter spacing between the title, message and buttons, matching Android.
- During a session, the save status shows only while saving or when saving failed (with a retry); the always-on "saved" label and the completed-sets row are gone.

#### Fixed

- The student list opens faster: rows are loaded in batches instead of one query per student. Order and content are unchanged.
- Backups exported from iOS now write a session's training focus in a fixed order, so exporting the same data twice gives identical files.

## [Android 1.0.0] - Unreleased

First Google Play release, in closed testing as versionCode 4. Android was not published before, so these entries describe its English interface relative to the internal-test build.

#### Added

- English interface. The app follows the system language (on Android 13 and later it also appears in the per-app language setting). Translations cover pages, dialogs, notifications, the ongoing session notification, the home screen widget, share cards and archive screens. Numbers, dates and durations use the matching format.
- English names and multilingual search for the 542 built-in exercises, and cross-language backup and archive compatibility, with the same behavior as iOS. Archive files exported in English are named `FineCoach-Archive-…`.

#### Changed

- Long English text and enlarged font sizes no longer clip or overlap on the hero card, appointment rows, the training page, set rows and the body diagram legend.

#### Fixed

- An Android backup (FCBK) no longer includes the built-in body metrics, which iOS could not restore. Only custom metrics are exported; the built-in ones are recreated on restore.

## [1.0.1] - 2026-11-30

Fixes only. Build 1.0.1 (5).

### Fixed

- Set and body-data fields accept a comma as the decimal separator, as typed on keyboards in regions that use one.
- Body data in kg, cm and % shows at most one decimal place, rounded half up.
- The keyboard's Done control is a full-width row above the keyboard instead of a small floating button.
- During a session, Finish is hidden while the keyboard is up, and finishing asks for confirmation first. For an unscheduled session with a usable course package, the choice to deduct a credit is offered before the session ends, together with an option to keep training.
- Creating a course package never ends the current package silently. If the current package can't be loaded, saving is blocked with a retry option; if the current package changed before saving, nothing is written and the coach confirms again.
- Deleting a student also deletes their classes and recurring series, and removes their pending reminders. Classes left behind by students deleted in 1.0.0 are cleaned up once on first launch and after restoring a backup. Credit history is kept.

## [1.0.0] - 2026-11-25

First App Store release (Simplified Chinese only; English follows in 1.1.0). Builds 0.3.0 (1) and (2) went to TestFlight only and were never tagged, so their changes are included here.

### Added

- About page in Settings now lists the exercise catalog's sources and licenses (counted from `provenance.json`) and the Noto Sans SC font license, with links to the licenses. The student archive viewer no longer shows the same license twice.

### Changed

- Switching between pages no longer plays a transition; you arrive on the target page directly. Swipe back still works.
- Build configuration: the signing team switched to the paid Apple Developer Program team, and the version is 1.0.0 (4) for the App Store. The backup and archive document types declare `LSSupportsOpeningDocumentsInPlace = NO`, which matches how files are already opened (copied through security-scoped access). No product behavior changes.

### Fixed

- Editing "this and future" classes of a recurring series no longer re-creates classes that were already completed, cancelled, marked absent, in progress or detached; only the replaced dates are reissued.
- The exercise library opens noticeably faster: fonts are cached and the list rows load lazily.
- Rows in "Needs attention" use the approved vertical spacing.

## [0.2.0] - 2026-11-02

This version focuses on the training page, progress feedback, and system entry points. Builds before 2026-10-23 carried no version number.

### Added

- Training page:
  - Weight and reps use a stepper: tap − / + or type the number directly.
  - Each exercise shows the same student's last session, and those numbers can be carried into a pending set.
  - Confirming a set starts a 120-second rest bar that can be adjusted by 15 seconds or skipped.
  - A notification fires when the rest ends.
  - Confirming a set gives light haptic feedback.
- Several students can train at the same time, with at most one session in progress per student. Today shows a "Continue" entry for each.
- Swipe to delete a set, with a 4-second undo. Sections can be deleted. Restoring a backup asks for confirmation first.
- New-record label on a set row during training, with a one-time number float. It respects Reduce Motion.
- "Session gains" on the session summary and detail: previous versus current performance, new records, class-count milestones (10, 25, 50, 100, then every 50), and an attendance streak (at least two classes a week, shown at 4, 8, 12, 26, and 52 weeks, then every 26).
- Session gains can be added to a share card. The option is off by default for each card.
- "Needs attention" on Today, in a full list, and on student detail: stalled progress, a course package running low or nearing expiry, and students who have not trained for 14 days and have no future appointment. Each item can be snoozed.
- Estimated one-rep max (1RM) trend for selected barbell exercises.
- Home screen and lock screen widgets for today's classes. Lock screen widgets omit student names.
- Live Activity for the session in progress, showing the exercise, set count, and rest countdown, without the student's name, weight, or reps.
- App Shortcuts: "Today", "Start training", and "Continue training". They require unlocking and only open pages.
- Exercise library expanded from 146 to 542 exercises from three sources: free-exercise-db, wger, and FineCoach originals. Per-entry sources and licenses are in `provenance.json`.
- The exercise library has 21 equipment icons and a "Recently trained" group.
- Exercise search by Chinese, full pinyin, pinyin initials, or alias.
- Empty-state scene with light animation on Today and Calendar. It pauses for Reduce Motion, Low Power Mode, and the background.
- About page in Settings with the version number and a link to the source code.

### Changed

- Training page simplified to a single confirm action per set.
- Interface copy rewritten in a plainer tone. Empty states now say what will appear.
- Rest countdown is kept per session and shows overtime.
- Training duration is shown in hours and minutes.
- Page headers are unified, with an inline back button.
- After sharing, the app returns to Today.
- System entries (widgets, Live Activity, Shortcuts) only open a session that already exists. They never create one.
- White launch screen.
- README rewritten around the main features, with design images.

### Fixed

- The rest bar no longer covers the Confirm button when the keyboard is up.
- Rest-end notifications now route to the right session, work after a cold start, and no longer cause a main-thread crash.

## 0.1.0 - 2026-10-11

Label added later. These builds carried no version number.

### Added

- Students and student detail.
- Built-in, custom, and this-session-only exercises.
- Set logging for weight, reps, and duration, with automatic saving and recovery.
- Session summary, history, and editing.
- A share card with a preview and minimal disclosure.
- Encrypted backup and restore. The app works fully offline.
- Today and a month calendar.
- Single and weekly recurring appointments, with overdue handling.
- Coach-only reminders without student names.
- Course packages with a credit ledger.
- Reusable training templates and session sections.
- Cardio entries.
- Body data.
- Training history filters, exercise trends, comparisons, and personal bests.
- A Settings page.
- An encrypted snapshot for one student, and a separate read-only view that imports and browses it offline, with search and filters.
- A first-launch choice between the coach view and the student view.

[Unreleased]: https://github.com/ignacioli/FineCoach/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/ignacioli/FineCoach/compare/v0.2.0...v1.0.0
[0.2.0]: https://github.com/ignacioli/FineCoach/releases/tag/v0.2.0
