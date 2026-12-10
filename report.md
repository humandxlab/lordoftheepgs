# MatriArch TV release gate: FAIL

Layout flags on screenshots: 2 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 3 of 4  
App defects (FAIL): J33  
Not tested (the gate could not finish them; not app defects): none  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J33 UI G8: no clipped words, last Menu and Settings items visible | FAIL | layout check flagged: ["J33-05-player-menu: focus highlight on '⌕ Search' is missing on the top side (cut off?)", "J33-06-player-menu-end: focus highlight on '⏻ Exit' is missing on the top side (cut off?)"] |
| J34 UI G9: guide header follows the focused cell | PASS |  |
| J35 UI G10: Movies hero follows focus; groups column | PASS |  |
| J36 UI G11: guide at 150% text size | PASS |  |

## J33 UI G8: no clipped words, last Menu and Settings items visible: FAIL
Covers: UI review 01 G8. Took 335 s.

```
layout check flagged: ["J33-05-player-menu: focus highlight on '⌕ Search' is missing on the top side (cut off?)", "J33-06-player-menu-end: focus highlight on '⏻ Exit' is missing on the top side (cut off?)"]
```

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- LOOK: light-no-listings screenshot: the first letter 'L' of 'Listings unavailable' and the focus outline are fully drawn on the left side
- player menu end: focused '⏻ Exit' at [1491,808][1824,994]
- Settings list end: focused 'Channels' at [96,346][656,442]

Layout flags (2), for a person to look at:
- J33-05-player-menu: focus highlight on '⌕ Search' is missing on the top side (cut off?)
- J33-06-player-menu-end: focus highlight on '⏻ Exit' is missing on the top side (cut off?)

[J33-01-form-filled.png](J33-01-form-filled.png) [J33-02-light-no-listings.png](J33-02-light-no-listings.png) [J33-03-fullscreen-a.png](J33-03-fullscreen-a.png) [J33-04-fullscreen-b.png](J33-04-fullscreen-b.png) [J33-05-player-menu.png](J33-05-player-menu.png) [J33-06-player-menu-end.png](J33-06-player-menu-end.png) [J33-07-settings-end.png](J33-07-settings-end.png) [J33-08-end.png](J33-08-end.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
```
</details>

## J34 UI G9: guide header follows the focused cell: PASS
Covers: UI review 01 G9. Took 124 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- focused live cell 'City Desk'; header nodes with that title: ['City Desk', 'City Desk: a QA listing on harbour.news.']
- LOOK: live-cell screenshot: the header has a progress bar (not exposed in the accessibility tree)
- timing limit: uiautomator cannot measure 100 ms; the header is read after Right with a 0.3 s wait plus the dump time
- after Right: focused 'Late Edition', header nodes: ['Late Edition', 'Late Edition: a QA listing on harbour.ne']
- ok: the header follows the focused cell with minutes left and no false 'Listings unavailable'

[J34-01-form-filled.png](J34-01-form-filled.png) [J34-02-live-cell.png](J34-02-live-cell.png) [J34-03-after-right.png](J34-03-after-right.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
```
</details>

## J35 UI G10: Movies hero follows focus; groups column: PASS
Covers: UI review 01 G10. Took 156 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- Right x1: focus 'Northern Arch (2022) NA', hero texts ['6.4', '7.7', '8.0', 'Movie · 2022', 'Movies', 'Northern Arch (2022)']
- Right x2: focus 'Quiet Grid (2020) QG', hero texts ['6.4', '7.7', '8.0', 'Movie · 2020', 'Movies', 'Quiet Grid (2020)']
- LOOK: poster-2 / poster-3 screenshots: the hero follows the focused poster and poster tiles carry rating chips
- Left: focus on 'Movies  6' left of the posters
- LOOK: groups-column screenshot: a groups column is shown beside the rail and the posters

[J35-01-form-filled.png](J35-01-form-filled.png) [J35-02-movies.png](J35-02-movies.png) [J35-03-poster-2.png](J35-03-poster-2.png) [J35-04-poster-3.png](J35-04-poster-3.png) [J35-05-groups-column.png](J35-05-groups-column.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_vod_categories -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_series_categories -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_vod_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_series -> 200 
GET http://10.0.2.2:8080/logos/202.png -> 200 
GET http://10.0.2.2:8080/logos/202.png -> 200 
GET http://10.0.2.2:8080/logos/203.png -> 200 
GET http://10.0.2.2:8080/logos/205.png -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_vod_info&vod_id=202 -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_vod_info&vod_id=203 -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_vod_info&vod_id=205 -> 200 
```
</details>

## J36 UI G11: guide at 150% text size: PASS
Covers: UI review 01 G11. Took 190 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- text size set with the app's own Text size setting (150%)
- 6 full rows at 150%: ['1', '2', '3', '4', '5', '6']; partly hidden: []
- text node heights at 150%: median 58 px
- ok: nothing is clipped and at least 5 rows are visible at 150% text

[J36-01-form-filled.png](J36-01-form-filled.png) [J36-02-guide-150.png](J36-02-guide-150.png) [J36-03-channel-menu-150.png](J36-03-channel-menu-150.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
```
</details>
