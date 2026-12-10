# MatriArch TV release gate: FAIL

Layout flags on screenshots: 3 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 1 of 3  
App defects (FAIL): J30, J31  
Not tested (the gate could not finish them; not app defects): none  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J30 UI G5: focused guide cell is a solid, contrasting fill in every theme | FAIL | default theme, Down x3: focused cell colour (126, 66, 231) has only 2.94:1 against its neighbour (needs 3:1); purple theme, Down x3: focused cell colour (126, 66, 231) has only 2.94:1 against its neighbour (needs 3:1); t |
| J31 UI G6: player OK opens the left channel list; Menu opens a bottom bar | FAIL | OK in full-screen video showed '1 | CHN | CA | Harbour News HD | City Desk | 6:00 PM – 7:00 PM | 58 min left | ·', not the channel list; Left from the list did not open a groups column (focus on 'CNS 3  CA | Northline Sp |
| J32 UI G7: banner shows minutes left, clock and logo strip | PASS |  |

## J30 UI G5: focused guide cell is a solid, contrasting fill in every theme: FAIL
Covers: UI review 01 G5. Took 485 s.

```
default theme, Down x3: focused cell colour (126, 66, 231) has only 2.94:1 against its neighbour (needs 3:1); purple theme, Down x3: focused cell colour (126, 66, 231) has only 2.94:1 against its neighbour (needs 3:1); teal theme, Down x3: focused cell colour (38, 127, 121) has only 2.91:1 against its neighbour (needs 3:1); high-contrast theme, Down x3: focused cell colour (2, 112, 104) has only 2.87:1 against its neighbour (needs 3:1); deep-blue theme, Down x3: focused cell colour (50, 106, 229) has only 2.89:1 against its neighbour (needs 3:1)
```

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- default-down0: focused 'City Desk, CA | Harbour News HD, 5:00 PM' colour (132, 71, 238), contrast vs neighbours [3.65, 3.38, 3.57], cells with that colour 1, channel-cell colour difference vs other rows 45
- default-down1: focused 'Late Edition, CA | Northline Sports East' colour (136, 77, 239), contrast vs neighbours [3.83, 3.39, 3.72], cells with that colour 1, channel-cell colour difference vs other rows 53
- default-down2: focused 'The Panel, CA | Northline Sports West, 5' colour (131, 69, 238), contrast vs neighbours [3.74, 3.32, 3.46], cells with that colour 1, channel-cell colour difference vs other rows 46
- default-down3: focused 'US | City Culture, 4:00 PM to 11:30 PM, ' colour (126, 66, 231), contrast vs neighbours [2.96, 2.94, 3.51], cells with that colour 1, channel-cell colour difference vs other rows 55
- LOOK: the focused cell is a solid accent fill (not an outline) in every default-down* screenshot
- purple-down0: focused 'City Desk, CA | Harbour News HD, 5:00 PM' colour (132, 71, 238), contrast vs neighbours [3.65, 3.38, 3.57], cells with that colour 1, channel-cell colour difference vs other rows 45
- purple-down1: focused 'Late Edition, CA | Northline Sports East' colour (136, 77, 239), contrast vs neighbours [3.83, 3.39, 3.72], cells with that colour 1, channel-cell colour difference vs other rows 53
- purple-down2: focused 'The Panel, CA | Northline Sports West, 5' colour (131, 69, 238), contrast vs neighbours [3.74, 3.32, 3.46], cells with that colour 1, channel-cell colour difference vs other rows 46
- purple-down3: focused 'US | City Culture, 4:00 PM to 11:30 PM, ' colour (126, 66, 231), contrast vs neighbours [2.96, 2.94, 3.51], cells with that colour 1, channel-cell colour difference vs other rows 55
- LOOK: the focused cell is a solid accent fill (not an outline) in every purple-down* screenshot
- teal-down0: focused 'City Desk, CA | Harbour News HD, 5:00 PM' colour (43, 133, 127), contrast vs neighbours [3.91, 3.54, 3.82], cells with that colour 1, channel-cell colour difference vs other rows 50
- teal-down1: focused 'Late Edition, CA | Northline Sports East' colour (48, 140, 132), contrast vs neighbours [4.27, 3.5, 4.13], cells with that colour 1, channel-cell colour difference vs other rows 51
- teal-down2: focused 'The Panel, CA | Northline Sports West, 5' colour (41, 132, 125), contrast vs neighbours [4.13, 3.48, 3.72], cells with that colour 1, channel-cell colour difference vs other rows 52
- teal-down3: focused 'US | City Culture, 4:00 PM to 11:30 PM, ' colour (38, 127, 121), contrast vs neighbours [2.92, 2.91, 3.86], cells with that colour 1, channel-cell colour difference vs other rows 52
- LOOK: the focused cell is a solid accent fill (not an outline) in every teal-down* screenshot
- high-contrast-down0: focused 'City Desk, CA | Harbour News HD, 5:00 PM' colour (8, 119, 110), contrast vs neighbours [3.68, 3.52, 3.65], cells with that colour 1, channel-cell colour difference vs other rows 100
- high-contrast-down1: focused 'Late Edition, CA | Northline Sports East' colour (10, 127, 117), contrast vs neighbours [4.03, 3.54, 4.01], cells with that colour 1, channel-cell colour difference vs other rows 87
- high-contrast-down2: focused 'The Panel, CA | Northline Sports West, 5' colour (5, 117, 109), contrast vs neighbours [3.71, 3.42, 3.51], cells with that colour 1, channel-cell colour difference vs other rows 86
- high-contrast-down3: focused 'US | City Culture, 4:00 PM to 11:30 PM, ' colour (2, 112, 104), contrast vs neighbours [2.87, 2.89, 3.46], cells with that colour 1, channel-cell colour difference vs other rows 89
- LOOK: the focused cell is a solid accent fill (not an outline) in every high-contrast-down* screenshot
- deep-blue-down0: focused 'City Desk, CA | Harbour News HD, 5:00 PM' colour (56, 112, 236), contrast vs neighbours [3.84, 3.52, 3.74], cells with that colour 1, channel-cell colour difference vs other rows 59
- deep-blue-down1: focused 'Late Edition, CA | Northline Sports East' colour (62, 117, 237), contrast vs neighbours [4.01, 3.36, 3.88], cells with that colour 1, channel-cell colour difference vs other rows 61
- deep-blue-down2: focused 'The Panel, CA | Northline Sports West, 5' colour (54, 110, 236), contrast vs neighbours [3.98, 3.42, 3.62], cells with that colour 1, channel-cell colour difference vs other rows 62
- deep-blue-down3: focused 'US | City Culture, 4:00 PM to 11:30 PM, ' colour (50, 106, 229), contrast vs neighbours [2.89, 2.89, 3.71], cells with that colour 1, channel-cell colour difference vs other rows 63
- LOOK: the focused cell is a solid accent fill (not an outline) in every deep-blue-down* screenshot
- light-lavender-down0: focused 'City Desk, CA | Harbour News HD, 5:00 PM' colour (113, 46, 218), contrast vs neighbours [5.78, 5.59, 5.81], cells with that colour 1, channel-cell colour difference vs other rows 31
- light-lavender-down1: focused 'Late Edition, CA | Northline Sports East' colour (115, 48, 218), contrast vs neighbours [5.67, 5.57, 5.65], cells with that colour 1, channel-cell colour difference vs other rows 32
- light-lavender-down2: focused 'The Panel, CA | Northline Sports West, 5' colour (111, 44, 217), contrast vs neighbours [6.24, 5.71, 5.9], cells with that colour 1, channel-cell colour difference vs other rows 29
- light-lavender-down3: focused 'US | City Culture, 4:00 PM to 11:30 PM, ' colour (114, 48, 218), contrast vs neighbours [5.51, 5.59, 5.97], cells with that colour 1, channel-cell colour difference vs other rows 41
- LOOK: the focused cell is a solid accent fill (not an outline) in every light-lavender-down* screenshot

[J30-01-form-filled.png](J30-01-form-filled.png) [J30-02-default-down0.png](J30-02-default-down0.png) [J30-03-default-down1.png](J30-03-default-down1.png) [J30-04-default-down2.png](J30-04-default-down2.png) [J30-05-default-down3.png](J30-05-default-down3.png) [J30-06-purple-down0.png](J30-06-purple-down0.png) [J30-07-purple-down1.png](J30-07-purple-down1.png) [J30-08-purple-down2.png](J30-08-purple-down2.png) [J30-09-purple-down3.png](J30-09-purple-down3.png) [J30-10-teal-down0.png](J30-10-teal-down0.png) [J30-11-teal-down1.png](J30-11-teal-down1.png) [J30-12-teal-down2.png](J30-12-teal-down2.png) [J30-13-teal-down3.png](J30-13-teal-down3.png) [J30-14-high-contrast-down0.png](J30-14-high-contrast-down0.png) [J30-15-high-contrast-down1.png](J30-15-high-contrast-down1.png) [J30-16-high-contrast-down2.png](J30-16-high-contrast-down2.png) [J30-17-high-contrast-down3.png](J30-17-high-contrast-down3.png) [J30-18-deep-blue-down0.png](J30-18-deep-blue-down0.png) [J30-19-deep-blue-down1.png](J30-19-deep-blue-down1.png) [J30-20-deep-blue-down2.png](J30-20-deep-blue-down2.png) [J30-21-deep-blue-down3.png](J30-21-deep-blue-down3.png) [J30-22-light-lavender-down0.png](J30-22-light-lavender-down0.png) [J30-23-light-lavender-down1.png](J30-23-light-lavender-down1.png) [J30-24-light-lavender-down2.png](J30-24-light-lavender-down2.png) [J30-25-light-lavender-down3.png](J30-25-light-lavender-down3.png) [J30-26-end.png](J30-26-end.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
```
</details>

## J31 UI G6: player OK opens the left channel list; Menu opens a bottom bar: FAIL
Covers: UI review 01 G6. Took 228 s.

```
OK in full-screen video showed '1 | CHN | CA | Harbour News HD | City Desk | 6:00 PM – 7:00 PM | 58 min left | ·', not the channel list; Left from the list did not open a groups column (focus on 'CNS 3  CA | Northline Sports West The Pa', on screen: QA Xtream · All channels | CHN | 1  CA | Harbour News HD | City Desk | ▶ | CNS | 2  CA | Northline Sports East | Late Edition | UCC | 4  US | City Culture | No listings | UTC | 5  UK | Test Card | Hea)
```

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- the channel list appeared after ok
- schedule: Tomorrow divider not on the first screen
- LOOK: ok-list screenshot: channel rows have logos and progress bars; an info card is shown for the focused channel
- after Left: focus on 'CNS 3  CA | Northline Sports West The Pa'
- menu bar items seen: ['', 'Channels list', 'TV Guide', 'Movies & Series', 'Recordings', 'Search', 'Multiview', 'Picture in picture', 'Audio and subtitles', 'Aspect: Fit', 'CC', 'Captions off', 'Sleep timer off', 'Pause live', 'Add to Favorites', 'Channel options', 'External player', 'Settings', 'Exit']

Layout flags (3), for a person to look at:
- J31-08-menu-bar: focus highlight on '⌕ Search' is missing on the top side (cut off?)
- J31-09-menu-bar-end: focus highlight on '⏻ Exit' is missing on the top side (cut off?)
- J31-10-end: focus highlight on '⏻ Exit' is missing on the top side (cut off?)

[J31-01-form-filled.png](J31-01-form-filled.png) [J31-02-fullscreen-a.png](J31-02-fullscreen-a.png) [J31-03-fullscreen-b.png](J31-03-fullscreen-b.png) [J31-04-ok-list.png](J31-04-ok-list.png) [J31-05-ok-list-2.png](J31-05-ok-list-2.png) [J31-06-ok-list-schedule.png](J31-06-ok-list-schedule.png) [J31-07-left-groups.png](J31-07-left-groups.png) [J31-08-menu-bar.png](J31-08-menu-bar.png) [J31-09-menu-bar-end.png](J31-09-menu-bar-end.png) [J31-10-end.png](J31-10-end.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
```
</details>

## J32 UI G7: banner shows minutes left, clock and logo strip: PASS
Covers: UI review 01 G7. Took 155 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- Info: minutes left found; clock/date nodes ['6:05 PM', 'Thu, Dec 10', '6:00 PM']; image nodes in the bottom band 0; on screen: 1 | CHN | CA | Harbour News HD | City Desk | 6:00 PM – 7:00 PM | 54 min left | · CA | News | 960x540 | 7:00 PM – 7:30 PM   Late Edition | 6:05 PM | Thu, Dec 10 | CHN | 1 | CNS | 2 | CNS | 3 | UCC | 4 
- LOOK: banner-info screenshot: a strip of channel logos along the bottom, LIVE and record indicators, group and technical chips
- Channel up: minutes left found; clock/date nodes ['6:05 PM', '5:30 PM', '6:30 PM']; image nodes in the bottom band 0; on screen: All channels | Favorites | Recents | 6:05 PM | City Desk | 6:00 PM – 7:00 PM | 54 min | 1 CA | Harbour News HD · CA | News | City Desk: a QA listing on harbour.news.ca. | 5:30 PM | 6:30 PM | 7:00 PM |
- LOOK: banner-channel-up screenshot: a strip of channel logos along the bottom, LIVE and record indicators, group and technical chips

[J32-01-form-filled.png](J32-01-form-filled.png) [J32-02-fullscreen-a.png](J32-02-fullscreen-a.png) [J32-03-fullscreen-b.png](J32-03-fullscreen-b.png) [J32-04-banner-info.png](J32-04-banner-info.png) [J32-05-banner-channel-up.png](J32-05-banner-channel-up.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/102.ts -> 200 live
```
</details>
