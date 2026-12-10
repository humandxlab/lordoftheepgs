# MatriArch TV: interface review 01

Reviewer: TV interface review. Date: 2026-12-09. Read-only: no product files were changed.

## Build under review

**Reviewed build: `6afe8ae`.**
- Every device screenshot on the `device-screens` branch was taken from this build.
- Every on-screen judgement in this report comes from this build only.

**HEAD of main: `3ba03f9`.**
- HEAD is 34 changed files in app, feature and core ahead of the reviewed build.
- Citations marked **(HEAD)** describe source that has never been seen on a device. Findings that rest on them are **Not verified on a device**.

**Newer commits on main that claim to change a judged screen.** None of these has been screenshotted, so the findings they touch stay Not verified on a device.

| Commit | What it claims | Requirements |
|---|---|---|
| `71c26c1`, `6f8b870`, `a88e240` | A Back panel and side rail on the guide | R-30, R-15, R-19 |
| `b86ce7f` | The guide header gets progress, minutes left and 4 description lines | R-21, R-25 |
| `7726c28`, `7ff854a` | More room around focus; overlap fixes | R-31 |
| `4e8eedb` | Free channels are removed once a playlist is added | R-19 |
| `c81d6ce` | Phone setup goes through the relay | R-11, R-12 |

**References**
- DS's words come from `docs/OWNER-REQUIREMENTS.md`, quoted by R-id.
- The TiviMate photos are DS's `ref-01` to `ref-14`. I checked each one before citing it:
  - **ref-01:** the guide.
  - **ref-02:** the player's bottom navigation bar.
  - **ref-03, ref-05, ref-08:** the player's bottom options bar. ref-08 shows its last items, Settings and Exit.
  - **ref-04:** the banner.
  - **ref-06:** Shows, with the rail, groups, hero and posters.
  - **ref-07, ref-09:** the Back panel, with the icon rail and groups over the guide.
  - **ref-10:** the Movies home.
  - **ref-11:** Movies with groups.
  - **ref-12:** the expanded rail.
  - **ref-13:** the player's channel list with a schedule pane.
  - **ref-14:** the player's channel list with the groups column.
- "No reference" means no photo shows that behaviour.

**Other notes**
- The device is a 1920x1080 TV, about 960x540 dp. Crash logs are empty and the run result is "success".
- Paths are repo-relative. Line numbers are for `6afe8ae` unless marked (HEAD). The guide dimensions below were re-read at `6afe8ae`.

**How the statuses are counted**
- Section 1 has one row per root cause. Each row is counted once, by its status on `6afe8ae`.
- Section 2 has one row per behaviour seen on screen to match DS's words or the reference.
- Section 3 is not counted.
- **Totals: 9 Differs, 1 Missing, 1 Not verified on a device (gaps); 9 Matches.**

---

## Behaviour sheets

### A. Guide (home): R-20, R-21, R-25, R-28

**Layout**
- Screenshots 02, 72, 80-light, 80-contrast, 60 and 36 show, from top to bottom:
  - a top text tab bar (brand or now playing, TV Guide, Now & Next, Movies & Series, Recordings, Search, Settings, clock);
  - a row of group chips;
  - a header with the title and "number name · time";
  - a ruler with a "Now" pill and a Now line;
  - about **4 channel rows**.
- The preview at the top left appears **only after something has played** (36, 60, 80-contrast).
- There is **no preview region** on first open in free channels (72) or in the sample (02).
- **TiviMate (ref-01):**
  - a preview region top left, present even when black;
  - a header with time range, progress bar, "87 min" left, group and synopsis;
  - about 8 rows;
  - no top tab bar.
- **Source:**
  - TopNav: `app/src/main/kotlin/com/lordoftheepgs/tv/LotEpgApp.kt:227`.
  - Preview gate: `LotEpgApp.kt:503`. It needs `guidePreview && !app.sample && app.playing != null`.
  - Dimensions: `feature/guide/.../GuideScreen.kt:81-94`. Row 52 dp plus a 6 dp gap, hero 156 dp, ruler 28 dp, 4 dp per minute. These are the same at HEAD.
- **Owner decision:** the guide mockup DS approved for R-20 includes **filter chips**. The chips stay, even though TiviMate keeps its groups in the Back panel.

