package com.lordoftheepgs.core.pairing

internal object PairingPages {

    fun escape(s: String): String = buildString(s.length) {
        for (c in s) when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(c)
        }
    }

    private const val STYLE = """
*{box-sizing:border-box}
body{margin:0;background:#0E0A16;color:#F1EDF7;font:16px/1.45 system-ui,sans-serif}
main{max-width:480px;margin:0 auto;padding:24px 16px 40px}
h1{font-size:24px;margin:8px 0 4px}
p.note{color:#A78BFA;margin:0 0 20px}
form,.card{background:#1C1529;border-radius:16px;padding:16px}
label{display:block;margin:14px 0 6px;font-size:14px;color:#F1EDF7}
input,select,textarea{width:100%;padding:12px;font-size:16px;border-radius:10px;border:1px solid #3B2D5C;background:#0E0A16;color:#F1EDF7}
input:focus,select:focus,textarea:focus{outline:2px solid #A78BFA;border-color:#A78BFA}
button{margin-top:20px;width:100%;padding:14px;font-size:17px;font-weight:600;border:0;border-radius:12px;background:#7C3AED;color:#fff}
.err{background:#2A1740;border:1px solid #A78BFA;border-radius:10px;padding:10px;margin-bottom:12px}
textarea{min-height:90px;font:13px/1.3 monospace}
.hint{font-size:13px;color:#A78BFA}
"""

    fun form(code: String, error: String? = null): String {
        val err = if (error != null) "<div class=\"err\" role=\"alert\">${escape(error)}</div>" else ""
        return """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Set up your TV</title><style>$STYLE</style></head>
<body><main>
<h1>Set up your TV</h1>
<p class="note">This goes straight to your TV on your home network.</p>
$err
<form method="post" action="/s/${escape(code)}" autocomplete="off">
<label for="type">Playlist type</label>
<select id="type" name="type">
<option value="xtream">Xtream login</option>
<option value="m3u">M3U URL</option>
<option value="stalker">Stalker portal</option>
</select>
<div data-for="xtream">
<label for="server">Server</label>
<input id="server" name="server" type="url" inputmode="url" placeholder="http://example.com:8080">
<label for="username">Username</label>
<input id="username" name="username" autocapitalize="none" autocorrect="off">
<label for="password">Password</label>
<input id="password" name="password" type="password" autocapitalize="none">
</div>
<div data-for="m3u">
<label for="m3u">M3U URL</label>
<input id="m3u" name="m3u" type="url" inputmode="url" placeholder="http://example.com/list.m3u">
</div>
<div data-for="stalker">
<label for="portal">Portal URL</label>
<input id="portal" name="portal" type="url" inputmode="url" placeholder="http://portal.example.com/c/">
<label for="mac">MAC address</label>
<input id="mac" name="mac" autocapitalize="characters" placeholder="00:1A:79:00:00:00">
</div>
<label for="epg">EPG URL (optional)</label>
<input id="epg" name="epg" type="url" inputmode="url" placeholder="http://example.com/guide.xml">
<label for="rules">Cleanup rules (optional)</label>
<input id="rulesFile" type="file" accept=".json,application/json">
<textarea id="rules" name="rules" spellcheck="false" placeholder="Paste the rules file from the EPG tool"></textarea>
<button type="submit">Send to TV</button>
</form>
<script>
(function(){var s=document.getElementById('type');function u(){
document.querySelectorAll('[data-for]').forEach(function(d){d.style.display=d.getAttribute('data-for')===s.value?'':'none'})}
s.addEventListener('change',u);u();
var f=document.getElementById('rulesFile');if(f)f.addEventListener('change',function(){
var file=f.files&&f.files[0];if(!file)return;var r=new FileReader();
r.onload=function(){document.getElementById('rules').value=String(r.result||'')};r.readAsText(file)})})();
</script>
</main></body></html>"""
    }

    fun sent(): String = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Sent to your TV</title><style>$STYLE</style></head>
<body><main><div class="card"><h1>Sent to your TV</h1>
<p>Look at your TV to finish. You can close this page.</p></div></main></body></html>"""

    fun notFound(): String = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Not found</title><style>$STYLE</style></head>
<body><main><div class="card"><h1>Link expired</h1>
<p>Scan the code on your TV again to get a fresh link.</p></div></main></body></html>"""
}
