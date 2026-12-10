# MatriArch TV release gate: FAIL

Layout flags on screenshots: 4 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 0 of 1  
App defects (FAIL): J24  
Not tested (the gate could not finish them; not app defects): none  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J24 Layout: no cut-off focus or overlaps, all themes and text sizes | FAIL | 4 layout flags across themes and text sizes; first: ["J24-05-1.0-purple-add-playlist: focus highlight on 'Xtream Codes' is missing on the left, right side (cut off?)", "J24-09-1.0-teal-add-playlist: focus highlight on 'X |

## J24 Layout: no cut-off focus or overlaps, all themes and text sizes: FAIL
Covers: layout. Took 1366 s.

```
4 layout flags across themes and text sizes; first: ["J24-05-1.0-purple-add-playlist: focus highlight on 'Xtream Codes' is missing on the left, right side (cut off?)", "J24-09-1.0-teal-add-playlist: focus highlight on 'Xtream Codes' is missing on the left, right side (cut off?)", "J24-13-1.0-high-contrast-add-playlist: focus highlight on 'Xtream Codes' is missing on the left, right side (cut off?)"]
```

- -- system text size 1.0
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- theme purple
- theme teal
- theme high-contrast
- theme deep-blue
- theme light-lavender
- -- system text size 1.3
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- theme purple
- theme teal
- theme high-contrast
- theme deep-blue
- theme light-lavender

Layout flags (4), for a person to look at:
- J24-05-1.0-purple-add-playlist: focus highlight on 'Xtream Codes' is missing on the left, right side (cut off?)
- J24-09-1.0-teal-add-playlist: focus highlight on 'Xtream Codes' is missing on the left, right side (cut off?)
- J24-13-1.0-high-contrast-add-playlist: focus highlight on 'Xtream Codes' is missing on the left, right side (cut off?)
- J24-17-1.0-deep-blue-add-playlist: focus highlight on 'Xtream Codes' is missing on the left, right side (cut off?)

[J24-01-form-filled.png](J24-01-form-filled.png) [J24-02-1.0-purple-guide.png](J24-02-1.0-purple-guide.png) [J24-03-1.0-purple-channel-menu.png](J24-03-1.0-purple-channel-menu.png) [J24-04-1.0-purple-settings.png](J24-04-1.0-purple-settings.png) [J24-05-1.0-purple-add-playlist.png](J24-05-1.0-purple-add-playlist.png) [J24-06-1.0-teal-guide.png](J24-06-1.0-teal-guide.png) [J24-07-1.0-teal-channel-menu.png](J24-07-1.0-teal-channel-menu.png) [J24-08-1.0-teal-settings.png](J24-08-1.0-teal-settings.png) [J24-09-1.0-teal-add-playlist.png](J24-09-1.0-teal-add-playlist.png) [J24-10-1.0-high-contrast-guide.png](J24-10-1.0-high-contrast-guide.png) [J24-11-1.0-high-contrast-channel-menu.png](J24-11-1.0-high-contrast-channel-menu.png) [J24-12-1.0-high-contrast-settings.png](J24-12-1.0-high-contrast-settings.png) [J24-13-1.0-high-contrast-add-playlist.png](J24-13-1.0-high-contrast-add-playlist.png) [J24-14-1.0-deep-blue-guide.png](J24-14-1.0-deep-blue-guide.png) [J24-15-1.0-deep-blue-channel-menu.png](J24-15-1.0-deep-blue-channel-menu.png) [J24-16-1.0-deep-blue-settings.png](J24-16-1.0-deep-blue-settings.png) [J24-17-1.0-deep-blue-add-playlist.png](J24-17-1.0-deep-blue-add-playlist.png) [J24-18-1.0-light-lavender-guide.png](J24-18-1.0-light-lavender-guide.png) [J24-19-1.0-light-lavender-channel-menu.png](J24-19-1.0-light-lavender-channel-menu.png) [J24-20-1.0-light-lavender-settings.png](J24-20-1.0-light-lavender-settings.png) [J24-21-1.0-light-lavender-add-playlist.png](J24-21-1.0-light-lavender-add-playlist.png) [J24-22-form-filled.png](J24-22-form-filled.png) [J24-23-1.3-purple-guide.png](J24-23-1.3-purple-guide.png) [J24-24-1.3-purple-channel-menu.png](J24-24-1.3-purple-channel-menu.png) [J24-25-1.3-purple-settings.png](J24-25-1.3-purple-settings.png) [J24-26-1.3-purple-add-playlist.png](J24-26-1.3-purple-add-playlist.png) [J24-27-1.3-teal-guide.png](J24-27-1.3-teal-guide.png) [J24-28-1.3-teal-channel-menu.png](J24-28-1.3-teal-channel-menu.png) [J24-29-1.3-teal-settings.png](J24-29-1.3-teal-settings.png) [J24-30-1.3-teal-add-playlist.png](J24-30-1.3-teal-add-playlist.png) [J24-31-1.3-high-contrast-guide.png](J24-31-1.3-high-contrast-guide.png) [J24-32-1.3-high-contrast-channel-menu.png](J24-32-1.3-high-contrast-channel-menu.png) [J24-33-1.3-high-contrast-settings.png](J24-33-1.3-high-contrast-settings.png) [J24-34-1.3-high-contrast-add-playlist.png](J24-34-1.3-high-contrast-add-playlist.png) [J24-35-1.3-deep-blue-guide.png](J24-35-1.3-deep-blue-guide.png) [J24-36-1.3-deep-blue-channel-menu.png](J24-36-1.3-deep-blue-channel-menu.png) [J24-37-1.3-deep-blue-settings.png](J24-37-1.3-deep-blue-settings.png) [J24-38-1.3-deep-blue-add-playlist.png](J24-38-1.3-deep-blue-add-playlist.png) [J24-39-1.3-light-lavender-guide.png](J24-39-1.3-light-lavender-guide.png) [J24-40-1.3-light-lavender-channel-menu.png](J24-40-1.3-light-lavender-channel-menu.png) [J24-41-1.3-light-lavender-settings.png](J24-41-1.3-light-lavender-settings.png) [J24-42-1.3-light-lavender-add-playlist.png](J24-42-1.3-light-lavender-add-playlist.png) [J24-43-end.png](J24-43-end.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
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
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
```
</details>