**Focus**
- Focus starts on the playing channel, or on the first channel.
- The focused programme cell has a thin accent outline and a muted fill (`GuideScreen.kt:457`, `focusedContainerColor = colors.focusedCell` plus a border).
- **TiviMate (ref-01):** the focused cell has a **solid accent fill**, and the channel name in that row is tinted.
- **Clipping:**
  - The focused full-row "Listings unavailable" cell loses its first letter ("istings unavailable / elect to watch") in 80-theme-light-guide and 80-theme-contrast-guide.
  - In both of those, the top row is half hidden under the ruler.

**Keys**

| Key | MatriArch now | TiviMate |
|---|---|---|
| Up / Down | Moves between rows | No reference (stills only) |
| Left / Right | Moves through time and into the channel column | No reference |
| OK on a programme airing now | Tunes it into the preview, or goes full screen if nothing is previewing (`LotEpgApp.kt:528`) | No reference |
| OK on a future programme | Opens a full-screen Details page (21-guide-select) | No reference |
| OK on the channel column | Opens the channel menu (42) | No reference |
| Long OK | Runs `settings.longPressOkAction` | No reference |
| Back | Goes full screen if something is playing, otherwise to the Exit dialog (`LotEpgApp.kt:307-311`). **No panel.** | DS (R-30): "settings on the left". ref-07 and ref-09 show the rail and groups over the guide |
| FF / RW, PageUp / PageDown | Jump one day (`GuideScreen.kt:145-148`) | No reference |

**States**
- Missing listings show "Listings unavailable / Select to watch".
- Missing logos fall back to initials (02, 60).
- **Header mismatch (72):** the header says "1 BBC News · Listings unavailable" while the focused cell on that row shows "BBC World News America … · Live".

### B. Back panel and side rail: R-30, R-15, R-19

**6afe8ae: there is no panel.**
- Back on the guide leaves to full screen, or to the Exit dialog (15-exit).
- The only navigation is the top tab bar.
- No visible control offers Sign out, Switch playlist or Start over. A search of app, feature and core found no such string at either commit.
- Remove playlist does exist, but it is hidden. You hold OK on a playlist row in Settings → Playlists (`feature/settings/.../SettingsScreen.kt:320-337`). It appears only once a playlist exists, and it was never seen on screen.
- Leaving the sample means Settings → Playlists → Add playlist (05).

**TiviMate (ref-07, ref-09, ref-12):**
- Back shows an icon rail plus a groups list, with the preview and guide still visible on the right.
- The rail expands to Search, TV, Movies, Shows, Recordings, My list and Settings (ref-12).
- Exit sits in the player's bottom bar (ref-08), not in the rail.

**HEAD (source only, Not verified on a device):** `SideMenu`, `LotEpgApp.kt:953-1019` (HEAD).
- A 76 dp rail that widens to 260 dp, a 360 dp groups list, and a scrim over the guide.
- Rail items: Search, TV Guide, Movies & Series, Recordings, Now & Next, Back to video. Then a gap, then Playlists, Add playlist, Settings, Start over, Restart app and Exit.
- The groups list starts with "Leave the sample · add my playlist" or "Leave free channels".
- Risks read from the source:
  1. The rail is a Column that does not scroll. 11 or 12 items at 48 dp, plus the title and padding, come to about 670-720 dp against 540 dp of screen. **The bottom items are probably drawn off-screen.**
  2. Back inside the panel closes it **and** opens the Exit dialog in the same press (`:370-372` HEAD).
  3. Playlists and Settings both open the same screen (`:990`, `:992` HEAD).
  4. The top tab bar is still drawn (`:242` HEAD).
  5. There is still no visible Sign out or Switch playlist.

### C. Player (OK list, banner, menu): R-25, section 11

**Layout**
- Full-screen video (73, 74).
- **Banner (76, 33):**
  - a logo tile, then "number name • LIVE";
  - the title, the time range and progress;
  - "Up next";
  - a technical line.
- **Channel list (34):**
  - a 400 dp panel on the **right**, titled "Channels";
  - 4 rows showing number, name, title and progress (`feature/player/.../PlayerPanels.kt:74-131`);
  - no logos, no schedule and no groups.
- **Menu (35):**
  - a vertical "Options" list on the right;
  - the last item is cut off.
