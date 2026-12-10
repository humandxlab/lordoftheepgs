# Owner requirements: interface and experience

This file records every interface and experience instruction the owner (DS) gave for MatriArch TV, in DS's exact words, so screens can be checked against what was asked rather than against a paraphrase.

**How to read it**

- Quotes are copied verbatim, typos included. Text in `[square brackets]` is an editor's note, not DS's words.
- Dates and times are UTC, taken from the project chat. "Chat" means the main project chat; a named thread means the message was posted in that thread.
- "Status" is the commit on `main` that built the requirement, found from `git log` and the code. Where the code shows only part of it, the status says **Partly built** and names the missing piece. **Not built** means no code for it was found on `main`. **Unknown** means the code exists but whether it meets the requirement can't be confirmed from the repository alone.
- No logins, passwords, provider addresses or network addresses appear here. Messages about hosting, deployment, scheduling and internal process aren't interface requirements and are left out.
- Recorded against `main` at `a88e240` (10 Dec 2026).

## Summary

| Status | IDs | Count |
| --- | --- | --- |
| Built | R-01 to R-14, R-16 to R-24, R-27, R-30 to R-36, R-42, R-44 to R-48, R-50 to R-54 | 42 |
| Partly built | R-15, R-25, R-26, R-28, R-39, R-41 | 6 |
| Not built | R-37, R-38, R-40 | 3 |
| Unknown | R-43 | 1 |
| Superseded by a later instruction | R-49 | 1 |
| **Total** | | **53** |

---

## 1. Overall direction

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-01 | 8 Dec 19:25, chat | "I want to create a guide that is similar to the way TIVIMATE works in terms of a best-in-class function, but I want it to be better. ... I basically want to use some of the best-in-class programmatic scaffolding to build an app for Android that will be my best version of an EPG and guide, and player." | Built as the overall app, starting `24f2ec4` (TV Guide shell) |
| R-02 | 8 Dec 19:25, chat | "And understand that TIVIMATE is considered the gold standard for a reason. So maybe figure out what that reason is, and we will apply that logic to our scaffolding." | Built: guide-as-home and local store from `24f2ec4`, `7a56584`; zap path `74e7403` |
| R-03 | 8 Dec 22:19, chat | "Yeah, and ask the agent to create a checklist and make sure that when it's ready, it has all the functions of its example apps, like of TV Mate." | Built: parity features across `74e7403` to `de82734`, wired in `38e2adb` and `ae1641d` (checklist itself lives in the build plan, not the repo) |
| R-04 | 9 Dec 14:02, chat | "And I do mean every function I mean things like picture-in-picture things like Preview displays things like having a little preview right in the guide while you're looking through channels all those things have to work just like TIVIMATE has them work." | Built: PiP `de82734`, `2f9ac6c`; guide preview `5da37bc`, `1684cb0` |
| R-05 | 8 Dec 23:16, chat | "No, I want to see it when you think it's ready to show the CEO, you know what I mean?" | Quality bar, no single commit |
| R-06 | 8 Dec 22:41, chat | "So in our app, we're going to have a wizard right in there that's going to be able to do this, right?" [the guide clean-up without handing over a login] | Built: EPG Wizard `2b5ca0f`, `1a8bf02`, `75cbcce`, wired `38e2adb` |

