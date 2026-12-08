# Contributing

Read this before changing anything. These rules apply to every change.

## What this is

An Android TV / Google TV / Fire OS IPTV player whose home screen is the TV Guide.
It reads raw provider playlists (Xtream Codes or M3U + XMLTV) and does all cleaning,
grouping and EPG matching on the device.

## Layout

| Module | Rules |
| --- | --- |
| `core:model` | Pure Kotlin, no Android imports. Entities, guide resolution, publishing, tune arbitration. |
| `core:testing` | Pure Kotlin fixtures from the acceptance matrix (fixed clock, synthetic lineup). |
| `core:designsystem` | Compose for TV theme. Default palette is rich purple; colours live only here. |
| `feature:*` | Screens. Read guide data through the model, never parse feeds in a screen. |
| `app` | Wiring only. |

## Rules

1. **Guide data contract.** Airings are half-open `[start, end)` in UTC. Channel IDs are namespaced
   `<source>:<id>`. Never merge feeds by similar name, logo or number (East and West stay separate).
2. **Never blank the guide.** Updates are validated per channel and published as a whole generation.
   A bad channel keeps its last good coverage. A missing channel is flagged, not deleted.
3. **Focus is not playback.** Moving focus never tunes. Only the latest tune request may change playback.
4. **Honest gaps.** No listing means "Listings unavailable", and the channel still plays. Never invent
   titles, times or descriptions. Stale listings are labelled as stale.
5. **Secrets.** Credentials and stream URLs containing logins never appear in logs, crash reports,
   test fixtures, screenshots or commits.
6. **On-screen words.** Use the terms table in the plan (TV Guide, Live, Add playlist, Update EPG,
   Catch-up, Start over, Last channel, Favorites, Recents, Search, Now & Next).
7. **Tests first for core logic.** Every behaviour in `core:*` has a unit test. Name tests after the
   acceptance check they cover (A1 to A10, I1 to I6, C1 to C4, P1 to P5) where one applies.
8. **Licence.** GPL-3.0. Adapted third-party code keeps its notices; record it in `NOTICE.md`.
9. **Small PRs.** One milestone item per PR, with the checks it closes listed in the description.

## Commands

```
./gradlew -PjvmOnly=true :core:model:test :core:testing:test   # works without an Android SDK
./gradlew assembleDebug lintDebug testDebugUnitTest             # needs an Android SDK
```
