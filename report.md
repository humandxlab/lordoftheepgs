# MatriArch TV release gate: FAIL

Build: matriarch-tv.apk sha256 1e2cc5382d465f4bf94221568b9b7c5ddbe34ac00f51de08ad520900b8d3fe94, live on the download site  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 3 of 4  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J01 First run: Welcome screen and remote focus | PASS |  |
| J04 Xtream logins that should fail clearly | PASS |  |
| J10 Catch-up from a past airing | FAIL | a past airing on an archive channel plays through the provider's catch-up |
| J18 Settings sections | PASS |  |

## J01 First run: Welcome screen and remote focus: PASS
Covers: first-run setup. Took 23 s.

- ok: remote reaches 'Add playlist' on Welcome
- ok: remote reaches 'Set up from your phone' on Welcome
- ok: remote reaches 'free channels|sample channels' on Welcome

[J01-01-welcome.png](J01-01-welcome.png)

## J04 Xtream logins that should fail clearly: PASS
Covers: Xtream Codes login. Took 495 s.

- -- wrong password
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://occupations-influence-scholarships-cloth.trycloudflare.com
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- message: The provider rejected this login. Check the username and password.
- ok: wrong password: a clear message (The provider rejected this login. Check the username and password.)
- ok: wrong password: the app stays open on the form
- -- wrong password on an https panel that answers HTTP 401 (like the real provider)
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://occupations-influence-scholarships-cloth.trycloudflare.com/cf401
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- message: The provider rejected this login (HTTP 401). Check the username and password, including capitals.
- ok: wrong password on an https panel that answers HTTP 401 (like the real provider): a clear message (The provider rejected this login (HTTP 401). Check the username and password, including capitals.)
- ok: wrong password on an https panel that answers HTTP 401 (like the real provider): the app stays open on the form
- -- wrong password on an http panel that answers HTTP 401
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:8080/cf401
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- message: The provider rejected this login (HTTP 401). Check the username and password, including capitals.
- ok: wrong password on an http panel that answers HTTP 401: a clear message (The provider rejected this login (HTTP 401). Check the username and password, including capitals.)
- ok: wrong password on an http panel that answers HTTP 401: the app stays open on the form
- -- server that does not exist
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: http://10.0.2.2:9
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- message: That server turned the connection away. Check the port, or try http:// instead of https://.
- ok: server that does not exist: a clear message (That server turned the connection away. Check the port, or try http:// instead of https://.)
- ok: server that does not exist: the app stays open on the form

[J04-01-form-filled.png](J04-01-form-filled.png) [J04-02-after-add.png](J04-02-after-add.png) [J04-03-form-filled.png](J04-03-form-filled.png) [J04-04-after-add.png](J04-04-after-add.png) [J04-05-form-filled.png](J04-05-form-filled.png) [J04-06-after-add.png](J04-06-after-add.png) [J04-07-form-filled.png](J04-07-form-filled.png) [J04-08-after-add.png](J04-08-after-add.png)

<details><summary>Requests the app made</summary>

```
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/player_api.php?username=qa_user&password=*** -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/cf401/player_api.php?username=qa_user&password=*** -> 401 
GET http://10.0.2.2:8080/cf401/player_api.php?username=qa_user&password=*** -> 401 
```
</details>

## J10 Catch-up from a past airing: FAIL
Covers: C1, C2 catch-up. Took 141 s.

```
a past airing on an archive channel plays through the provider's catch-up
```

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://occupations-influence-scholarships-cloth.trycloudflare.com
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: the airing before the live one is marked Catch-up

[J10-01-form-filled.png](J10-01-form-filled.png) [J10-02-past-airing.png](J10-02-past-airing.png) [J10-03-after-ok.png](J10-03-after-ok.png) [J10-04-catchup.png](J10-04-catchup.png) [J10-05-end.png](J10-05-end.png)

<details><summary>Requests the app made</summary>

```
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/player_api.php?username=qa_user&password=*** -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/player_api.php?username=qa_user&password=*** -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/xmltv.php?username=qa_user&password=*** -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/102.png -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/103.png -> 404 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/101.png -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/104.png -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/105.png -> 200 
```
</details>

## J18 Settings sections: PASS
Covers: Settings. Took 214 s.

- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://occupations-influence-scholarships-cloth.trycloudflare.com
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- ok: Settings > Playlists lists the added playlist

[J18-01-form-filled.png](J18-01-form-filled.png) [J18-02-playlists.png](J18-02-playlists.png) [J18-03-tv-guide.png](J18-03-tv-guide.png) [J18-04-appearance.png](J18-04-appearance.png) [J18-05-playback.png](J18-05-playback.png) [J18-06-channels.png](J18-06-channels.png) [J18-07-recordings.png](J18-07-recordings.png) [J18-08-parental-control.png](J18-08-parental-control.png) [J18-09-remote-buttons.png](J18-09-remote-buttons.png) [J18-10-backup-and-restore.png](J18-10-backup-and-restore.png)

<details><summary>Requests the app made</summary>

```
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/player_api.php?username=qa_user&password=*** -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/player_api.php?username=qa_user&password=*** -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/player_api.php?username=qa_user&password=***&action=get_live_streams -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/player_api.php?username=qa_user&password=***&action=get_live_categories -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/xmltv.php?username=qa_user&password=*** -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/105.png -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/103.png -> 404 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/102.png -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/104.png -> 200 
GET https://occupations-influence-scholarships-cloth.trycloudflare.com/logos/101.png -> 200 
```
</details>
