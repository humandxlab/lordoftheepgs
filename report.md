# MatriArch TV release gate: PASS

Layout flags on screenshots: 2 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 5 of 5  
App defects (FAIL): none  
Not tested (the gate could not finish them; not app defects): none  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J17 Restart keeps the playlist | PASS |  |
| J18 Settings sections | PASS |  |
| J20 Colour themes and contrast | PASS |  |
| J21 Channel logos: fallback, inversion, hide | PASS |  |
| J23 Update in place keeps everything | PASS |  |

## J17 Restart keeps the playlist: PASS
Covers: Last channel on app start. Took 133 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: after a restart the app does not ask to set up again
- ok: after a restart the playlist and channels are still there

[J17-01-form-filled.png](J17-01-form-filled.png) [J17-02-relaunch.png](J17-02-relaunch.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
```
</details>

## J18 Settings sections: PASS
Covers: Settings. Took 215 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: Settings > Playlists lists the added playlist

[J18-01-form-filled.png](J18-01-form-filled.png) [J18-02-playlists.png](J18-02-playlists.png) [J18-03-tv-guide.png](J18-03-tv-guide.png) [J18-04-appearance.png](J18-04-appearance.png) [J18-05-playback.png](J18-05-playback.png) [J18-06-channels.png](J18-06-channels.png) [J18-07-recordings.png](J18-07-recordings.png) [J18-08-parental-control.png](J18-08-parental-control.png) [J18-09-remote-buttons.png](J18-09-remote-buttons.png) [J18-10-backup-and-restore.png](J18-10-backup-and-restore.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
```
</details>

## J20 Colour themes and contrast: PASS
Covers: themes, custom colours. Took 457 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- theme list shows: Colour theme | Teal | High contrast | Deep blue | Light lavender | Light daylight | Custom | Purple | Cancel
- Purple: 61 labels measured, worst (4.17, '1')
- Teal: 61 labels measured, worst (4.09, '1')
- High contrast: 60 labels measured, worst (5.58, '1')
- Deep blue: 60 labels measured, worst (3.66, '1')
- Light lavender: 60 labels measured, worst (3.96, '1')
- ok: a Custom colour option is offered
- themes found: ['Purple', 'Teal', 'High contrast', 'Deep blue', 'Light lavender']

Layout flags (1), for a person to look at:
- J20-02-theme-list: focus highlight on 'Purple' is missing on the left, right side (cut off?)

[J20-01-form-filled.png](J20-01-form-filled.png) [J20-02-theme-list.png](J20-02-theme-list.png) [J20-03-guide-purple.png](J20-03-guide-purple.png) [J20-04-guide-teal.png](J20-04-guide-teal.png) [J20-05-guide-high-contrast.png](J20-05-guide-high-contrast.png) [J20-06-guide-deep-blue.png](J20-06-guide-deep-blue.png) [J20-07-guide-light-lavender.png](J20-07-guide-light-lavender.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/103.png -> 404 
```
</details>

## J21 Channel logos: fallback, inversion, hide: PASS
Covers: logos. Took 196 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ^1$ (black logo on a dark guide): logo area contrast 16.37
- ^2$ (white logo): logo area contrast 16.37
- ^3$ (missing logo, needs a fallback badge): logo area contrast 7.32
- after turning logos off, logo area contrast None

[J21-01-form-filled.png](J21-01-form-filled.png) [J21-02-guide-logos.png](J21-02-guide-logos.png) [J21-03-logo-toggle.png](J21-03-logo-toggle.png) [J21-04-guide-no-logos.png](J21-04-guide-no-logos.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET http://10.0.2.2:8080/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET http://10.0.2.2:8080/xmltv.php?username=qa_user&password=*** -> 200 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
GET http://10.0.2.2:8080/logos/105.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/104.png -> 200 
GET http://10.0.2.2:8080/logos/106.png -> 200 
```
</details>

## J23 Update in place keeps everything: PASS
Covers: updates. Took 250 s.

- ok: the previous release installs
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Upgrade
- typed Server URL: http://10.0.2.2:8080
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- added a favourite: True
- chose theme: Teal
- ok: the new build installs over the old one (Performing Streamed Install
Success)
- ok: after the update the app does not ask to set up again
- ok: the playlist and channels are kept
- ok: the favourite is kept
- ok: the Teal theme is kept

Layout flags (1), for a person to look at:
- J23-03-theme-after-update: focus highlight on 'Teal' is missing on the left, right side (cut off?)

[J23-01-before-update.png](J23-01-before-update.png) [J23-02-after-update.png](J23-02-after-update.png) [J23-03-theme-after-update.png](J23-03-theme-after-update.png)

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
GET http://10.0.2.2:8080/logos/102.png -> 200 
GET http://10.0.2.2:8080/logos/101.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/logos/106.png -> 200 
GET http://10.0.2.2:8080/logos/107.png -> 200 
GET http://10.0.2.2:8080/logos/103.png -> 404 
GET http://10.0.2.2:8080/live/qa_user/***/101.ts -> 200 live
```
</details>
