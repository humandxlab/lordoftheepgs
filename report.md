# MatriArch TV release gate: PASS

Layout flags on screenshots: 40 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 1 of 1  
App defects (FAIL): none  
Not tested (the gate could not finish them; not app defects): none  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J03 Xtream server URL as people type it | PASS |  |

## J03 Xtream server URL as people type it: PASS
Covers: Xtream Codes login. Took 912 s.

- -- trailing slash: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: trailing slash: channels from the mock provider are on screen
- -- no https:// typed: matriarch-qa-mock.humandxlab.workers.dev/qa-mock
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: matriarch-qa-mock.humandxlab.workers.dev/qa-mock
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: no https:// typed: channels from the mock provider are on screen
- -- plain http with a port: http://10.0.2.2:8080
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: plain http with a port: channels from the mock provider are on screen
- -- server answers with a 301 redirect: http://10.0.2.2:8080/r
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080/r
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: server answers with a 301 redirect: channels from the mock provider are on screen
- -- https server that answers slowly (6 s): https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/slow
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/slow
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: https server that answers slowly (6 s): channels from the mock provider are on screen
- -- URL pasted with player_api.php on the end: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/player_api.php
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/player_api.php
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: URL pasted with player_api.php on the end: channels from the mock provider are on screen
- -- https panel that answers 401 to bad logins (like the real provider): https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/cf401
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/cf401
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: https panel that answers 401 to bad logins (like the real provider): channels from the mock provider are on screen
- -- http panel that answers 401 to bad logins: http://10.0.2.2:8080/cf401
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080/cf401
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: http panel that answers 401 to bad logins: channels from the mock provider are on screen

Layout flags (40), for a person to look at:
- J03-02-after-add: text overlaps text by 89x44 px: 'Preview starts with the channe' and 'Retry'
- J03-02-after-add: text overlaps text by 108x26 px: 'Favorites' and 'Couldn't play CA | Harbour New'
- J03-02-after-add: text overlaps text by 128x24 px: 'City Desk' and 'Next channel'
- J03-02-after-add: text overlaps text by 128x10 px: '6:00 PM – 7:00 PM' and 'Next channel'
- J03-02-after-add: text overlaps text by 81x10 px: '6:00 PM – 7:00 PM' and 'Back'
- J03-02-after-add: text overlaps text by 16x39 px: 'Headlines' and 'Playlist added'
- J03-02-after-add: text overlaps text by 57x39 px: 'Feature Hour' and 'Playlist added'
- J03-02-after-add: focus highlight on 'Retry' is missing on the left, right side (cut off?)
- J03-04-after-add: text overlaps text by 89x44 px: 'Preview starts with the channe' and 'Retry'
- J03-04-after-add: text overlaps text by 108x26 px: 'Favorites' and 'Couldn't play CA | Harbour New'
- J03-04-after-add: text overlaps text by 128x24 px: 'City Desk' and 'Next channel'
- J03-04-after-add: text overlaps text by 128x10 px: '6:00 PM – 7:00 PM' and 'Next channel'
- J03-04-after-add: text overlaps text by 81x10 px: '6:00 PM – 7:00 PM' and 'Back'
- J03-04-after-add: text overlaps text by 16x39 px: 'Headlines' and 'Playlist added'
- J03-04-after-add: text overlaps text by 57x39 px: 'Feature Hour' and 'Playlist added'
- J03-04-after-add: focus highlight on 'Retry' is missing on the left, right side (cut off?)
- J03-06-after-add: text overlaps text by 16x39 px: 'Headlines' and 'Playlist added'
- J03-06-after-add: text overlaps text by 57x39 px: 'Feature Hour' and 'Playlist added'
- J03-08-after-add: text overlaps text by 16x39 px: 'Headlines' and 'Playlist added'
- J03-08-after-add: text overlaps text by 57x39 px: 'Feature Hour' and 'Playlist added'
- J03-10-after-add: text overlaps text by 16x39 px: 'Headlines' and 'Playlist added'
- J03-10-after-add: text overlaps text by 57x39 px: 'Feature Hour' and 'Playlist added'
- J03-12-after-add: text overlaps text by 89x44 px: 'Preview starts with the channe' and 'Retry'
- J03-12-after-add: text overlaps text by 108x26 px: 'Favorites' and 'Couldn't play CA | Harbour New'
- J03-12-after-add: text overlaps text by 128x24 px: 'City Desk' and 'Next channel'
- J03-12-after-add: text overlaps text by 128x10 px: '6:00 PM – 7:00 PM' and 'Next channel'
- J03-12-after-add: text overlaps text by 81x10 px: '6:00 PM – 7:00 PM' and 'Back'
- J03-12-after-add: text overlaps text by 16x39 px: 'Headlines' and 'Playlist added'
- J03-12-after-add: text overlaps text by 57x39 px: 'Feature Hour' and 'Playlist added'
- J03-12-after-add: focus highlight on 'Retry' is missing on the left, right side (cut off?)
- J03-14-after-add: text overlaps text by 89x44 px: 'Preview starts with the channe' and 'Retry'
- J03-14-after-add: text overlaps text by 108x26 px: 'Favorites' and 'Couldn't play CA | Harbour New'
- J03-14-after-add: text overlaps text by 128x24 px: 'City Desk' and 'Next channel'
- J03-14-after-add: text overlaps text by 128x10 px: '6:00 PM – 7:00 PM' and 'Next channel'
- J03-14-after-add: text overlaps text by 81x10 px: '6:00 PM – 7:00 PM' and 'Back'
- J03-14-after-add: text overlaps text by 16x39 px: 'Headlines' and 'Playlist added'
- J03-14-after-add: text overlaps text by 57x39 px: 'Feature Hour' and 'Playlist added'
- J03-14-after-add: focus highlight on 'Retry' is missing on the left, right side (cut off?)
- J03-16-after-add: text overlaps text by 16x39 px: 'Headlines' and 'Playlist added'
- J03-16-after-add: text overlaps text by 57x39 px: 'Feature Hour' and 'Playlist added'

[J03-01-form-filled.png](J03-01-form-filled.png) [J03-02-after-add.png](J03-02-after-add.png) [J03-03-form-filled.png](J03-03-form-filled.png) [J03-04-after-add.png](J03-04-after-add.png) [J03-05-form-filled.png](J03-05-form-filled.png) [J03-06-after-add.png](J03-06-after-add.png) [J03-07-form-filled.png](J03-07-form-filled.png) [J03-08-after-add.png](J03-08-after-add.png) [J03-09-form-filled.png](J03-09-form-filled.png) [J03-10-after-add.png](J03-10-after-add.png) [J03-11-form-filled.png](J03-11-form-filled.png) [J03-12-after-add.png](J03-12-after-add.png) [J03-13-form-filled.png](J03-13-form-filled.png) [J03-14-after-add.png](J03-14-after-add.png) [J03-15-form-filled.png](J03-15-form-filled.png) [J03-16-after-add.png](J03-16-after-add.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/r/player_api.php?username=qa_user&password=*** -> 301 redirect
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/r/player_api.php?username=qa_user&password=*** -> 301 redirect
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/r/player_api.php?username=qa_user&password=***&action=get_live_streams -> 301 redirect
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/r/player_api.php?username=qa_user&password=***&action=get_live_categories -> 301 redirect
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/r/xmltv.php?username=qa_user&password=*** -> 301 redirect
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/r/live/qa_user/***/101.ts -> 301 redirect
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/cf401/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/cf401/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/cf401/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/cf401/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/cf401/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/cf401/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
```
</details>
