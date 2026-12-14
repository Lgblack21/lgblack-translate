package com.lgblack.translate.output.web

/**
 * Full-screen subtitle page for smart-TV browsers. Plain ES5 (old Tizen/webOS browsers):
 * uses EventSource when available, otherwise polls /snapshot every second.
 */
internal object TvPage {
    val HTML = """
<!DOCTYPE html>
<html lang="id"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>LGBlack Translate · TV</title>
<style>
html,body{margin:0;height:100%;background:#000;color:#fff;font-family:Arial,Helvetica,sans-serif;overflow:hidden}
#stage{position:absolute;left:0;right:0;padding:3vh 5vw;text-align:center}
#box{display:inline-block;padding:1.2vh 2.5vw;border-radius:1.2vh;background:rgba(0,0,0,.75)}
#src{color:#9AA7A3;margin-bottom:.6vh}
#dst{font-weight:bold}
#partial{position:absolute;top:3vh;left:5vw;right:5vw;text-align:center;color:#7FF2C3;font-style:italic;font-size:3.2vh}
#status{position:absolute;bottom:1vh;right:1.5vw;font-size:1.6vh;color:#444}
#hint{position:absolute;top:45%;width:100%;text-align:center;color:#555;font-size:2.4vh}
</style></head>
<body onclick="fs()">
<div id="partial"></div>
<div id="hint">LGBlack Translate — menunggu subtitle…</div>
<div id="stage"><div id="box" style="display:none"><div id="src"></div><div id="dst"></div></div></div>
<div id="status">●</div>
<script>
var lastSeq=-1;
function el(i){return document.getElementById(i);}
function vh(sp){return (sp*0.11)+'vh';}
function apply(s){
  if(s.seq<=lastSeq)return; lastSeq=s.seq;
  el('partial').textContent=s.partial||'';
  var has=!!(s.translated||s.source);
  el('hint').style.display=has?'none':'block';
  el('box').style.display=has?'inline-block':'none';
  el('src').style.display=(s.showSource&&s.source)?'block':'none';
  el('src').textContent=s.source||'';
  el('dst').textContent=s.translated||'…';
  el('src').style.fontSize=vh(s.sourceSize);
  el('dst').style.fontSize=vh(s.translatedSize);
  el('box').style.background='rgba(0,0,0,'+s.bgOpacity+')';
  var st=el('stage').style; st.top='';st.bottom='';
  if(s.position==='top'){st.top='8vh';}else if(s.position==='center'){st.top='40vh';}else{st.bottom='4vh';}
}
function ok(b){el('status').style.color=b?'#00E58A':'#FF5C6C';}
function poll(){
  var x=new XMLHttpRequest(); x.open('GET','/snapshot?t='+Date.now(),true);
  x.onreadystatechange=function(){if(x.readyState===4){ if(x.status===200){ok(true);try{apply(JSON.parse(x.responseText));}catch(e){}} else ok(false); setTimeout(poll,1000);}};
  x.send();
}
function fs(){var d=document.documentElement; if(d.requestFullscreen)d.requestFullscreen(); else if(d.webkitRequestFullscreen)d.webkitRequestFullscreen();}
if(window.EventSource){
  var es=new EventSource('/events');
  es.onmessage=function(e){ok(true);try{apply(JSON.parse(e.data));}catch(x){}};
  es.onerror=function(){ok(false);};
}else{poll();}
</script></body></html>
""".trimIndent()
}
