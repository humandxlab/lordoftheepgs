# MatriArch TV release gate: PASS

Layout flags on screenshots: 2 (listed under each journey)  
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
| J25 Big provider: 15,000 channels, 170 MB guide, 2 GB box | PASS |  |

## J25 Big provider: 15,000 channels, 170 MB guide, 2 GB box: PASS
Covers: scale, memory. Took 444 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080/big
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: the 15,000-channel lineup loaded
- pressed 232 keys over 5 minutes; app memory 388 MB
- guide data requests: ['big xmltv: 173 MB']
- ok: no crash, out-of-memory or not-responding while the big guide imported and scrolled ([])
- ok: the app is still open on the guide after 5 minutes

Layout flags (2), for a person to look at:
- J25-02-after-add: text overlaps text by 202x39 px: 'Listings unavailable' and 'Playlist added'
- J25-04-scroll-06: focus highlight on 'Late Edition, CA | Channel 40 HD, 4:00 P' is missing on the left, right side (cut off?)

[J25-01-form-filled.png](J25-01-form-filled.png) [J25-02-after-add.png](J25-02-after-add.png) [J25-03-scroll-01.png](J25-03-scroll-01.png) [J25-04-scroll-06.png](J25-04-scroll-06.png) [J25-05-scroll-11.png](J25-05-scroll-11.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/big/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/big/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/big/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/big/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/big/xmltv.php?username=qa_user&password=*** -> 200 big xmltv: 173 MB
GET http://10.0.2.2:8080/big/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/108.png -> 200 
GET http://10.0.2.2:8080/logos/109.png -> 200 
GET http://10.0.2.2:8080/logos/110.png -> 200 
GET http://10.0.2.2:8080/logos/10000.png -> 200 
GET http://10.0.2.2:8080/logos/10001.png -> 200 
GET http://10.0.2.2:8080/logos/10002.png -> 200 
GET http://10.0.2.2:8080/logos/10003.png -> 200 
GET http://10.0.2.2:8080/logos/10004.png -> 200 
GET http://10.0.2.2:8080/logos/10005.png -> 200 
GET http://10.0.2.2:8080/logos/10006.png -> 200 
GET http://10.0.2.2:8080/logos/10007.png -> 200 
GET http://10.0.2.2:8080/logos/10008.png -> 200 
GET http://10.0.2.2:8080/logos/10009.png -> 200 
GET http://10.0.2.2:8080/logos/10010.png -> 200 
GET http://10.0.2.2:8080/logos/10011.png -> 200 
GET http://10.0.2.2:8080/logos/10012.png -> 200 
GET http://10.0.2.2:8080/logos/10013.png -> 200 
GET http://10.0.2.2:8080/logos/10014.png -> 200 
GET http://10.0.2.2:8080/logos/10015.png -> 200 
GET http://10.0.2.2:8080/logos/10016.png -> 200 
GET http://10.0.2.2:8080/logos/10017.png -> 200 
GET http://10.0.2.2:8080/logos/10018.png -> 200 
GET http://10.0.2.2:8080/logos/10019.png -> 200 
GET http://10.0.2.2:8080/logos/10020.png -> 200 
GET http://10.0.2.2:8080/logos/10021.png -> 200 
GET http://10.0.2.2:8080/logos/10022.png -> 200 
GET http://10.0.2.2:8080/logos/10023.png -> 200 
GET http://10.0.2.2:8080/logos/10024.png -> 200 
GET http://10.0.2.2:8080/logos/10025.png -> 200 
GET http://10.0.2.2:8080/logos/10026.png -> 200 
GET http://10.0.2.2:8080/logos/10027.png -> 200 
GET http://10.0.2.2:8080/logos/10028.png -> 200 
GET http://10.0.2.2:8080/logos/10029.png -> 200 
GET http://10.0.2.2:8080/logos/10030.png -> 200 
GET http://10.0.2.2:8080/logos/10031.png -> 200 
GET http://10.0.2.2:8080/logos/10032.png -> 200 
GET http://10.0.2.2:8080/logos/10033.png -> 200 
GET http://10.0.2.2:8080/logos/10034.png -> 200 
GET http://10.0.2.2:8080/logos/10035.png -> 200 
GET http://10.0.2.2:8080/logos/10036.png -> 200 
GET http://10.0.2.2:8080/logos/10037.png -> 200 
GET http://10.0.2.2:8080/logos/10038.png -> 200 
GET http://10.0.2.2:8080/logos/10039.png -> 200 
GET http://10.0.2.2:8080/logos/10040.png -> 200 
GET http://10.0.2.2:8080/logos/10041.png -> 200 
GET http://10.0.2.2:8080/logos/10042.png -> 200 
GET http://10.0.2.2:8080/logos/10043.png -> 200 
```
</details>