- **TiviMate:**
  - **ref-13:** a channel list on the **left** with logos and progress, a **schedule pane** for the focused channel split by "Today" and "Tomorrow", and an info card at the top right.
  - **ref-14:** a groups column beside the channel list.
  - **ref-04:** the banner with channel logo, both time ranges, a progress line, "6 min" left, group, resolution / fps / audio chips, the date and clock, a seek bar with transport buttons, a LIVE badge, a record dot, and a strip of channel logo tiles at the bottom.
  - **ref-02, ref-03, ref-05, ref-08:** a **bottom icon bar**. One view shows navigation items, the other shows options from PiP through to Settings and Exit.

**Keys** (`LotEpgApp.kt:371-385`, unchanged at HEAD `:433-455`)

| Key | MatriArch now | TiviMate |
|---|---|---|
| OK | Shows the banner, or commits a typed number | No photo of the key itself. ref-13 shows the channel list with its schedule, which is the screen DS asked for in section 11 |
| Left / Right | Open the right-hand "Channels" list | No reference |
| Up / Down | Change channel | No reference |
| Menu | Vertical Options list | No photo of the key. ref-02 to ref-08 show the bottom bar |
| Info | Banner | No reference |
| Back | Closes the overlay, or leaves the player | No reference |

**States**
- Channel up (38) shows a full-screen frame and **no banner**. The timing of the screenshot is unknown, so this is listed in section 3.

### D. Movies and Shows: R-43

**On screen (07):** only the empty state, "Movies and series appear here once you add an Xtream Codes playlist". The device had no Xtream playlist.

**From source** (`feature/vod/.../VodHomeScreen.kt:62-140`, `:261-291`; never seen populated):
- Movies and Series tabs, a search field you type into, and a sort pill.
- A 260 dp hero that **does not follow focus**: label, title, one line of metadata, and a button.
- Category rows below it.

**TiviMate:**
- **ref-10:** a hero that follows the focused poster, with rating chip, year, length, genre, cast, director and synopsis; search and sort icons at the top right.
- **ref-11, ref-06:** an icon rail and a groups column on the left, with the same hero.

### E. First run, settings and themes, clipping: R-10 to R-19, R-44 to R-48, R-31

- **Welcome (70):** logo, "Welcome", then Add playlist (focused and filled), Set up from your phone, and Watch free channels.
- **Exit (15):** the "Exit the app?" dialog, with Stay focused.
- **Settings (05):**
  - The top bar stays.
  - Left list: Playlists, TV Guide, Appearance, Playback, Channels, Recordings, Parental control, Remote buttons. The last item is cut off.
  - Playlists shows Add playlist, EPG Wizard and Rules. No playlist was loaded, so no rows were shown.
- **Themes:**
  - 81-theme-purple-settings: Purple is the default (`core/model/.../Settings.kt:94`). Custom background, Custom accent, Text size, and "Show channel logos" set to On.
  - The light and high-contrast guides render (80-light, 80-contrast), but both have the clipping described in A.
- **Text size:** Body 16 sp; Label and Caption 14 sp; Title 28 sp (`core/designsystem/.../Tokens.kt:18-24`). That is below the 10-foot rule of about 24 sp body text at 3 m. It is ranked low, and no TiviMate measurement was taken.

---

## 1. Gap list (ordered by what DS notices in the first five minutes)

### G1. No preview at the top left of the guide

- **Requirements and DS's words.** R-21, R-28, R-20: "on tivimate theres a preview top left, we don't have one" / "having a little preview right in the guide".
- **Reference.** ref-01, ref-07, ref-09, ref-12. The preview region is always there.
- **What the build does.**
  - There is no preview region on first open in free channels (72) or in the sample (02). It appears only after something has played (36, 60, 80-contrast).
  - The gate at `LotEpgApp.kt:503` excludes the sample (`!app.sample`) and needs `app.playing != null`.
  - The startup autotune (`app/.../AppState.kt:249`) did not produce a preview in 72.
  - With a real playlist: not verified.
- **Status.** Differs.
- **Fix.**
  - Guide: the preview region is always present at the top left.
  - On entry, tune the last or first channel into it in every mode.
  - Remove `!app.sample`. Make sure the autotune finishes before the first guide frame.
- **Acceptance test.**
  - Start: cold launch, free channels chosen, never played.
  - Keys: none.
  - Expected: within 3 s, live video of the focused channel plays at the top left.
  - Repeat in the sample and with the test playlist.

### G2. Back does not open a panel, and there is no visible way out

