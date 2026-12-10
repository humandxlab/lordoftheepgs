# MatriArch TV release gate: INCOMPLETE

Layout flags on screenshots: 12 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 6 of 7  
App defects (FAIL): none  
Not tested (the gate could not finish them; not app defects): J37  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J00 Release key and version | PASS |  |
| J01 First run: Welcome screen and remote focus | PASS |  |
| J02 Xtream login with an https server URL (the case from the real box) | PASS |  |
| J08 Phone QR setup from Add playlist | PASS |  |
| J08b Phone QR setup from the Welcome screen | PASS |  |
| J22 Name reads MatriArch TV | PASS |  |
| J37 Arrow keys leave every text box on Add playlist | NOT TESTED | could not move focus to '^EPG|XMLTV' |

## J00 Release key and version: PASS
Covers: signing, updates. Took 0 s.

- signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV
V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca
- versionCode 146, last release none
- ok: the APK is signed with the release key (not the debug fallback)
- no earlier release recorded, so the versionCode check starts with this build

## J01 First run: Welcome screen and remote focus: PASS
Covers: first-run setup. Took 20 s.

- ok: remote reaches 'Add playlist' on Welcome
- ok: remote reaches 'Set up from your phone' on Welcome
- ok: remote reaches 'free channels|sample channels' on Welcome

Layout flags (1), for a person to look at:
- J01-01-welcome: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)

[J01-01-welcome.png](J01-01-welcome.png)

## J02 Xtream login with an https server URL (the case from the real box): PASS
Covers: Xtream Codes login. Took 114 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: Xtream with an https server URL: channels from the mock provider are on screen
- https server https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock keeps no request log; channels on screen are the evidence

Layout flags (7), for a person to look at:
- J02-02-after-add: text overlaps text by 85x42 px: 'Preview starts with the channe' and 'Retry'
- J02-02-after-add: text overlaps text by 108x26 px: 'Favorites' and 'Couldn't play CA | Harbour New'
- J02-02-after-add: text overlaps text by 128x24 px: 'City Desk' and 'Next channel'
- J02-02-after-add: text overlaps text by 128x10 px: '5:00 PM – 6:00 PM' and 'Next channel'
- J02-02-after-add: text overlaps text by 81x10 px: '5:00 PM – 6:00 PM' and 'Back'
- J02-02-after-add: text overlaps text by 24x39 px: 'Headlines' and 'Playlist added'
- J02-02-after-add: text overlaps text by 49x39 px: 'Feature Hour' and 'Playlist added'

[J02-01-form-filled.png](J02-01-form-filled.png) [J02-02-after-add.png](J02-02-after-add.png)

## J08 Phone QR setup from Add playlist: PASS
Covers: Add a playlist from a phone by QR code. Took 48 s.

- Add playlist form open
- chose ^Xtream Codes$
- QR code opens https://matriarch.humandx.ca/pair?c=875PK25S#k=MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEYduXmz4YViUwVp5ihXvmNzKrrb-Gy9Lnbf8b-nZos9JbmK0dQGY7mXaVycj2P9XsTm69UonmdYyjqL-opqcl7g
- phone filled: ['selected Xtream Codes (server, username, password)', 'password -> password   password  Password', 'username -> username     Username', 'server -> server https://iptv.humandx.ca    Server address', 'clicked Send to TV']
- phone page problems: ['console error: Loading the script \'https://static.cloudflareinsights.com/beacon.min.js/vce701823e78c4301a35b7e07294d87301792088814092\' violates the following Content Security Policy directive: "script-src \'self\'". Note that \'script-src-elem\' was not explicitly set, so \'script-src\' is used as a fallback. The action has been blocked.', "no field for name; fields: [' server https://iptv.humandx.ca    Server address', ' username     Username', ' password   password  Password', ' epg     Guide (EPG) link optional']"]
- phone page after sending: Sign in to MatriArch TV

Code on your TV: 875P-K25S

Your details are encrypted on this phone and can only be read by your TV.

