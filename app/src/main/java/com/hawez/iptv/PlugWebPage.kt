package com.hawez.iptv

// The pages of «Web Control» (PlugWeb.kt): the one for the six digits, and the one of the channels. One file each, with
// nothing from the internet. A channel is carried by its handle, or put at a number by touching its number.
object PlugWebPage {
    private const val HEAD = """<!doctype html><html lang="ckb" dir="rtl"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="theme-color" content="#0E1E48"><title>Hawez Web Control</title><style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
body{margin:0;min-height:100vh;background:#0A1636;color:#fff;font:16px system-ui,Tahoma,sans-serif}
input,select,button{font:inherit;color:#fff;border:1px solid rgba(120,170,255,.35);background:#16265A;border-radius:10px;height:44px;padding:0 12px}
input:focus,select:focus,button:focus-visible{outline:2px solid #FFD400;outline-offset:1px}
.y{background:#FFD400;color:#0A1A44;border-color:#FFD400;font-weight:700}"""

    fun enter(said: String) = HEAD + """
form{max-width:340px;margin:16vh auto 0;padding:0 16px;display:flex;flex-direction:column;gap:12px;text-align:center}
#c{height:60px;font-size:30px;text-align:center;letter-spacing:8px;direction:ltr}p{margin:0;color:#B9C0DA}.e{color:#FF8FA3}</style></head><body>
<form action="/in"><b style="font-size:22px">Hawez Web Control</b><p>ئەو ٦ ژمارەیە بنووسە کە لەسەر تیڤییەکە دیارە</p>
<input id="c" name="c" inputmode="numeric" maxlength="6" autocomplete="off" autofocus required aria-label="کۆد"><button class="y">چوونەژوورەوە</button><p class="e" role="alert">$said</p></form></body></html>"""