- **Requirements and DS's words.**
  - R-30: "when you click "back" on the guide, you get settings on the left… make ours do the same".
  - R-15: "no way to return to the initial setup screens or home or log out or anything or exit, restart".
  - R-19: "no way to exit the 'sample' section".
- **Reference.** ref-07, ref-09, ref-12. For exit, restart and log out, DS's words only; the TiviMate rail has none of them.
- **What the build does.**
  - On `6afe8ae`, Back on the guide goes full screen or to Exit (`LotEpgApp.kt:307-311`, 15).
  - There is no panel.
  - No visible Sign out, Switch playlist or Start over anywhere. Remove playlist is hidden behind a long press of OK in Settings → Playlists (`SettingsScreen.kt:320-337`).
  - Leaving the sample is buried in Settings.
  - HEAD adds a SideMenu, but its rail does not scroll and probably overflows. Back closes the panel and asks to exit in one press (`:370-372` HEAD). There is still no Sign out.
- **Status.** Missing on `6afe8ae`. HEAD is Not verified on a device.
- **Fix.**
  - **Back panel on the guide:** an icon rail plus a groups list over the guide, with the guide still visible.
  - **Rail:** scrolls, or fits within 540 dp minus the 5% overscan margin.
  - **Rail items:** Switch / remove playlist (sign out), Start over and Exit, all visible.
  - **Groups list:** "Leave the sample" at the top.
  - **Back keys:** Back in the panel only closes it. A second Back on the guide asks to exit.
  - **Settings → Playlists:** show visible Switch, Edit and Remove on each playlist, not long-press only.
- **Acceptance test.**
  - Panel:
    - Start: the guide, focus on a programme.
    - Back: the panel opens with focus on the current group, and the guide is still visible.
    - Left, then Down ×12: every rail item, Exit included, is on screen and takes focus.
    - Back: the panel closes and focus returns to the same cell, with no Exit dialog.
  - Playlists:
    - Start: one playlist loaded.
    - Settings → Playlists, OK on the playlist: Switch, Edit and Remove are offered.
    - Remove, then confirm: the Welcome screen appears.

### G3. A top text tab bar on every screen

- **Requirements and DS's words.** R-25: "Look at the way that TIVIMATE handles the interface and the various controls…"
- **Reference.** ref-01, ref-07, ref-12. Navigation lives in the Back rail. There is no tab bar.
- **What the build does.** A top text tab bar on every screen (`LotEpgApp.kt:227`; still at HEAD `:242`).
- **Status.** Differs.
- **Fix.**
  - Remove TopNav and move navigation into the G2 rail.
  - Put the clock in the guide header.
  - Keep the filter chips, because DS approved them for R-20.
- **Acceptance test.**
  - Start: the guide.
  - Expected: no tab bar.
  - Up from the top row: focus goes to the chips or the header, never to a tab bar.

### G4. Only 4 guide rows visible

- **Requirements and DS's words.** R-25, R-20 (as above).
- **Reference.** ref-01 shows about 8 rows.
- **What the build does.**
  - About 4 rows are visible (02, 72, 80).
  - Causes: TopNav, the chips, a 156 dp hero, a 28 dp ruler and a 58 dp row slot (`GuideScreen.kt:81-94`).
- **Status.** Differs.
- **Fix.**
  - After G3, put the preview and the header side by side in about 150 dp. Fit the chips on the header line or in a slim row.
  - Rows of 40-44 dp.
  - Target 7-8 rows at Regular density.
- **Acceptance test.**
  - Start: the guide, Regular density, 1080p.
  - Expected: at least 7 full rows, and none cut under the ruler.

### G5. Weak focus on the focused cell

- **Requirements and DS's words.** R-25.
- **Reference.** ref-01, ref-09: a solid accent fill on the focused cell, and the row's channel name tinted.
- **What the build does.** An outline with a muted fill, and no tint on the channel name (02, 72, 60; `GuideScreen.kt:457`).
- **Status.** Differs.
- **Fix.**
  - A solid accent fill on the focused cell, with contrast of at least 3:1 against the cells next to it.
  - Tint the focused row's channel cell.
  - Do this in every theme.
- **Acceptance test.**
  - Start: the guide, any theme.
  - Down ×3: at each step exactly one cell is accent-filled, its channel name is highlighted, and the contrast is at least 3:1.

### G6. Player: OK shows the banner, not the channel list; Menu is not a bottom bar