## 2. Setup and first run

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-07 | 8 Dec 20:36, chat | "raw provider feeds" [the app reads the provider's own feeds; grouping and matching live in the app] | Built: `66c2c97`, `cc55c66`, `d1a71f0` |
| R-08 | 8 Dec 22:37, chat | "ok yes" [to: the login screen says plainly that the login never leaves the device, plus a browser-only guide clean-up page] | Built: login-screen line `4b7483b` ("Your login is stored only on this device and sent only to your provider."); browser page `38748b2` |
| R-09 | 8 Dec 22:35, chat | "What's the easiest way to get an EPG with channel guide information out of a provider without giving up the login for the extreme code? ... if they could just upload their guide, how do they get it?" | Built: browser-only guide page `38748b2`; rules import from it `f484d0f` |
| R-10 | 9 Dec 19:38, chat | "Whenever I try to set up for my phone and use the QR code once I've entered the login information it automatically takes me back to the downloader screen and exit the app and then tries to re-download the whole program" | Built (fix): `33cf3c1`, `af0ca24` |
| R-11 | 9 Dec 23:29, chat | "I still get a [home-network address] number when i use the QR code" | Built (fix): `c81d6ce` (phone setup only through the humandx.ca relay, no home-network address in the QR); earlier partial fix `4b7483b` |
| R-12 | 9 Dec 23:30, chat | "yes i asked for everything to go through humandx.ca and not my home box" / "hosted on cloudflare" | Built: `c81d6ce` |
| R-13 | 9 Dec 19:50, chat | "Note it says couldn't reach server" [photo of the Xtream login failing on an https address] | Built (fix): `33cf3c1` (login fixes, clear reasons when a login fails), `093a915` |
| R-14 | 9 Dec 19:51, chat | "Make sure the M3 and Stoker and local are also working properly" | Built: Stalker `3aef2fb`, `30acfd1`; local files `f484d0f`; every source checked in the walkthrough `ea4e611` |
| R-15 | 9 Dec 23:33, chat | "also, once inside the app, there's no way to return to the initial setup screens or home or log out or anything or exit, restart" | **Partly built**: `71c26c1` adds Start over, Restart and Exit to the Back menu; removing a playlist exists (`4e78132`). No item labelled "Log out" or "Sign out" was found |
| R-16 | 9 Dec 19:54, chat | "And for the test run of the Guide and stuff, I don't see any channels or any TV stuff. People will want to see it working so use real free IPTV examples in there." | Built: free channels `ea4e611`, playable-channel check `73bc6ea` |
| R-17 | 9 Dec 19:54, chat | "Figure out what a popular free account would look like I don't know if there popular free Google TV or something and fill it up with some popular free channels" | Built: `ea4e611` (`app/src/main/assets/free-channels.m3u`) |
| R-18 | 9 Dec 19:54, chat | "Let them get a look at the full functionality with the free Guide channels" | Built: `ea4e611`; guide opening on a live airing `6afe8ae` |
| R-19 | 9 Dec 23:38, chat | "and there's no way to exit the 'sample' section" / "that should never be there if you add your pwn playlist" | Built: free channels removed once a playlist is added `4e8eedb`; way out through the Back menu `71c26c1` |

## 3. TV Guide

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-20 | 8 Dec 20:39, build thread | "ok can you show me a visual of some of what it might look like beforfe" / 21:24 "i like it" [approving the guide mockup: preview of the focused show on top, filter chips, grid with a Now line, catch-up icon, "Listings unavailable" cells] | Built: `24f2ec4`, redesign `3708b90` |
| R-21 | 9 Dec 23:39, chat | "and on tivimate theres a preview top left, we don't have one" / "that's not good" | Built: preview setting on by default `1684cb0` (Settings "Preview in TV Guide"); TiviMate-style guide header `b86ce7f`. Not yet confirmed on DS's own box |
| R-22 | 9 Dec 14:02, chat ("Compare Bell Fibe and Rogers guides") | "Also take a look at the latest EPG's that are being used on Bell Fibe and Rogers TV in Canada and make sure that we have all the features we can in ours too that those have the layout options that people say are the best about those, etc.." | Built: `303e07c`, `9b3ac49`, `fed4b29`, wired `bf39324` |
| R-23 | 9 Dec 19:06, chat | "OK, can you optimize our so that it has all the best practises that people love about the Bell Fibe?" | Built: one-press guide views, SD/HD/4K folding, catch-up glyph, row density, day jump `303e07c`; one-channel schedule, channel menu, followed shows, sports view `9b3ac49`; captions toggle, described audio, voice and global search `fed4b29` |
| R-24 | 8 Dec 20:36, chat | "yes to catchup" | Built: `002a398`, `83831b6`, `55b6a7e`; catch-up reachable from the guide `6afe8ae` |
| R-25 | 10 Dec 00:24, chat | "Look at the way that TIVIMATE handles the interface and the various controls I've given you lots of examples here" [Google Drive folder of TiviMate photos, see section 11] | **Partly built**: guide header `b86ce7f`; Back panel `6f8b870`, `a88e240`. Not yet matched to the photos: the Movies and Shows layout, the player channel list with its per-channel schedule, and the player's bottom menu bar |
| R-26 | 10 Dec 00:24, chat | "Give these to the UI agent" [the TiviMate photos] | Same as R-25 |

## 4. Playback

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-27 | 9 Dec 14:02, chat | "picture-in-picture" (from R-04) | Built: `de82734`; PiP shows only the video `2f9ac6c` |
| R-28 | 9 Dec 14:02, chat | "having a little preview right in the guide while you're looking through channels" (from R-04) | **Partly built**: preview `5da37bc`; first OK plays in the preview, second goes full screen `1684cb0`. R-21 shows DS didn't see it on their box; on-box confirmation is still open |

## 5. Navigation and remote

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-30 | 9 Dec 23:33, chat | "on TiviMate when you click \"back\" on the guide, you get settings on the left, check how that works and make ours do the same." | Built: `71c26c1`, TiviMate-style groups-then-rail panel `6f8b870`, `a88e240` |
| R-31 | 9 Dec 23:33, chat | "also i notice a lot of button CSS overlaps and highlight cutoffs on buttons, etc." | Built (fix): `7726c28`, `7ff854a` |
| R-32 | 8 Dec 21:31, build thread | "check the other UI's for how they word their functionality and stuff on screen too - so we use industry standard terms" | Built: "Add playlist", "Catch-up", "Now & Next" and the other agreed labels are in the code from `24f2ec4` |
| R-33 | 8 Dec 21:35, build thread | "/ux-ui-audit:ux-ui-audit specifically for EPG user journey" [asked for an audit of the guide journey] | Built: grid width, overscan and contrast fixes in the first commit `24f2ec4`; Back on release and readable narrow cells `821037f` |

## 6. Playlists, accounts and the EPG Wizard

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-34 | 8 Dec 21:26, build thread | "A function i want is an EPG Wizard too that people can use in the app to make their EPG way better using the logic behind the other piece I was building" | Built: `2b5ca0f`, `1a8bf02`, `75cbcce`; restyled `8b0e65d` |
| R-35 | 8 Dec 22:46, chat [pasted from DS's earlier guide handoff; written by another tool, shared by DS as reference] | "Offer curated cross-listings without deleting originals; include sports-specific channels under the correct sport and provide a Christmas/holiday group where real lineup membership supports it." / "Explicit sexual content is distinct from ordinary R/M ratings; follow the user's choices." / "Do not silently delete a channel because it is temporarily unavailable." | Built: cross-listing that keeps the provider group `cc55c66`; holiday topic and explicit-only content keywords `2b5ca0f`; last-good data kept from `24f2ec4` |
| R-36 | 8 Dec 23:05, chat | "And then we have sort of a functional way to sort of go, if you want to amp it, give us an API key and we'll run a search right here in the app and fix everything for you. ... for the average user it won't matter. For people who want to, though, they can get the full service." | Built: the wizard's optional helper accepts the viewer's own key (`GuideHelper.kt`, `1a8bf02`) |
| R-37 | 8 Dec 23:04, chat | "Okay, yeah, let's do that, but then we just keep those updated through the app on our server side." [to: ship the big free guide collections in the app and match the viewer's channels to them automatically] | **Not built**: no code on `main` matches a viewer's playlist against bundled free guide collections; iptv-org appears only in the free-channel demo tools (`tools/free-channels.py`) |
| R-38 | 8 Dec 23:04, chat | "keep those updated through the app on our server side" (from R-37) | **Not built** in this repository |
| R-39 | 8 Dec 23:14, chat | "My preference would be that it calls to the cloud installation, not that it actually comes in the app, and that we can just use it that way." / 23:15 "Yeah, I like the idea of starting with pollinator for amping." | **Partly built**: default endpoint is Pollinations, called from the box `1a8bf02` (`GuideHelper.DEFAULT_ENDPOINT`); reading the endpoint from a nightly source file (`fromRegistry`) exists in code, but the shared source file it reads isn't in this repository |
| R-40 | 8 Dec 23:05, chat (with R-36) | [agreed with DS: viewers enter their own key on the phone by scanning a QR code on the TV] DS's words: "the only caveat to that is that they have to know how to get their API key and put it in" | **Not built**: no phone or QR path for entering the key was found |
| R-41 | 9 Dec 23:38, chat | "it crashes when i load my own iptv list" / "xtreme" / "after guide appeared it froxe and crashed" | **Partly built**: memory and main-thread fixes `4e8eedb`; row and lookup caching for very large providers `b86ce7f`; stress sizes `ac25e36`. Not yet confirmed against DS's provider |

## 7. Movies and series

DS gave no Movies or Series instruction of their own beyond R-03 ("all the functions of its example apps") and the TiviMate photos (R-25).

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-42 | 8 Dec 22:19, chat (from R-03) | "it has all the functions of its example apps, like of TV Mate." [Movies and Series] | Built: `0bef38c`, `eeb07d5`, `c4d877e`; uncategorised titles under More `0d5b69d` |
| R-43 | 10 Dec 00:24, chat (from R-25) | [Movies and Shows screens in the TiviMate photos: groups list on the left, hero with rating, year, runtime, cast and synopsis, poster rows] | **Unknown**: VOD screens restyled in `0b00751`, but no commit says they were matched to the photos |

## 8. Settings, themes and logos

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-44 | 8 Dec 21:25, build thread | "and let's make default a rich purple scheme instead of tivimate default blue" | Built: `24f2ec4` (`Theme.kt`, "rich purple" palette) |
| R-45 | 9 Dec 19:55, chat | "And let them choose between colour schemes so they can choose like a teal version. Keep this purple version a high contrast you know black and teal kind of version a deep blue like TIVIMATE or even Light for a couple of light versions give them some options. Use CSS best practice. And also let them customize. Choose their custom colours if they want." | Built: Purple, Teal, Contrast, Blue, Light and Daylight palettes plus custom colours `ea4e611`, `f76562a` (`Palettes.kt`, contrast checks in `PalettesTest.kt`) |
| R-46 | 9 Dec 13:05, chat | "And make sure that it looks really good from a UI perspective run a UI agent over it with our particular function and purpose in mind. I'd like to go for a design ethos where it's a WWAD/higs style design for a IPTV guide. But keep my coloring. In terms of style sheet or functional user experience, I would ask what would Apple do? And then ensure that it is best practice through UI agent specific to android TV." | Built: tokens and shared components `7953d2d`; screen redesigns `3708b90`, `fc7214b`, `4e78132`, `0b00751`; Android TV pass `2f9ac6c` |
| R-47 | 8 Dec 21:24, build thread | "i like it - what happens to logos" / "ok" [to: logos from the playlist or guide, cached, initials when missing, dark logos made readable] | Built: `256ac15`, logo cache `83831b6`, loading in the guide `f76562a` |
| R-48 | 9 Dec 19:56, chat | "Ensure that logos for TV channels are always available, but can be turned off if the person wants to. Ensure that any logos which are black are automatically inverted for dark background, backgrounds, and vice versa." | Built: "Show channel logos" setting and automatic inversion `ea4e611` (`ChannelLogo.kt`, `SettingsScreen.kt`) |

## 9. Branding

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-49 | 9 Dec 19:21, chat | "Also I want to name this SirenTV" | **Superseded** a minute later by R-50. Built in `b005035`, then replaced by `f61170a` |
| R-50 | 9 Dec 19:22, chat | "Wait, no that's taken. Let's do MatriArch TV" / "MatriArch TV" | Built: `f61170a` |
| R-51 | 9 Dec 19:30, chat | "and MatriArch" / "always use that case upper lower" | Built: `f61170a` (app name "MatriArch TV") |
| R-52 | 9 Dec 19:23, chat | "What's generate a little logo for it too can you so that we can put that in there first" | Built: `19e558a` |
| R-53 | 9 Dec 19:27 to 19:30, chat | "it's a feminist slant on iptv ... homage to girl coders" / "they don't yet" / "hence MatriArch" / "more girl power" / "grace hopper's moth" | Built: Grace Hopper's moth under the arch on the icon, TV banner and welcome screen `19e558a` |

## 10. Devices and performance

| ID | When / where | DS's words | Status |
| --- | --- | --- | --- |
| R-54 | 8 Dec 20:36 chat and 20:38 build thread | "android box" / "google tv or other" / "can it also work on firestick?" / "ok well let's use the top ones most apps allow then if firestick is not one of them" | Built: one APK, `minSdk = 23` with desugaring for older Fire OS sticks, from `24f2ec4` |

---

## 11. References DS sent

### Amitk2108/tiviate (github.com/Amitk2108/tiviate)

- **DS's words:** sent the link on 8 Dec 19:24 (chat), then: "but we can still use their GPL code and modify it" / "What do you think of the code? Is it strong enough that we would want to use it? Because I don't mind keeping it open source if we do." / "ok great" [to: take its engine, build our own app around it].
- **What it is:** GPL-3.0 Android TV, Fire TV and phone player (Kotlin, `androidx.tv:tv-material` 1.1.0, Media3 1.11.1, Room 2.8.5, Coil 3).
- **What applies to the TV interface**
  - Guide grid: a `LazyColumn` of channel rows with time-positioned blocks; only the focused row recomposes on Left/Right (`ui/guide/GuideGrid.kt`). Now line and elapsed shading drawn per row.
  - D-pad: raw key routing for the guide, plus a hold-to-scroll stepper that ignores the remote's uneven key repeats (`ui/components/KeyHandling.kt`).
  - Focus: one wrapper over tv-material `Surface` with border and modest scale, no glow on low-end boxes, and padding so lifted items aren't clipped (`ui/components/Focus.kt`, `roomForFocus`).
  - Player: zap banner, side channel panel with debounced group loading, digit entry, multiview up to four tiles, PiP, error screen that says what happened and what to do (`ui/player/`).
  - Logos: ordered candidate URLs, https first, remembered failures, a user logos folder (`ui/components/ChannelLogo.kt`).
  - Phone setup: QR, short code and a page served only while the panel is open (`ui/components/PhonePanel.kt`).
  - Theme tokens backed by Compose state so appearance changes apply live (`ui/theme/Tokens.kt`).
  - It doesn't use tv-material's NavigationDrawer, Card or TabRow; side navigation is custom.

### johnpc/telly (github.com/johnpc/telly)

- **DS's words:** sent the link on 8 Dec 19:24 (chat), with "I want to create a guide that is similar to the way TIVIMATE works ..." (R-01).
- **What it is:** a TiviMate-style Android TV player (`tv-material` 1.0.0, Media3 1.6.1). It has **no licence file**, so it's a source of ideas only, not code.
- **What applies to the TV interface**
  - Guide geometry taken from a 1080p TiviMate reference: 160 dp per 30 minutes, 270 dp channel column, about 39 dp rows, 7 visible rows (`features/guide/GuideGeometry.kt`).
  - One shared horizontal scroll offset for the time ruler and every row, with cells built only for the visible window plus a margin (`GuideWindowMath.kt`).
  - Focus and scroll as a pure state machine, and key handling as a pure `(layer, key) -> command` table, both unit-tested off-device (`GuideFocusEngine.kt`, `GuideKeyPolicy.kt`).
  - Guide layers (grid, groups, row menu, cell menu) each with a defined Back target, and focus saved and restored around sheets (`GuideFocusMemory.kt`).
  - Focus reclaim that retries each frame for about 500 ms to survive animated transitions (`core/ui/FocusScreenReclaim.kt`).
  - Zap overlay drawn over the last video frame; a single owner for overlay state (`features/playback/`).
  - Process: a spec per feature, a quality script that fails the build, a state-machine catalogue, no flaky tests, and every UI change checked on a TV emulator against the reference app.
  - Not present: digit channel entry, phone or QR setup, logo fallbacks.

### TiviMate

- **DS's words:** R-01, R-02, R-03, R-04, R-21, R-25, R-30, and "a deep blue like TIVIMATE" (R-45).
- **TiviMate photos:** <https://drive.google.com/drive/folders/1RSKWB364ViPvgp_IZwCd_1kK4jaaqfXD> (shared 10 Dec 00:24). They show:
  - Guide: preview top left; header with title, start and end time, progress line, minutes left, a 4 to 5 line synopsis and the group; Now line; focused cell filled with the accent colour.
  - Back on the guide: groups list slides in beside a slim icon rail, guide stays visible; Left widens the rail with labels (Search, TV, Movies, Shows, Recordings, My list, Settings at the bottom).
  - Movies and Shows: groups on the left; hero with rating, year, runtime, genres, cast, director and synopsis over backdrop art; poster rows with rating chips; a "1/356" count.
  - Player, OK: channel list overlay (logo, number, name, current programme, progress); Right shows that channel's schedule with Today and Tomorrow dividers; Left shows groups.
  - Player banner: number and logo, now and next times, progress, minutes left, group, stream badges (resolution, frame rate, audio), clock; seek bar, transport, LIVE, record.
  - Player menu: a bottom icon bar (Search, Channels, History, Movies, Shows, Recordings, My list, Multiview, PiP, video, audio, audio delay, captions, aspect, sleep timer, Add to Favorites, Channel options, Settings, Exit); focus is a filled circle.
- **What applies:** guide-as-home, remote-first focus that never gets lost, instant channel changes, fast on low-end boxes, and the layouts above.

### Bell Fibe and Rogers (Canada)

- **DS's words:** R-22 and R-23.
- **What applies:** one-press guide views (Favourites, Movies, Sports, Kids); SD, HD and 4K copies of a channel merged into one row; catch-up marker in the grid; a 14-day schedule for one channel; adjustable row density; following a show; a sports view with favourite teams; captions toggle and described audio; a Continue row with voice and global search; multiview with a choice of which audio plays. All built (R-23).

### Owner's earlier guide handoffs (reference only)

- **DS's words:** "It doesn't have to be executed exactly. It's just a reference for you." [8 Dec 20:20, chat] Files: AGENT-HANDOFF.md, EPG-BUILD-HANDOFF.md, and later SOURCE_RESEARCH_PLAYBOOK.md, PERSONAL_SETUP_MAP.md and the EPG Chef handoff.
- **What applies:** the data rules carried into R-35, the acceptance matrix for the guide (focus independent of playback, "Listings unavailable" cells that still tune), and the colour direction stated in the EPG Chef handoff: "Purple, violet and white are the approved visual direction; avoid green, cream and yellow."
