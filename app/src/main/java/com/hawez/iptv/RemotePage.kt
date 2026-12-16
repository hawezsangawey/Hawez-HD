package com.hawez.iptv

// The page the phone opens from the TV's QR code (PhoneRemote.kt), as in sample P3: the arrows and OK, the four
// colour keys, channel and volume, home and back, the numbers, and a box to type Kurdish into the TV.
// One page, no files from the internet, so it opens at once.
object RemotePage {
    fun html(secret: String) = """<!doctype html><html lang="ckb"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<meta name="theme-color" content="#0E1E48"><title>Hawez Remote</title><style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent;user-select:none;-webkit-user-select:none}
body{margin:0;min-height:100vh;background:linear-gradient(180deg,#0E1E48,#060E26);color:#fff;font-family:system-ui,Tahoma,sans-serif;
display:flex;justify-content:center}
.w{width:100%;max-width:420px;padding:14px 16px 24px;display:flex;flex-direction:column;gap:12px}
.top{display:flex;justify-content:space-between;align-items:center;font-size:15px}
.dot{font-size:12px;color:#2EE59D}.dot.off{color:#FF4D6D}
.txt{display:flex;gap:8px;direction:rtl}
.txt input{flex:1;height:46px;border-radius:12px;border:1px solid rgba(120,170,255,.3);background:rgba(255,255,255,.08);color:#fff;
font-size:16px;padding:0 12px;user-select:text;-webkit-user-select:text;outline:none}
.txt input:focus{border-color:#FFD400}
button{font:inherit;color:#fff;border:1px solid rgba(120,170,255,.25);background:rgba(255,255,255,.08);border-radius:12px;height:52px;
font-size:17px;font-weight:700;touch-action:manipulation}
button:active{transform:scale(.94);background:rgba(255,212,0,.35)}
.y{background:#FFD400;color:#0A1A44;border-color:#FFD400}
.send{width:84px;height:46px;font-size:15px}
.pad{position:relative;width:250px;height:250px;margin:4px auto;border-radius:50%;background:rgba(255,255,255,.07);border:1px solid rgba(120,170,255,.3)}
.pad button{position:absolute;width:76px;height:76px;border:0;background:transparent;font-size:26px;border-radius:50%}
.pad .u{top:4px;left:87px}.pad .d{bottom:4px;left:87px}.pad .l{left:4px;top:87px}.pad .r{right:4px;top:87px}
.pad .ok{left:75px;top:75px;width:100px;height:100px;background:#FFD400;color:#0A1A44;font-size:24px;font-family:Arial,sans-serif}
.cols{display:flex;gap:8px}.cols button{flex:1;height:30px;border:0}
.g3{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}
.nums{display:none}.nums.on{display:grid}
svg{width:24px;height:24px;vertical-align:middle}
</style></head><body><div class="w">
<div class="top"><b>Hawez Remote</b><span class="dot" id="st">● پەیوەستە</span></div>
<div class="txt"><input id="t" placeholder="نووسین بۆ تیڤی…" autocomplete="off"><button class="send y" onclick="say()">ناردن</button></div>
<div class="pad"><button class="u" data-k="up">▲</button><button class="l" data-k="left">◀</button><button class="ok" data-k="ok">OK</button>
<button class="r" data-k="right">▶</button><button class="d" data-k="down">▼</button></div>
<div class="cols"><button style="background:#E33" data-k="red"></button><button style="background:#2b2" data-k="green"></button>
<button style="background:#FFD400" data-k="yellow"></button><button style="background:#36f" data-k="blue"></button></div>
<div class="g3"><button data-k="chup">CH +</button><button data-k="home"><svg viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 11 12 4l9 7v9h-6v-6H9v6H3z"/></svg></button><button data-k="volup">VOL +</button>
<button data-k="chdn">CH −</button><button data-k="back"><svg viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 14 4 9l5-5"/><path d="M4 9h10a6 6 0 0 1 0 12h-3"/></svg></button><button data-k="voldn">VOL −</button></div>
<div class="g3"><button class="y" data-k="menu">مێنیو</button><button data-k="mute">بێدەنگ</button><button onclick="nums()">123</button></div>
<div class="g3 nums" id="n"><button data-k="1">1</button><button data-k="2">2</button><button data-k="3">3</button><button data-k="4">4</button>
<button data-k="5">5</button><button data-k="6">6</button><button data-k="7">7</button><button data-k="8">8</button><button data-k="9">9</button>
<button data-k="info">i</button><button data-k="0">0</button><button data-k="del">⌫</button></div>
</div><script>
var T='$secret',st=document.getElementById('st');
function ok(r){st.textContent=r?'● پەیوەستە':'● پەیوەندی نییە، QR دووبارە بخوێنەوە';st.className=r?'dot':'dot off'}
function go(p){return fetch(p+(p.indexOf('?')<0?'?':'&')+'t='+T,{cache:'no-store'}).then(function(r){ok(r.ok);return r.text()}).catch(function(){ok(false)})}
function k(c){if(navigator.vibrate)navigator.vibrate(12);go('/k?c='+c)}
var hold=null;
document.querySelectorAll('[data-k]').forEach(function(b){var c=b.getAttribute('data-k');
b.addEventListener('pointerdown',function(e){e.preventDefault();k(c);
if(/^(up|down|left|right|volup|voldn|chup|chdn)${'$'}/.test(c)){clearInterval(hold);var n=0;hold=setInterval(function(){if(++n>3)k(c)},120)}});
['pointerup','pointerleave','pointercancel'].forEach(function(x){b.addEventListener(x,function(){clearInterval(hold)})})});
function say(){var v=document.getElementById('t').value;go('/s?v='+encodeURIComponent(v)).then(function(r){
if(r==='no')alert('لە تیڤییەکە سەرەتا بچۆ ناو شوێنی نووسین (گەڕان، ناونیشان…)')})}
document.getElementById('t').addEventListener('keydown',function(e){if(e.key==='Enter'){say();e.preventDefault()}});
function nums(){document.getElementById('n').classList.toggle('on')}
</script></body></html>"""
}