- **Requirements and DS's words.** R-25, section 11.
- **Reference.**
  - ref-13, ref-14: the channel list on the left, with a schedule pane and groups.
  - ref-02, ref-03, ref-05, ref-08: a bottom icon bar.
- **What the build does.**
  - OK shows the banner.
  - Left or Right opens a right-hand list with 4 rows and no logos, schedule or groups (34, `PlayerPanels.kt:74-131`).
  - Menu opens a vertical Options list whose last item is cut off (35).
- **Status.** Differs.
- **Fix.**
  - **OK:** opens the channel list on the **left**, with logos and progress.
  - **Schedule:** a pane for the focused channel, split by day, plus an info card.
  - **Left from the list:** opens a groups column.
  - **Menu:** opens a **bottom icon bar** with navigation and options (audio, subtitles, sleep, aspect, favourite, multiview, PiP, external, Settings, Exit).
- **Acceptance test.**
  - Start: full-screen live.
  - OK: the list is on the left, focused on the current channel, with its schedule showing "Today" and "Tomorrow".
  - Left: the groups column opens.
  - Back, Back, then Menu: the bottom bar appears with every item inside the safe area.

### G7. The banner is missing most of TiviMate's information

- **Requirements and DS's words.** R-25 (banner).
- **Reference.** ref-04.
- **What the build does.**
  - Shows: title, time, progress, Up next and a technical line (76, 33).
  - Missing: minutes left, the date and clock, group, the seek and transport bar, LIVE and record indicators, and the channel logo strip.
- **Status.** Differs.
- **Fix.** Add these to the banner:
  - "N min left";
  - the date and clock;
  - the group;
  - a seek / transport bar;
  - LIVE and record indicators;
  - the logo strip;
  - technical details as chips.
- **Acceptance test.**
  - Start: full-screen live.
  - Info, or channel up.
  - Expected: the banner shows the minutes left, the clock and the logo strip.

### G8. Clipping and overlaps

- **Requirements and DS's words.** R-31: "a lot of button CSS overlaps and highlight cutoffs on buttons".
- **Reference.** DS's rule.
- **What the build does.**
  - The focused cell is clipped at its left edge ("istings / elect") in 80-light and 80-contrast.
  - The top row hides under the ruler in 80-light and 80-contrast.
  - The last Options item is cut off (35).
  - The last Settings item is cut off (05).
  - HEAD `7726c28` and `7ff854a` claim fixes.
- **Status.** Differs on `6afe8ae`. The fixes are Not verified on a device.
- **Fix.**
  - When a cell starts before the visible window, start its text at the window edge.
  - Leave room for the focus scale and the ruler.
  - Lists scroll so the last item fits inside the 5% overscan margin.
- **Acceptance test.**
  - Start: the guide, light theme, a channel with no listings.
  - Down onto it: the full words "Listings unavailable" are visible.
  - In the player: Menu, then Down to the end. The last item is fully visible.
  - In Settings: Down to the end of the list. The last item is fully visible.

### G9. The guide header does not follow the focused cell

- **Requirements and DS's words.** R-21, R-25 (header).
- **Reference.** ref-01: title, time, progress, minutes left, group and synopsis.
- **What the build does.**
  - The header shows only the title and "number name · time" (02, 72).
  - In 72 it says "Listings unavailable" over a live cell.
  - HEAD `b86ce7f` adds progress and a description.
- **Status.** Differs on `6afe8ae`. HEAD is Not verified on a device.
- **Fix.**
  - The header follows the **focused cell**: title, time, progress, minutes left, group and synopsis.
  - It never says "Listings unavailable" when the cell has data.
- **Acceptance test.**
  - Start: focus on a cell airing now that has data.
  - Expected: the header shows the same title, with progress and "N min left".
  - Right: the header updates within 100 ms.

### G10. Movies and Shows layout

- **Requirements and DS's words.** R-43 (Movies and Shows like TiviMate).
- **Reference.** ref-06, ref-10, ref-11.
- **What the build does.**
  - From source only (`VodHomeScreen.kt`): tabs, a search field you type into, a sort pill, and a hero that does not change with focus.
  - No groups column, and no rating, year or cast.
  - On screen, only the empty state (07).
- **Status.** Not verified on a device.
- **Fix.**
  - A rail plus a groups column on the left.
  - The hero follows the focused poster: rating, year, length, genre, cast and synopsis.
  - Rating chips on posters.
  - Search through the rail or an icon, not a text box.