Sent. Your TV will sign in withi
- ok: the TV loaded channels from the phone's login and stayed open

Layout flags (1), for a person to look at:
- J08-01-qr: focus highlight on 'Cancel' is missing on the left, right side (cut off?)

[J08-01-qr.png](J08-01-qr.png) [J08-phone-1.png](J08-phone-1.png) [J08-phone-2.png](J08-phone-2.png) [J08-phone-3.png](J08-phone-3.png) [J08-05-tv-after-phone.png](J08-05-tv-after-phone.png)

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
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
```
</details>

## J08b Phone QR setup from the Welcome screen: PASS
Covers: Add a playlist from a phone by QR code. Took 30 s.

- QR code opens https://matriarch.humandx.ca/pair?c=JX4VY3NG#k=MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEVBOGYjou1hSgtqgZQWeNYPGtiHmkcFkiqFL5N0rfLZq7RQ3vX7NIT0OZ7-4vOKnn2ktvm65xIb0cUV51uab1kQ
- phone filled: ['selected Xtream Codes (server, username, password)', 'password -> password   password  Password', 'username -> username     Username', 'server -> server https://iptv.humandx.ca    Server address', 'clicked Send to TV']
- phone page problems: ['console error: Loading the script \'https://static.cloudflareinsights.com/beacon.min.js/vce701823e78c4301a35b7e07294d87301792088814092\' violates the following Content Security Policy directive: "script-src \'self\'". Note that \'script-src-elem\' was not explicitly set, so \'script-src\' is used as a fallback. The action has been blocked.', "no field for name; fields: [' server https://iptv.humandx.ca    Server address', ' username     Username', ' password   password  Password', ' epg     Guide (EPG) link optional']"]
- phone page after sending: Sign in to MatriArch TV

Code on your TV: JX4V-Y3NG

Your details are encrypted on this phone and can only be read by your TV.

Sent. Your TV will sign in withi
- ok: the TV loaded channels from the phone's login and stayed open

Layout flags (1), for a person to look at:
- J08b-01-qr: focus highlight on 'Cancel' is missing on the left, right side (cut off?)

[J08b-01-qr.png](J08b-01-qr.png) [J08b-phone-1.png](J08b-phone-1.png) [J08b-phone-2.png](J08b-phone-2.png) [J08b-phone-3.png](J08b-phone-3.png) [J08b-05-tv-after-phone.png](J08b-05-tv-after-phone.png)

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
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/101.png -> 200 
```
</details>

## J22 Name reads MatriArch TV: PASS
Covers: branding. Took 17 s.

- launcher name from the APK: MatriArch TV
- ok: the Welcome screen says MatriArch TV
- ok: no old names or wrong capitalisation on Welcome
- ok: the launcher name is MatriArch TV (APK says MatriArch TV)
- the moth logo is checked by eye from the welcome and launcher screenshots

Layout flags (2), for a person to look at:
- J22-01-welcome-brand: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)
- J22-02-launcher-banner: controls overlap by 8x104 px: 'There is 1 system notification 1' and 'Settings'

[J22-01-welcome-brand.png](J22-01-welcome-brand.png) [J22-02-launcher-banner.png](J22-02-launcher-banner.png)

## J37 Arrow keys leave every text box on Add playlist: NOT TESTED
Covers: remote focus on forms. Took 151 s.

```
could not move focus to '^EPG|XMLTV'
```

- Add playlist form open
- chose ^M3U URL$
- typed ^Name$: qa
- M3U URL / ^Name$: left the box with down
- typed ^Playlist URL$|^M3U URL$|^URL$: qa
- M3U URL / ^Playlist URL$|^M3U URL$|^URL$: left the box with down
- last keys: ok back down up enter back up up down up down up down up down up down up down up down up down up down; focus ended on 'qa' (128, 389, 904, 485)
- usability: left a text box with Up to reach '^EPG|XMLTV' in the other column

[J37-01-end.png](J37-01-end.png)
