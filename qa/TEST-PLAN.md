# MatriArch TV release gate

An APK goes to people only after every journey below passes. The gate is black-box: it takes the
published test build, installs it on an Android TV emulator and uses it the way a person does, with
remote keys (arrows, OK, Back, Menu, Channel up/down, numbers, PiP). It reads the screen to know
where focus is; it never calls into the app or loads data behind its back. Text is typed with
keyboard input, as a remote's keyboard or voice search would.

The provider is a mock (`qa/mock/server.py`) that behaves like a real panel: Xtream Codes
`player_api.php`, `get.php`, `xmltv.php`, live, movie, series and timeshift streams; a Stalker /
MAG portal; plain M3U and gzipped XMLTV. It is reached two ways: over https through a public
tunnel with a real certificate (the way most providers sit behind a CDN), and over plain http.
Every channel's clip has its number burned in, so a screenshot proves what is playing, and every
request the app makes is logged with passwords masked.

Results go to the `qa-reports` branch (`report.md`, screenshots, the app's log for any failure and
the mock's request log). The workflow never fails a run.

## Journeys

| ID | Journey | Pass means |
| --- | --- | --- |
| J00 | Release key and version | Signed with the release certificate in `qa/release-cert.txt` (a debug-key build fails), and versionCode higher than `qa/last-release-version.txt` |
| J01 | First run | Welcome shows; the remote reaches Add playlist, Set up from your phone and the sample channels |
| J02 | Xtream, https server URL | Typing an https server, username and password and pressing Add playlist loads channels |
| J03 | Xtream URL as typed | Trailing slash, no scheme, http with a port, a 301 redirect, a slow server (6 s) and a URL pasted with `player_api.php` all load channels |
| J04 | Xtream failures | Wrong password, expired account, HTTP 403, a dead host and a server that never answers each give a clear, correct message within 75 s, and the app stays on the form |
| J05 | M3U URL | An https M3U with a `.gz` XMLTV loads channels and listings; a messy M3U imports without crashing; a web page instead of a playlist gives a clear message |
| J06 | Stalker portal | A registered MAC loads channels after the handshake; an unregistered MAC gives a clear message |
| J07 | Local file | The file browser opens from the Local file tab, the remote reaches a playlist in Download, and its channels load |
| J08 | Phone QR from Add playlist | The QR code decodes to a link a phone can open; the phone form takes the login; the TV loads channels and stays open |
| J08b | Phone QR from Welcome | Same journey, started from the Welcome screen |
| J09 | Guide and playback | Listings from the XMLTV show; a channel with no listings says so; OK previews, second OK goes full screen; Channel up and number entry tune the right streams; Back returns to the guide |
| J10 | Catch-up | A past airing on an archive channel plays through the provider's timeshift |
| J11 | Picture-in-picture | The PiP key puts the channel in a corner window; opening the app brings it back |
| J12 | Multiview | Multiview opens from the player menu and plays a second channel |
| J13 | Search | Searching a channel name finds it |
| J14 | Movies and series | Provider movies list and play; a series opens to its episodes |
| J15 | Recording | Recording the live channel shows up in Recordings |
| J16 | EPG Wizard | Every step can be passed with the remote |
| J17 | Restart | After a restart the playlist and channels are still there, with no setup screen |
| J18 | Settings | Every Settings section opens with the remote and Playlists lists the added playlist |
| J19 | Free demo lineup | From Welcome, a real free lineup opens; video actually moves in the preview, full screen and after Channel up |
| J20 | Themes | Purple, teal, black and teal high contrast, deep blue and light themes each apply; guide text measures at least 4.5:1 contrast; Custom colours opens colour choices |
| J21 | Channel logos | A black logo stays visible on a dark guide (inverted), a white logo stays visible, a missing logo gets a fallback badge, and logos can be turned off |
| J22 | Name | Welcome and the launcher say "MatriArch TV" in that exact case, with no old names; the moth logo is checked by eye from screenshots |
| J23 | Update in place | The last build that passed (kept as the `qa-baseline` release) installs, gets a playlist, a favourite and a theme; the new build installs over it and keeps all three |
| J24 | Layout sweep | Guide, channel menu, Settings and Add playlist in every preset theme at normal and large (1.3×) system text. Each screenshot (in every journey) is checked for focus highlights cut off at a container edge, overlapping controls or text, and text spilling out of its button |
| J25 | Big provider | Xtream with 15,000+ live channels in 300 groups, 20,000 films, 5,000 series and a ~170 MB XMLTV, on a 2 GB emulator. The guide sits and scrolls for 5 minutes while the guide data imports; any crash, out-of-memory, not-responding or kill fails it |
| J26 | UI G1: guide preview | Cold start in free channels, then with the test playlist: live video plays in the top-left preview about 3 s after the guide appears, with no key pressed |
| J27 | UI G2: Back panel | Back on the guide opens a panel (no Exit dialog) with the guide still visible; Left then Down x12 reaches every rail item including Exit on screen; Back closes it with focus on the same cell. Settings > Playlists > OK on the playlist offers Switch, Edit and Remove; Remove and confirm lands on Welcome |
| J28 | UI G3: no tab bar | The guide has no top text tab bar and Up from the top row never focuses one |
| J29 | UI G4: guide rows | At least 7 full channel rows below the ruler (counted from the channel-number nodes), none cut under the ruler, at the top and after scrolling |
| J30 | UI G5: focus fill | In every theme, Down x3 on the guide: one cell carries the focused colour, at least 3:1 against its neighbours; the channel cell tint is measured (the accent look is checked by eye) |
| J31 | UI G6: player lists | In full-screen live, OK opens a channel list on the left with Today and Tomorrow, Left opens groups, and Menu opens a bottom bar with every option inside the safe area |
| J32 | UI G7: banner | Info and Channel up show N min left and a clock or date; the logo strip, LIVE and record marks are checked by eye |
| J33 | UI G8: clipping | Light theme: "Listings unavailable" is complete and not cut at the grid edge; the last player Menu item and last Settings item sit inside the safe area; no layout flags |
| J34 | UI G9: guide header | The header shows the focused live cell's title with minutes left, never "Listings unavailable", and follows after Right (the 100 ms limit cannot be timed) |
| J35 | UI G10: Movies | Hero text (year, rating, synopsis) changes with each focused poster; Left reaches a groups column |
| J36 | UI G11: text size | At 150% text (the app's Text size if it has one, else system font scale, restored after) the guide has no layout flags and at least 5 full rows |
| J37 | Leave text boxes | On the M3U, Stalker and Xtream forms, with the keyboard closed, Down or Up moves focus out of every text box (a box that traps the remote fails) |
| J38 | Big film library | Xtream with 28,400 synthetic films in 120 groups and 4,000 series in 40 groups (2 GB box): opening Movies and then Series shows the first poster row within 2 s, with no not-responding dialog, ANR, crash or out-of-memory in logcat. Timing is a window from screen reads; only a row proven missing after 2 s fails |
| J39 | No sample channels | Xtream on a slow provider (6 s a request) whose channel names never overlap the built-in samples: while signing in and on two cold relaunches, no Harbour News, Harbour Tonight, Northline Sports, City Culture, Test Channel / Colour Bars, Sports Desk West or "plays here once you add a playlist" at any screen read |
| J40 | New defaults | Clean install: Settings > Appearance > Text size is the smallest choice and Settings > TV Guide > Row size is Compact; guide, channel menu, Movies, Settings and the player menu show no clipped, spilling or ellipsized text. J23 also checks that an untouched size moves to these defaults on update |
| J41 | Chosen text size kept | On the live build choose a larger Text size on purpose, update in place: the chosen size is kept |

Each result is PASS, FAIL or BLOCKED (the gate could not get far enough to judge; treated as not
passing). The release verdict is PASS only when every journey passes.


## Next to add

- Update notice: against a fake version.json with a higher versionCode, the app shows a dismissible "update available" notice; a lower or equal one shows nothing; a broken or unreachable file never blocks the app.

## Known limits

- An emulator is not the real box, remote or provider. The first test on real hardware still matters.
- Typing uses keyboard input, not the on-screen keyboard's arrow-key typing.
- Recording, reminders and multiview are checked for the main path only, not every option.
