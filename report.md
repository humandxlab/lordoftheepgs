# MatriArch TV release gate: INCOMPLETE

Layout flags on screenshots: 8 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 1 of 2  
App defects (FAIL): none  
Not tested (the gate could not finish them; not app defects): J07  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J04 Xtream logins that should fail clearly | PASS |  |
| J07 Local .m3u file through the file browser | NOT TESTED | the file browser opened but the driver could not reach the playlist in Download (app or driver: unproven) |

## J04 Xtream logins that should fail clearly: PASS
Covers: Xtream Codes login. Took 825 s.

- -- wrong password
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock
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
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/cf401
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
- -- expired account
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock
- typed Username: qa_expired
- typed Password: ***
- pressed Add playlist
- message: qa_expired   This account has expired (it ended Nov 14, 2023). Renew it with your provider, then add it again.
- ok: expired account: a clear message (qa_expired   This account has expired (it ended Nov 14, 2023). Renew it with your provider, then add it again.)
- ok: expired account: the app stays open on the form
- -- account blocked (HTTP 403)
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock
- typed Username: qa_403
- typed Password: ***
- pressed Add playlist
- message: The server refused access (HTTP 403). Check the username and password. If they're right, the server may be blocking apps.
- ok: account blocked (HTTP 403): a clear message (The server refused access (HTTP 403). Check the username and password. If they're right, the server may be blocking apps)
- ok: account blocked (HTTP 403): the app stays open on the form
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
- -- server that never answers (45 s)
- Add playlist form open
- chose ^Xtream Codes$
- typed ^Name$: QA Xtream
- typed Server URL: https://matriarch-qa-mock.humandxlab.workers.dev/qa-mock/veryslow
- typed Username: qa_user
- typed Password: ***
- pressed Add playlist
- message: That server took too long to answer. Try again, or check the address and port.
- ok: server that never answers (45 s): a clear message (That server took too long to answer. Try again, or check the address and port.)
- ok: server that never answers (45 s): the app stays open on the form

Layout flags (7), for a person to look at:
- J04-02-after-add: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)
- J04-04-after-add: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)
- J04-06-after-add: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)
- J04-08-after-add: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)
- J04-10-after-add: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)
- J04-12-after-add: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)
- J04-14-after-add: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)

[J04-01-form-filled.png](J04-01-form-filled.png) [J04-02-after-add.png](J04-02-after-add.png) [J04-03-form-filled.png](J04-03-form-filled.png) [J04-04-after-add.png](J04-04-after-add.png) [J04-05-form-filled.png](J04-05-form-filled.png) [J04-06-after-add.png](J04-06-after-add.png) [J04-07-form-filled.png](J04-07-form-filled.png) [J04-08-after-add.png](J04-08-after-add.png) [J04-09-form-filled.png](J04-09-form-filled.png) [J04-10-after-add.png](J04-10-after-add.png) [J04-11-form-filled.png](J04-11-form-filled.png) [J04-12-after-add.png](J04-12-after-add.png) [J04-13-form-filled.png](J04-13-form-filled.png) [J04-14-after-add.png](J04-14-after-add.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/cf401/player_api.php?username=qa_user&password=*** -> 401 
```
</details>

## J07 Local .m3u file through the file browser: NOT TESTED
Covers: local .m3u file. Took 283 s.

```
the file browser opened but the driver could not reach the playlist in Download (app or driver: unproven)
```

- Add playlist form open
- chose ^Local file$
- last keys: ok ok down ok back down ok back enter back ok back down ok back down ok ok right right right ok down ok ok; focus ended on '.. (up)' (96, 307, 1824, 403)

Layout flags (1), for a person to look at:
- J07-01-local-tab: focus highlight on 'Local file' is missing on the left, right side (cut off?)

[J07-01-local-tab.png](J07-01-local-tab.png) [J07-02-file-browser.png](J07-02-file-browser.png) [J07-03-end.png](J07-03-end.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/m3u/playlist.m3u -> 200 
```
</details>