- **Acceptance test.**
  - Start: the Xtream test playlist loaded. Open Movies.
  - Right, then Right: the hero changes with each focused poster and shows year, rating and synopsis.
  - Left: the groups column takes focus.

### G11. Body text is too small for 3 m

- **Requirements and DS's words.** The 10-foot rule: body text readable at 3 m.
- **Reference.** No reference.
- **What the build does.** Body 16 sp; Label and Caption 14 sp (`Tokens.kt:18-24`).
- **Status.** Differs.
- **Fix.**
  - Body at least 20-24 sp; captions at least 18 sp.
  - Check the layout at 150% text size.
- **Acceptance test.**
  - Start: Text size 150%. Go to the guide.
  - Expected: nothing is clipped, and at least 5 rows are visible.

## 2. Matches (seen on 6afe8ae screenshots; do not rework)

| # | Behaviour | Evidence |
|---|---|---|
| M1 | Welcome screen: Add playlist (focused), Set up from your phone, Watch free channels | 70-welcome |
| M2 | The Exit dialog has Stay focused by default (the exit part of R-15) | 15-exit |
| M3 | Now pill and Now line in the guide ruler (the R-20 approved mockup) | 02, 72, 80-contrast |
| M4 | "Listings unavailable / Select to watch" cells are shown and take focus, and the channel plays in the preview while its unavailable cell is focused (R-20) | 72; 80-theme-contrast-guide (channel 5 playing at the top left, focus on its unavailable cell) |
| M5 | Purple is the default theme (R-44) | 81-theme-purple-settings, 02, 72 |
| M6 | Channel logos are on, with a "Show channel logos" toggle (the toggle part of R-48) | 81-theme-purple-settings, 72 |
| M7 | The high-contrast and light themes render the full guide (render only; clipping is G8) | 80-theme-contrast-guide, 80-theme-light-guide |
| M8 | The channel menu from the channel column: Watch, Record, Favourite, Schedule, Info, Close | 42-channel-menu |
| M9 | Free channels show real channels with logos and listings (R-16, R-17, R-18) | 72, 80-contrast |

## 3. Not verified, and what would show it

| What could not be judged | What would show it |
|---|---|
| Every HEAD change: the Back panel, the header, the overlap fixes and the phone relay | A `device-screens` run built from `3ba03f9`, covering guide → Back → Left → Down to the last rail item → Back |
| R-19's second part, "that should never be there if you add your pwn playlist" (`4e8eedb`) | Screenshots of the guide and the Back panel after adding the test playlist, showing no free channels and no sample entries |
| The preview with a real playlist (G1) | A cold launch with the test playlist and no key presses |
| Movies and Shows with content (G10) | Movies home, Right ×2, and series detail, all with the Xtream test playlist |
| The banner on a channel change (38 shows none) | A video of Up in full screen, timing how soon the banner appears |
| Key response under 100 ms, and focus returning after overlays close | A recording of guide → OK → Back and guide → Back → Back |
| Long OK, the FF/RW day jump, number entry, Captions and Stop (source only) | A video of each key |
| The 150% text size in every theme | Screenshots of the guide and Settings at Text size 150% |
| The daylight, teal and deep-blue themes (R-45, R-46), and automatic inversion of black logos (R-48, `feature/guide/.../ChannelLogo.kt:44-95`) | One guide screenshot per theme, including a channel with a black logo |
| Visible Remove on playlists | Settings → Playlists with a playlist loaded |

Screens 50-59 (phone and sources) were not reviewed, because they may show logins or provider details.

## 4. Verdict

**Not ready to show DS.**

The build boots cleanly, and the first-run, exit and theme basics hold. But on the reviewed build, the three things DS named first do not behave as asked:
- the preview at the top left;
- Back opening the settings panel on the left;
- driving the app like TiviMate.

The three changes that matter most:
1. **The guide preview is always on.** In every mode, it plays the focused or last channel from the first frame (G1).
2. **A TiviMate-style Back panel.**
   - A rail plus groups, fitting on screen.
   - Switch or remove playlist, Start over, Leave the sample and Exit can all be reached.
   - Back moves one level at a time.
   - The top tab bar is removed, which frees room for more guide rows (G2, G3, G4).
3. **OK in the player opens the left channel list with its schedule pane, and Menu opens the bottom icon bar**, with a fuller banner (G6, G7).
