# MatriArch TV release gate: INCOMPLETE

Layout flags on screenshots: 2 (listed under each journey)  
Build: matriarch-tv.apk sha256 6a8d95f16a8003f137e780c1720d6ba569baffbae2554d823a01091a241a1ac3, from a311bac, published 2026-12-10T17:41:19Z  
Signer: V2 Signer: certificate DN: O=humandx, CN=MatriArch TV; V2 Signer: certificate SHA-256 digest: 2a48c9abc06cce280394e976ba8b676e196874c15f6580a2b77254d14c834eca  
Journeys passed: 1 of 3  
App defects (FAIL): none  
Not tested (the gate could not finish them; not app defects): J05, J06  
Gate version: d968d8d, frozen for this run  
Gate self-test (focus a text box, type, reach a button, scroll): ok  
Time budget: 15 min per journey (J03 20 min, J04 20 min, J24 40 min, J25 20 min, J26 20 min, J27 20 min, J30 30 min, J31 20 min, J33 20 min, J36 20 min); run limit 90 min  
Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider over https (public certificate) and plain http. Typing uses the keyboard input a remote's keyboard or voice would. An emulator run does not replace one test on the real box.

| Journey | Result | Detail |
| --- | --- | --- |
| J05 M3U URL with XMLTV | NOT TESTED | M3U with a gzipped XMLTV: could not move focus to '^EPG|XMLTV' |
| J06 Stalker portal | NOT TESTED | registered MAC: could not move focus to 'MAC'; unregistered MAC: could not move focus to 'MAC' |
| J19 Free demo lineup plays real channels | PASS |  |

## J05 M3U URL with XMLTV: NOT TESTED
Covers: M3U URL; XMLTV .gz; I1 messy M3U. Took 343 s.

```
M3U with a gzipped XMLTV: could not move focus to '^EPG|XMLTV'
```

- -- M3U with a gzipped XMLTV
- Add playlist form open
- chose ^M3U URL$
- -- messy M3U (BOM, CRLF, broken lines, accents)
- Add playlist form open
- chose ^M3U URL$
- typed ^Name$: QA M3U
- typed ^Playlist URL$|^M3U URL$|^URL$: http://10.0.2.2:8080/m3u/messy.m3u
- pressed Add playlist
- ok: messy M3U (BOM, CRLF, broken lines, accents): imported without crashing (none)
- ok: the usable rows imported
- -- URL that returns a web page, not a playlist
- Add playlist form open
- chose ^M3U URL$
- typed ^Name$: QA M3U
- typed ^Playlist URL$|^M3U URL$|^URL$: http://10.0.2.2:8080/m3u/html.m3u
- pressed Add playlist
- message: Some details look wrong. Check the address.
- ok: URL that returns a web page, not a playlist: a clear message (Some details look wrong. Check the address.)
- ok: URL that returns a web page, not a playlist: the app stays open on the form
- last keys: down up down ok right ok down ok back down ok back down ok ok right ok down ok back down ok back down ok; focus ended on 'Add playlist' (96, 768, 536, 864)
- usability: left a text box with Up to reach '^EPG|XMLTV' in the other column

Layout flags (2), for a person to look at:
- J05-02-after-add: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)
- J05-03-end: focus highlight on 'Add playlist' is missing on the left, right side (cut off?)

[J05-01-messy.png](J05-01-messy.png) [J05-02-after-add.png](J05-02-after-add.png) [J05-03-end.png](J05-03-end.png)

<details><summary>Requests the app made</summary>

```
GET http://10.0.2.2:8080/m3u/messy.m3u -> 200 
GET http://10.0.2.2:8080/m3u/messy.m3u -> 200 
GET http://10.0.2.2:8080/stream/101.ts -> 200 live
GET http://10.0.2.2:8080/m3u/html.m3u -> 200 
```
</details>

## J06 Stalker portal: NOT TESTED
Covers: Stalker / MAG portal login. Took 200 s.

```
registered MAC: could not move focus to 'MAC'; unregistered MAC: could not move focus to 'MAC'
```

- -- registered MAC
- Add playlist form open
- chose ^Stalker portal$
- -- unregistered MAC
- Add playlist form open
- chose ^Stalker portal$
- last keys: ok right right ok down enter back up down up down up down up down up down up down up down up down up down; focus ended on 'Optional, such as Living room' (128, 389, 904, 485)
- usability: left a text box with Up to reach 'MAC' in the other column

[J06-01-end.png](J06-01-end.png)

## J19 Free demo lineup plays real channels: PASS
Covers: demo lineup. Took 122 s.

- on screen: All channels | Favorites | Recents | 5:58 PM | Focus on Africa | 5:30 PM – 6:00 PM | 2 min | 1 BBC News · News | A presentation of the biggest stories from all over Africa and around the world, led by the BBC team. | 5:00 PM | 5:30 PM | 6:30 PM | Now | 1 | BN | BBC News | Verified Live | Verified Li
- ok: the demo shows a real free lineup, not made-up placeholder channels
- ok: the guide opens on a live programme (focus is on: Focus on Africa, BBC News, 5:30 PM to 6:00 PM, live Focus on)
- picture change over 3 s: 135.91
- ok: a demo channel actually plays video in the guide preview
- picture change over 3 s: 142.85
- ok: the demo channel plays full screen
- picture change over 3 s: 109.42
- ok: Channel up plays the next demo channel
- ok: Back returns to the guide

[J19-01-demo-guide.png](J19-01-demo-guide.png) [J19-02-demo-preview-a.png](J19-02-demo-preview-a.png) [J19-03-demo-preview-b.png](J19-03-demo-preview-b.png) [J19-04-demo-full-a.png](J19-04-demo-full-a.png) [J19-05-demo-full-b.png](J19-05-demo-full-b.png) [J19-06-demo-chup-a.png](J19-06-demo-chup-a.png) [J19-07-demo-chup-b.png](J19-07-demo-chup-b.png)
