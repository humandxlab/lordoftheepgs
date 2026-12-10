# MatriArch TV release gate: PASS

Layout flags on screenshots: 5 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 4 of 4  
App defects (FAIL): none  
Not tested (the gate could not finish them; not app defects): none  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J26 UI G1: guide preview plays at the top left on entry | PASS |  |
| J27 UI G2: Back opens a panel with every exit; playlist Edit/Update EPG/Remove | PASS |  |
| J28 UI G3: no top text tab bar on the guide | PASS |  |
| J29 UI G4: at least 7 full guide rows, none cut under the ruler | PASS |  |

## J26 UI G1: guide preview plays at the top left on entry: PASS
Covers: UI review 01 G1. Took 159 s.

- -- free channels (the Welcome sample)
- free channels (the Welcome sample): top-left region change 25.58, mean colour (65, 34, 46), 13 s after the guide appeared
- timing limit: the guide is detected by polling (about 1-2 s granularity), and each screenshot takes about 1 s, so '3 s' is checked at about 3-5 s
- ok: free channels (the Welcome sample): live video plays at the top left
- -- Xtream test playlist
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- note: the test playlist path waits 5 s inside setup_xtream, so only 'video is playing' is measured, not the 3 s limit
- Xtream test playlist: top-left region change 9.91, mean colour (47, 20, 76), 10 s after the guide appeared
- timing limit: the guide is detected by polling (about 1-2 s granularity), and each screenshot takes about 1 s, so '3 s' is checked at about 3-5 s
- ok: Xtream test playlist: live video plays at the top left

[J26-01-free-preview-a.png](J26-01-free-preview-a.png) [J26-02-free-preview-b.png](J26-02-free-preview-b.png) [J26-03-form-filled.png](J26-03-form-filled.png) [J26-04-Xtre-preview-a.png](J26-04-Xtre-preview-a.png) [J26-05-Xtre-preview-b.png](J26-05-Xtre-preview-b.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/104.png -> 200 
```
</details>

## J27 UI G2: Back opens a panel with every exit; playlist Edit/Update EPG/Remove: PASS
Covers: UI review 01 G2. Took 254 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- start: focus on programme 'City Desk, CA | Harbour News HD, 5:00 PM to 6:00 P'
- ok: the guide is still visible behind the panel
- panel open, focus on 'All channels' (expected: the current group)
- LOOK: in 02-after-back the panel is an icon rail plus a groups list over the guide, with the current group focused
- note: 'TV Guide TV Guide' is on screen but inside the 5% overscan margin ([16,106][504,202])
- note: 'Movies & Series Movies & Series' is on screen but inside the 5% overscan margin ([16,174][504,270])
- note: 'Recordings Recordings' is on screen but inside the 5% overscan margin ([16,242][504,338])
- note: 'Now & Next Now & Next' is on screen but inside the 5% overscan margin ([16,310][504,406])
- note: 'Back to video Back to video' is on screen but inside the 5% overscan margin ([16,378][504,474])
- note: 'Switch playlist Switch playlist' is on screen but inside the 5% overscan margin ([16,466][504,562])
- note: 'Add playlist Add playlist' is on screen but inside the 5% overscan margin ([16,534][504,630])
- note: 'Settings Settings' is on screen but inside the 5% overscan margin ([16,602][504,698])
- note: 'Sign out Sign out' is on screen but inside the 5% overscan margin ([16,670][504,766])
- note: 'Start over Start over' is on screen but inside the 5% overscan margin ([16,738][504,834])
- note: 'Restart app Restart app' is on screen but inside the 5% overscan margin ([16,806][504,902])
- note: 'Exit Exit' is on screen but inside the 5% overscan margin ([16,874][504,970])
- rail focus order: TV Guide TV Guide > Movies & Series Movies & Series > Recordings Recordings > Now & Next Now & Next > Back to video Back to video > Switch playlist Switch playlist > Add playlist Add playlist > Settings Settings > Sign out Sign out > Start over Start over > Restart app Restart app > Exit Exit
- ok: the Back panel opens, scrolls or fits, closes with one Back and returns focus to the same cell
- ok: Remove and confirm lead to the Welcome screen

Layout flags (4), for a person to look at:
- J27-06-playlist-options: focus highlight on 'Edit' is missing on the left, right side (cut off?)
- J27-07-remove-confirm: focus highlight on 'Cancel' is missing on the left, right side (cut off?)
- J27-08-welcome-after-remove: text overlaps text by 107x28 px: 'Watch free channels' and 'Playlist removed'
- J27-08-welcome-after-remove: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)

[J27-01-form-filled.png](J27-01-form-filled.png) [J27-02-guide-focus.png](J27-02-guide-focus.png) [J27-03-after-back.png](J27-03-after-back.png) [J27-04-rail-end.png](J27-04-rail-end.png) [J27-05-after-close.png](J27-05-after-close.png) [J27-06-playlist-options.png](J27-06-playlist-options.png) [J27-07-remove-confirm.png](J27-07-remove-confirm.png) [J27-08-welcome-after-remove.png](J27-08-welcome-after-remove.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
```
</details>

## J28 UI G3: no top text tab bar on the guide: PASS
Covers: UI review 01 G3. Took 126 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: no top tab bar (top-row labels found: [])
- focus path going Up: City Desk, CA | Harbour News HD, 5:00 PM > Favorites > Favorites
- ok: Up from the top row never reaches a tab bar (expected: the chips or the header)

Layout flags (1), for a person to look at:
- J28-03-top-of-guide: focus highlight on 'Favorites' is missing on the left, right side (cut off?)

[J28-01-form-filled.png](J28-01-form-filled.png) [J28-02-guide.png](J28-02-guide.png) [J28-03-top-of-guide.png](J28-03-top-of-guide.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
```
</details>

## J29 UI G4: at least 7 full guide rows, none cut under the ruler: PASS
Covers: UI review 01 G4. Took 130 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- top: ruler y 429-468, 7 full channel rows below it (['1', '2', '3', '4', '5', '6', '7']), partly hidden rows: []
- scrolled: ruler y 429-468, 7 full channel rows below it (['1', '2', '3', '4', '5', '6', '7']), partly hidden rows: []
- ok: 7 full rows and none cut under the ruler

[J29-01-form-filled.png](J29-01-form-filled.png) [J29-02-guide-top.png](J29-02-guide-top.png) [J29-03-guide-scrolled.png](J29-03-guide-scrolled.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
```
</details>