    fun html(secret: String) = HEAD + """
.w{max-width:720px;margin:0 auto;padding:0 12px 40px}
.top{position:sticky;top:0;z-index:5;background:#0A1636;padding:12px 0 10px;display:grid;grid-template-columns:1fr 1fr;gap:8px}
.top b{font-size:18px;align-self:center}#st{font-size:13px;color:#2EE59D;align-self:center;text-align:left}#st.off{color:#FF8FA3}
.top select,.top input{width:100%;min-width:0}
.r{display:flex;align-items:center;gap:3px;height:54px;margin-top:6px;padding:0 6px;background:#132250;border:1px solid rgba(120,170,255,.22);border-radius:10px;user-select:none;-webkit-user-select:none}
.r.on{border-color:#FFD400}.r.hid .n{opacity:.45;text-decoration:line-through}.r.up{background:#24408F;border-color:#FFD400;box-shadow:0 8px 20px rgba(0,0,0,.5)}
.n{flex:1;min-width:0;unicode-bidi:plaintext;text-align:right;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.r button{flex:none;width:38px;height:42px;padding:0;border:0;background:transparent;font-size:19px;color:#B9C0DA}
.r .h{touch-action:none;cursor:grab;font-size:22px}.r .k{width:44px;font-size:15px;color:#FFD400;font-weight:700}
.r .f.on{color:#FFD400}.r svg{width:21px;height:21px;vertical-align:middle}.pin{font-size:12px;color:#8FD3FF;padding:0 6px}
.m{color:#B9C0DA;text-align:center;padding:26px 0}</style></head><body><div class="w"><div class="top"><b>Web Control</b><span id="st" role="status"></span>
<select id="g" aria-label="پۆل"></select><input id="q" type="search" placeholder="گەڕان" aria-label="گەڕان"></div><div id="l"></div></div><script>
var T='$secret',V='',L=[],now=-1,st=document.getElementById('st'),G=document.getElementById('g'),Q=document.getElementById('q'),B=document.getElementById('l'),MAX=300;
var SAY={away:'لەسەر تیڤی ئەپەکە بکەرەوە، لە شاشەی کەناڵەکان',edit:'تیڤییەکە لە دۆخی دەستکاریدایە، سەرەتا تەواوی بکە',slow:'تیڤییەکە وەڵامی نەدایەوە',old:'لیستەکە نوێ بووەوە',bad:'نەکرا'};
function say(s,e){st.textContent=s;st.className=e?'off':''}
function go(p){return fetch(p+(p.indexOf('?')<0?'?':'&')+'t='+T,{cache:'no-store'}).then(function(r){if(!r.ok)throw 0;return r.text()}).catch(function(){say('پەیوەندی نییە، لەسەر تیڤی دووبارە بیکەرەوە',1);return null})}
function load(){go('/cl').then(function(s){if(s===null)return;if(SAY[s]){say(SAY[s],1);return}var o=JSON.parse(s);V=o.v;L=o.l;now=o.now;say('پەیوەستە');groups();draw()})}
function gk(c){return c[3]+'|'+c[2]}
function groups(){var was=G.value,seen={};G.textContent='';L.forEach(function(c){var k=gk(c);if(seen[k])return;seen[k]=1;var o=document.createElement('option');o.value=k;o.textContent=(c[2]||'—')+(c[3]?' · ڕادیۆ':'');G.appendChild(o)});
var f=document.createElement('option');f.value='*';f.textContent='★ دڵخوازەکان';G.insertBefore(f,G.firstChild);
var on=L.filter(function(c){return c[0]===now})[0];G.value=was&&(seen[was]||was==='*')?was:on?gk(on):G.options.length>1?G.options[1].value:'*'}
function some(){var q=Q.value.trim().toLowerCase();return q?L.filter(function(c){return c[1].toLowerCase().indexOf(q)>=0}):G.value==='*'?L.filter(function(c){return c[5]}):L.filter(function(c){return gk(c)===G.value})}
function can(){return !Q.value.trim()&&G.value!=='*'}
function bt(c,t,l,f){var b=document.createElement('button');b.className=c;b.type='button';b.setAttribute('aria-label',l);b.title=l;if(t.charAt(0)==='<')b.innerHTML=t;else b.textContent=t;if(f)b.onclick=f;return b}
var EYE='<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/></svg>';
function draw(){B.textContent='';var a=some(),mv=can();a.slice(0,MAX).forEach(function(c,i){var r=document.createElement('div');r.className='r'+(c[0]===now?' on':'')+(c[6]?' hid':'');r.c=c;
if(mv&&!c[4]){var h=bt('h','≡','جوڵاندن');hold(h,r);r.appendChild(h)}
r.appendChild(bt('k',String(i+1),'گۆڕینی ژمارە',mv&&!c[4]?function(){var n=parseInt(prompt('«'+c[1]+'» ببرێت بۆ ژمارەی:',i+1),10);if(n>0)move(c,Math.min(n,a.length)-1)}:null));
var n=document.createElement('div');n.className='n';n.textContent=c[1];r.appendChild(n);
if(c[4]){var p=document.createElement('span');p.className='pin';p.textContent='جێگیر';r.appendChild(p)}
r.appendChild(bt('f'+(c[5]?' on':''),c[5]?'★':'☆','دڵخواز',function(){act('/cf',c,function(){c[5]=c[5]?0:1;draw()})}));
r.appendChild(bt('e',EYE,c[6]?'دەرخستنەوە':'شاردنەوە',function(){act('/ch',c,function(){c[6]=c[6]?0:1;draw()})}));
r.appendChild(bt('p','▶','لێدان لەسەر تیڤی',function(){act('/cp',c,function(){now=c[0];draw()})}));B.appendChild(r)});
if(a.length>MAX){var m=document.createElement('button');m.textContent='زیاتر ('+(a.length-MAX)+')';m.style.cssText='width:100%;margin-top:10px';m.onclick=function(){MAX+=300;draw()};B.appendChild(m)}
if(!a.length){var e=document.createElement('div');e.className='m';e.textContent=L.length?'هیچ کەناڵێک نییە':'…';B.appendChild(e)}}
function act(p,c,ok,x){go(p+'?v='+V+'&i='+c[0]+(x||'')).then(function(s){if(s==='ok'){say('هەڵگیرا');ok()}else if(s!==null){say(SAY[s]||SAY.bad,1);load()}})}
// Into its new place here at once, as the TV will have it: after the fixed ones of its category.
function move(c,to){var g=L.filter(function(x){return gk(x)===gk(c)}),at=g.map(function(x){return L.indexOf(x)}),rest=g.filter(function(x){return x!==c}),pins=0;while(rest[pins]&&rest[pins][4])pins++;
to=Math.max(pins,Math.min(to,rest.length));rest.splice(to,0,c);act('/cm',c,function(){at.forEach(function(k,i){L[k]=rest[i]});draw()},'&to='+to)}
function hold(h,r){h.addEventListener('pointerdown',function(e){e.preventDefault();h.setPointerCapture(e.pointerId);r.classList.add('up');var y=e.clientY,run=setInterval(function(){if(y<130)scrollBy(0,-14);else if(y>innerHeight-70)scrollBy(0,14);else return;put()},16);
// The others make way for it: it is not taken out of the page itself, or the finger would be lost.
function put(){var n,b;while((n=r.nextSibling)&&n.c){b=n.getBoundingClientRect();if(y<b.top+b.height/2)break;B.insertBefore(n,r)}
while(n=r.previousSibling){b=n.getBoundingClientRect();if(y>b.top+b.height/2)break;B.insertBefore(n,r.nextSibling)}}
function mv(e){y=e.clientY;put()}
function up(e){clearInterval(run);h.removeEventListener('pointermove',mv);h.removeEventListener('pointerup',up);h.removeEventListener('pointercancel',up);r.classList.remove('up');
var i=Array.prototype.indexOf.call(B.querySelectorAll('.r'),r);if(e.type==='pointercancel'||some().indexOf(r.c)===i)draw();else move(r.c,i)}
h.addEventListener('pointermove',mv);h.addEventListener('pointerup',up);h.addEventListener('pointercancel',up)})}
G.onchange=function(){Q.value='';MAX=300;draw()};Q.oninput=function(){MAX=300;draw()};load()
</script></body></html>"""
}
