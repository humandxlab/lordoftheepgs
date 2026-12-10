# MatriArch TV release gate: INCOMPLETE

Layout flags on screenshots: 10 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 2 of 4  
App defects (FAIL): none  
Not tested (the gate could not finish them; not app defects): J13, J14  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J13 Search | NOT TESTED | no text box labelled 'Search|Channel|name' |
| J14 Movies and series | NOT TESTED | could not move focus to The Moth with the remote |
| J15 Recording | PASS |  |
| J16 EPG Wizard | PASS |  |

## J13 Search: NOT TESTED
Covers: Search channels. Took 137 s.

```
no text box labelled 'Search|Channel|name'
```

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- last keys: down down down down down ok ok down ok back down ok back enter back ok back down ok back down ok back left ok; focus ended on 'Search channels and programmes' (144, 54, 1776, 182)

Layout flags (1), for a person to look at:
- J13-02-end: focus highlight on 'Search channels and programmes' is missing on the right side (cut off?)

[J13-01-form-filled.png](J13-01-form-filled.png) [J13-02-end.png](J13-02-end.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/101.png -> 200 
```
</details>

## J14 Movies and series: NOT TESTED
Covers: VOD and series. Took 143 s.

```
could not move focus to The Moth with the remote
```

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: the provider's movies are listed
- last keys: back left ok ok ok down ok back down ok back enter back ok back down ok back down ok back left down down ok; focus ended on 'Movies  6' (96, 199, 696, 295)

[J14-01-form-filled.png](J14-01-form-filled.png) [J14-02-movies.png](J14-02-movies.png) [J14-03-end.png](J14-03-end.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_vod_categories -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_series_categories -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_vod_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_series -> 200 
GET http://10.0.2.2:8080/logos/202.png -> 200 
GET http://10.0.2.2:8080/logos/202.png -> 200 
GET http://10.0.2.2:8080/logos/203.png -> 200 
GET http://10.0.2.2:8080/logos/205.png -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_vod_info&vod_id=202 -> 200 
```
</details>

## J15 Recording: PASS
Covers: Record the live channel. Took 206 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: the recording shows in Recordings

Layout flags (2), for a person to look at:
- J15-02-recording: focus highlight on 'Record this programme' is missing on the left, right side (cut off?)
- J15-03-recordings-list: focus highlight on 'Browse the guide' is missing on the left, right side (cut off?)

[J15-01-form-filled.png](J15-01-form-filled.png) [J15-02-recording.png](J15-02-recording.png) [J15-03-recordings-list.png](J15-03-recordings-list.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
```
</details>

## J16 EPG Wizard: PASS
Covers: EPG Wizard. Took 217 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: the EPG Wizard runs through its steps with the remote

Layout flags (7), for a person to look at:
- J16-02-wizard-1: focus highlight on 'Next' is missing on the left, right side (cut off?)
- J16-03-wizard-2: focus highlight on 'Next' is missing on the left, right side (cut off?)
- J16-04-wizard-3: focus highlight on 'Accept' is missing on the left, right side (cut off?)
- J16-05-wizard-4: focus highlight on 'Next' is missing on the left, right side (cut off?)
- J16-06-wizard-5: focus highlight on 'Next' is missing on the left, right side (cut off?)
- J16-07-wizard-6: focus highlight on 'Next' is missing on the left, right side (cut off?)
- J16-08-wizard-7: focus highlight on 'Apply changes' is missing on the left, right side (cut off?)

[J16-01-form-filled.png](J16-01-form-filled.png) [J16-02-wizard-1.png](J16-02-wizard-1.png) [J16-03-wizard-2.png](J16-03-wizard-2.png) [J16-04-wizard-3.png](J16-04-wizard-3.png) [J16-05-wizard-4.png](J16-05-wizard-4.png) [J16-06-wizard-5.png](J16-06-wizard-5.png) [J16-07-wizard-6.png](J16-07-wizard-6.png) [J16-08-wizard-7.png](J16-08-wizard-7.png)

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
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
```
</details>
