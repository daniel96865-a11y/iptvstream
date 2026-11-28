package de.dgstudios.iptvstream.core.browser

/**
 * Seitenskripte des eingebauten Browsers.
 * [AUTO_FULLSCREEN] stammt aus dem DG Browser (1.5.1): Ein angetipptes Video geht sofort ins Vollbild,
 * notfalls per CSS über die ganze Seite. Die App fragt über DGBridge.autoFs(), ob das gewünscht ist.
 */
object BrowserJs {
    /** Werbeflächen ausblenden (nur Hauptseite) – CSS kommt von DGBridge.css(host). */
    const val HIDE = """
(function(){
  if (window.__dgHide || window.top !== window) return;
  try {
    var b = window.DGBridge; if (!b || !b.css) return;
    // Wartet nicht: Sind die Regeln noch nicht geladen, kommt "" und die App ruft das Skript später erneut.
    var css = b.css(location.hostname || '');
    if (!css) return;
    window.__dgHide = 1;
    var st = document.createElement('style');
    st.setAttribute('data-dg', 'adblock');
    st.textContent = css;
    (document.head || document.documentElement).appendChild(st);
  } catch (e) {}
})();
"""

    /**
     * In jedem Frame: auf „__dgPause“ alle Videos/Töne anhalten und an eingebettete Frames weitergeben
     * (Browser schließen soll nichts im Hintergrund weiterspielen lassen).
     */
    const val PAUSE_LISTENER = """
(function(){
  if (window.__dgPauseL) return;
  window.__dgPauseL = 1;
  window.__dgPauseAll = function(){
    try { document.querySelectorAll('video,audio').forEach(function(m){ try { m.pause(); } catch (e) {} }); } catch (e) {}
    try { for (var i = 0; i < window.frames.length; i++) { try { window.frames[i].postMessage('__dgPause', '*'); } catch (e) {} } } catch (e) {}
  };
  window.addEventListener('message', function(ev){ if (ev && ev.data === '__dgPause') window.__dgPauseAll(); }, true);
})();
"""

    /** Hauptseite: alles anhalten (auch wenn das Skript nicht früh eingehängt werden konnte). */
    const val PAUSE_ALL = PAUSE_LISTENER + "window.__dgPauseAll && window.__dgPauseAll();"

    /** Fokussiertes Element (auch in gleich-originigen iframes). */
    private const val ACTIVE = """
function __dgActive(){
  var d = document, a = d.activeElement;
  try { while (a && a.tagName === 'IFRAME' && a.contentDocument) { d = a.contentDocument; a = d.activeElement; } } catch (e) {}
  return a;
}
function __dgEditable(a){
  if (!a) return false;
  if (a.isContentEditable) return true;
  var t = (a.tagName || '').toLowerCase();
  if (t === 'textarea') return !a.readOnly && !a.disabled;
  if (t !== 'input') return false;
  var ty = (a.type || 'text').toLowerCase();
  return ['text','search','email','url','tel','password','number',''].indexOf(ty) >= 0 && !a.readOnly && !a.disabled;
}
"""

    /** „edit“, wenn nach dem Klick ein Eingabefeld den Fokus hat, sonst „none“. */
    const val ACTIVE_INPUT = "(function(){$ACTIVE return __dgEditable(__dgActive()) ? 'edit' : 'none';})()"

    /** Aktueller Text im fokussierten Feld. */
    const val ACTIVE_VALUE = "(function(){$ACTIVE var a = __dgActive(); if (!__dgEditable(a)) return ''; return a.isContentEditable ? (a.innerText || '') : (a.value || '');})()"

    /** Text ins fokussierte Feld schreiben (wie getippt), optional absenden. */
    fun setActiveValue(text: String, submit: Boolean): String {
        val q = org.json.JSONObject.quote(text)
        return """(function(){$ACTIVE
  var a = __dgActive(); if (!__dgEditable(a)) return;
  if (a.isContentEditable) { a.focus(); document.execCommand('selectAll', false, null); document.execCommand('insertText', false, $q); }
  else {
    var proto = a.tagName.toLowerCase() === 'textarea' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    var set = Object.getOwnPropertyDescriptor(proto, 'value').set; set.call(a, $q);
    a.dispatchEvent(new Event('input', {bubbles: true}));
    a.dispatchEvent(new Event('change', {bubbles: true}));
  }
  if ($submit) {
    var o = {key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true};
    var go = a.dispatchEvent(new KeyboardEvent('keydown', o));
    a.dispatchEvent(new KeyboardEvent('keypress', o));
    a.dispatchEvent(new KeyboardEvent('keyup', o));
    if (go && a.form) { try { a.form.requestSubmit ? a.form.requestSubmit() : a.form.submit(); } catch (e) {} }
  }
})();"""
    }

    const val AUTO_FULLSCREEN = """
(function(){
  if (window.__dgFs) return;
  window.__dgFs = 1;
  var add = EventTarget.prototype.addEventListener;
  var isTop = window.top === window;
  var lastTap = 0;
  var pseudo = null;      // Element, das gerade per CSS den ganzen Bildschirm füllt
  var saved = [];         // [Element, alter style-Text]
  function bridge() { return window.DGBridge; }
  function now() { return Date.now(); }
  function fsEl() { return document.fullscreenElement || document.webkitFullscreenElement || null; }
  function srcOf(v) {
    var s = v.currentSrc || v.src || '';
    if (!s) { try { var so = v.querySelector('source'); if (so) s = so.src || ''; } catch (e) {} }
    return String(s);
  }
  function want(v) {
    try { var b = bridge(); return !!(b && b.autoFs && b.autoFs(srcOf(v))); } catch (e) { return false; }
  }
  // Ein echter Tipp: im eigenen Rahmen (pointerup/touchend/click) oder laut App (auch Tipps in anderen Rahmen).
  function tapped(ms) {
    if (now() - lastTap < ms) return true;
    try { var b = bridge(); if (b && b.recentTap && b.recentTap(ms)) return true; } catch (e) {}
    return false;
  }
  function videoIn(el) {
    if (!el) return null;
    if (el.tagName === 'VIDEO') return el;
    try { return el.querySelector('video'); } catch (e) { return null; }
  }
  function report() {
    try {
      var v = videoIn(fsEl()) || videoIn(pseudo);
      var b = bridge();
      if (v && b && b.fsVideo && v.videoWidth > 0 && v.videoHeight > 0) b.fsVideo(v.videoWidth, v.videoHeight);
    } catch (e) {}
  }
  // YouTube und Co. haben einen eigenen Player-Rahmen mit Steuerung: den lieber groß machen als das nackte Video.
  function target(v) {
    try {
      var p = v.closest && v.closest('.html5-video-player,#movie_player,.video-js,.jwplayer,.plyr,.vjs-tech,.shaka-video-container,[data-dg-player]');
      if (p && p !== document.body) return p;
    } catch (e) {}
    return v;
  }
  // ---- Ersatz-Vollbild ohne Fullscreen-API: Element per CSS über die ganze Seite legen ----
  function setStyle(el, css) {
    saved.push([el, el.getAttribute('style')]);
    el.setAttribute('style', (el.getAttribute('style') || '') + ';' + css);
  }
  var FILL = 'position:fixed!important;left:0!important;top:0!important;right:0!important;bottom:0!important;' +
    'width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;' +
    'z-index:2147483647!important;background:#000!important;transform:none!important;border:0!important';
  function pseudoOn(el, fromChild, local) {
    if (pseudo) return;
    pseudo = el;
    setStyle(el, FILL);
    var v = videoIn(el);
    if (v && v !== el) setStyle(v, FILL + ';z-index:auto!important;object-fit:contain!important');
    else if (v) setStyle(v, 'object-fit:contain!important');
    // Vorfahren: transform/filter würden position:fixed einsperren, z-index würde es unter fremde Leisten legen.
    // Alles neben dem Player (Kopfzeile, Listen) wird unsichtbar, ohne das Layout der Seite zu ändern.
    var a = el.parentElement, child = el, n = 0;
    while (a && n++ < 40) {
      try {
        var sib = a.children;
        for (var i = 0; i < sib.length; i++) {
          var c = sib[i];
          if (c !== child && c.tagName !== 'SCRIPT' && c.tagName !== 'STYLE') setStyle(c, 'visibility:hidden!important');
        }
        if (a === document.documentElement) break;
        var cs = getComputedStyle(a);
        if (cs.transform !== 'none' || cs.filter !== 'none' || cs.contain !== 'none' || cs.willChange.indexOf('transform') >= 0 || cs.zIndex !== 'auto')
          setStyle(a, 'transform:none!important;filter:none!important;contain:none!important;will-change:auto!important;z-index:2147483647!important');
      } catch (e) {}
      child = a;
      a = a.parentElement;
    }
    setStyle(document.documentElement, 'overflow:hidden!important');
    if (el.tagName === 'IFRAME' || el.tagName === 'FRAME') {
      try { el.contentWindow.postMessage({ __dgFill: 1 }, '*'); } catch (e) {}
    }
    if (local) return;
    if (isTop) {
      try { var b = bridge(); if (b && b.pageFs) b.pageFs(true); } catch (e) {}
      report();
    } else {
      try { parent.postMessage({ __dgPseudo: 1 }, '*'); } catch (e) {}
    }
  }
  function pseudoOff() {
    if (!pseudo) return false;
    for (var i = saved.length - 1; i >= 0; i--) {
      var s = saved[i];
      if (s[1] === null) s[0].removeAttribute('style'); else s[0].setAttribute('style', s[1]);
    }
    saved = []; pseudo = null;
    return true;
  }
  // Von der App (Zurück-Taste) oder von oben: Ersatz-Vollbild überall beenden, echtes Vollbild auch.
  window.__dgFsExit = function() {
    var had = pseudoOff();
    try { if (fsEl()) { (document.exitFullscreen || document.webkitExitFullscreen).call(document); had = true; } } catch (e) {}
    var fr = document.querySelectorAll('iframe,frame');
    for (var i = 0; i < fr.length; i++) { try { fr[i].contentWindow.postMessage({ __dgFsExit: 1 }, '*'); } catch (e) {} }
    if (isTop) { try { var b = bridge(); if (b && b.pageFs) b.pageFs(false); } catch (e) {} }
    return had ? 'exit' : 'none';
  };
  function up() {
    if (isTop) return false;
    try { parent.postMessage({ __dgFs: 1 }, '*'); } catch (e) {}
    return true;
  }
  // Echtes Vollbild versuchen. Geht das nicht (kein Tipp mehr gültig, iframe ohne Erlaubnis), Ersatz-Vollbild.
  function enter(el, fromChild) {
    if (fsEl() || pseudo) return;
    var f = el.requestFullscreen || el.webkitRequestFullscreen;
    var done = false;
    var fallback = function() {
      if (done || fsEl() || pseudo) return;
      done = true;
      if (!fromChild && up()) return;      // erst die Seite darüber fragen
      pseudoOn(el, fromChild);
    };
    if (f) {
      try {
        var p = f.call(el);
        if (p && p.then) p.then(report, fallback);
        // Manche WebViews antworten nie: dann nach kurzer Zeit selbst übernehmen.
        setTimeout(function(){ if (!fsEl()) fallback(); }, 1200);
        return;
      } catch (e) {}
    }
    fallback();
  }
  window.__dgFsEnter = function() {
    var list = document.querySelectorAll('video');
    for (var i = 0; i < list.length; i++) { if (!list[i].paused) { enter(target(list[i]), false); return 'ok'; } }
    return 'none';
  };
  // Nur click (kommt nach Wischen nicht) und Tasten zählen als Tipp.
  ['click', 'keydown'].forEach(function(t) {
    add.call(window, t, function(e) { if (e.isTrusted !== false) lastTap = now(); }, { capture: true, passive: true });
  });
  function consider(v, tapWindow) {
    if (!v || v.tagName !== 'VIDEO') return;
    if (fsEl() || pseudo) return;
    var active = navigator.userActivation ? navigator.userActivation.isActive : false;
    // Nur nach einem Tipp (Seiten laden oft erst noch), nie bei stummen Vorschauen.
    if (!active && !tapped(tapWindow)) return;
    if (v.muted || v.volume === 0) return;
    var r = v.getBoundingClientRect();
    if (r.width < 120 || r.height < 68) return;
    if (!want(v)) return;
    enter(target(v), false);
  }
  add.call(document, 'play', function(e) {
    var v = e.target;
    if (v && v.tagName === 'VIDEO') v.__dgMuted = v.muted || v.volume === 0;
    consider(v, 15000);
  }, true);
  // YouTube & Co. spielen erst stumm. Der Tipp schaltet nur den Ton an, ein play-Ereignis kommt nicht.
  // Dann gilt: stumm -> laut nach einem Tipp = der Nutzer will dieses Video sehen.
  add.call(document, 'volumechange', function(e) {
    var v = e.target;
    if (!v || v.tagName !== 'VIDEO') return;
    var was = v.__dgMuted === true;
    v.__dgMuted = v.muted || v.volume === 0;
    if (!was || v.__dgMuted || v.paused) return;
    consider(v, 5000);
  }, true);
  add.call(document, 'ended', function(e) {
    if (e.target && e.target.tagName === 'VIDEO' && (pseudo || fsEl()) && !e.target.loop) {
      if (isTop) window.__dgFsExit();
      else { try { window.top.postMessage({ __dgFsExitAll: 1 }, '*'); } catch (x) {} }
    }
  }, true);
  add.call(document, 'fullscreenchange', report, true);
  add.call(document, 'webkitfullscreenchange', report, true);
  add.call(document, 'loadedmetadata', function(e) { if ((fsEl() || pseudo) && (videoIn(fsEl()) === e.target || videoIn(pseudo) === e.target)) report(); }, true);
  add.call(window, 'message', function(e) {
    var d = e.data;
    if (!d || typeof d !== 'object') return;
    if (d.__dgKey) {
      if (!isTop && e.source === window.parent) window.__dgKey(String(d.__dgKey));
      return;
    }
    if (d.__dgFill) {
      if (!isTop && e.source === window.parent && !pseudo) {
        var vs = document.querySelectorAll('video'), pv = null;
        for (var k = 0; k < vs.length; k++) { if (!vs[k].paused) { pv = vs[k]; break; } }
        if (!pv && vs.length) pv = vs[0];
        if (pv) pseudoOn(target(pv), true, true);
      }
      return;
    }
    if (d.__dgFsExit) { if (!isTop && e.source === window.parent) window.__dgFsExit(); return; }
    if (d.__dgFsExitAll) { if (isTop) window.__dgFsExit(); return; }
    if (d.__dgFs !== 1 && d.__dgPseudo !== 1) return;
    var frames = document.querySelectorAll('iframe,frame');
    for (var i = 0; i < frames.length; i++) {
      if (frames[i].contentWindow === e.source) {
        if (d.__dgFs === 1) enter(frames[i], true);
        else if (!pseudo && !fsEl()) pseudoOn(frames[i], true);
        return;
      }
    }
  }, true);
  // Tasten der Fernbedienung im Vollbild: an das Video weitergeben, auch in iframes.
  window.__dgKey = function(k) {
    var el = fsEl() || pseudo;
    var v = videoIn(el);
    if (!v && el && (el.tagName === 'IFRAME' || el.tagName === 'FRAME')) {
      try { el.contentWindow.postMessage({ __dgKey: k }, '*'); } catch (e) {}
      return 'frame';
    }
    if (!v) {
      var list = document.querySelectorAll('video');
      for (var i = 0; i < list.length; i++) { if (!list[i].paused) { v = list[i]; break; } }
      if (!v && list.length === 1) v = list[0];
    }
    if (!v) {
      var fr = document.querySelectorAll('iframe');
      for (var j = 0; j < fr.length; j++) { try { fr[j].contentWindow.postMessage({ __dgKey: k }, '*'); } catch (e) {} }
      return 'none';
    }
    try {
      if (k === 'toggle') { if (v.paused) { var p = v.play(); if (p && p.catch) p.catch(function(){}); } else v.pause(); }
      else if (k === 'play') { var q = v.play(); if (q && q.catch) q.catch(function(){}); }
      else if (k === 'pause') v.pause();
      else if (k === 'fwd') v.currentTime = Math.min((v.duration || 1e9), v.currentTime + 10);
      else if (k === 'back') v.currentTime = Math.max(0, v.currentTime - 10);
    } catch (e) {}
    return 'ok';
  };
})();
"""

    /** Gemeinsame Helfer: Element unter dem Zeiger, auch Shadow-DOM und gleich-originige Rahmen. */
    private const val POINT = """
function __dgPoint(x,y){
  function deep(root,x,y,n){
    if(!root||n>20) return null;
    var el=null;
    try{ el=root.elementFromPoint(x,y); }catch(e){ return null; }
    if(!el) return null;
    if(el.shadowRoot){ var inn=deep(el.shadowRoot,x,y,n+1); if(inn) return inn; }
    var tag=(el.tagName||'').toUpperCase();
    if(tag==='IFRAME'||tag==='FRAME'){
      try{
        var r=el.getBoundingClientRect();
        var doc=el.contentDocument;
        if(doc){ var f=deep(doc,x-r.left,y-r.top,n+1); if(f) return f; }
      }catch(e){}
    }
    return el;
  }
  return deep(document,x,y,0);
}
function __dgStack(x,y){
  var out=[], n=0, root=document;
  function walk(root,x,y,n){
    if(!root||n>20) return;
    var list=[];
    try{ list=root.elementsFromPoint?root.elementsFromPoint(x,y):[]; }catch(e){ list=[]; }
    if(!list.length){ var one=__dgPoint(x,y); if(one) list=[one]; }
    for(var i=0;i<list.length;i++){
      var el=list[i];
      if(out.indexOf(el)<0) out.push(el);
      if(el.shadowRoot) walk(el.shadowRoot,x,y,n+1);
      var tag=(el.tagName||'').toUpperCase();
      if(tag==='IFRAME'||tag==='FRAME'){
        try{
          var r=el.getBoundingClientRect();
          var doc=el.contentDocument;
          if(doc) walk(doc,x-r.left,y-r.top,n+1);
        }catch(e){}
      }
    }
  }
  walk(document,x,y,0);
  return out;
}
function __dgEdit(a){
  if(!a) return false;
  if(a.isContentEditable) return true;
  var t=(a.tagName||'').toLowerCase();
  if(t==='textarea') return !a.readOnly&&!a.disabled;
  if(t!=='input') return false;
  var ty=(a.type||'text').toLowerCase();
  return ['text','search','email','url','tel','password','number',''].indexOf(ty)>=0 && !a.readOnly && !a.disabled;
}
function __dgActiveKind(a){
  if(!a||a===document||a===document.documentElement||a===document.body) return false;
  var t=(a.tagName||'').toLowerCase();
  if(['a','button','input','select','textarea','label','summary'].indexOf(t)>=0) return true;
  if(a.isContentEditable) return true;
  var role=(a.getAttribute&&a.getAttribute('role')||'').toLowerCase();
  if(['button','link','menuitem','option','tab','checkbox','switch','radio'].indexOf(role)>=0) return true;
  if(a.onclick||(typeof a.tabIndex==='number'&&a.tabIndex>=0)) return true;
  return false;
}
function __dgTarget(el,x,y){
  var n=el;
  while(n&&n!==document&&n!==document.body){
    if(__dgActiveKind(n)||__dgEdit(n)) return n;
    n=n.parentElement||(n.parentNode&&n.parentNode.host)||null;
  }
  var stack=__dgStack(x,y);
  for(var i=0;i<stack.length;i++){ if(__dgActiveKind(stack[i])||__dgEdit(stack[i])) return stack[i]; }
  return el;
}
function __dgFire(el,type,x,y,extra){
  if(!el) return true;
  var view=el.ownerDocument&&el.ownerDocument.defaultView||window;
  var base={bubbles:true,cancelable:true,composed:true,view:view,clientX:x,clientY:y,button:0,buttons:type.indexOf('down')>=0?1:0,pointerId:1,pointerType:'mouse',isPrimary:true,pressure:type.indexOf('down')>=0?0.5:0};
  if(extra){ for(var k in extra) base[k]=extra[k]; }
  var ok=true;
  try{
    if(type.indexOf('pointer')===0) ok=el.dispatchEvent(new PointerEvent(type,base))&&ok;
  }catch(e){}
  try{
    var mtype=type.replace('pointer','mouse');
    if(mtype!==type||type.indexOf('mouse')===0){
      ok=el.dispatchEvent(new MouseEvent(mtype.indexOf('mouse')===0?mtype:type,base))&&ok;
    }
  }catch(e){}
  return ok;
}
function __dgCanScroll(el,dx,dy){
  if(!el) return false;
  try{
    var s=getComputedStyle(el);
    var ox=s.overflowX, oy=s.overflowY;
    var xok=(ox==='auto'||ox==='scroll'||ox==='overlay')&&el.scrollWidth>el.clientWidth+4;
    var yok=(oy==='auto'||oy==='scroll'||oy==='overlay')&&el.scrollHeight>el.clientHeight+4;
    if(dx&&xok) return true;
    if(dy&&yok) return true;
    return false;
  }catch(e){ return false; }
}
function __dgScrollChain(start,dx,dy){
  var ev={bubbles:true,cancelable:true,deltaX:dx,deltaY:dy,deltaMode:0,view:window};
  var claimed=false;
  try{ claimed=start&&!start.dispatchEvent(new WheelEvent('wheel',ev)); }catch(e){}
  if(claimed) return 'wheel';
  var e=start;
  while(e&&e!==document&&e!==document.documentElement){
    if(__dgCanScroll(e,dx,dy)){
      var bx=e.scrollLeft, by=e.scrollTop;
      try{ e.scrollBy(dx,dy); }catch(err){}
      if(e.scrollLeft!==bx||e.scrollTop!==by) return 'el';
    }
    e=e.parentElement||(e.parentNode&&e.parentNode.host)||null;
  }
  var wx=window.scrollX||0, wy=window.scrollY||0;
  try{ window.scrollBy(dx,dy); }catch(err){}
  return 'page';
}
"""

    /** Scrollt zuerst per wheel, sonst das scrollbare Element unter dem Zeiger, sonst das Fenster. x/y in CSS-Pixeln. */
    fun scrollAt(x: Float, y: Float, dx: Int, dy: Int): String = """
(function(x,y,dx,dy){$POINT
  var el=__dgPoint(x,y)||document.scrollingElement||document.body;
  return __dgScrollChain(el,dx,dy);
})($x,$y,$dx,$dy);
"""

    fun scrollAt(x: Float, y: Float, dy: Int): String = scrollAt(x, y, 0, dy)

    /** Zeigerbewegung: Hover-Ereignisse, damit Menüs aufklappen. */
    fun hoverAt(x: Float, y: Float): String = """
(function(x,y){$POINT
  var el=__dgPoint(x,y);
  if(!el) return 'none';
  __dgFire(el,'pointermove',x,y,{buttons:0,pressure:0});
  return 'ok';
})($x,$y);
"""

    /**
     * Klick am Zeiger: Pointer- und Maus-Kette, Fokus auf Eingabefelder,
     * danach click() auf das aktivierbare Ziel (Shadow-DOM und gleich-originige Rahmen).
     */
    fun clickAt(x: Float, y: Float): String = """
(function(x,y){$POINT
  var el=__dgPoint(x,y);
  if(!el) return 'none';
  var target=__dgTarget(el,x,y)||el;
  var prev=null;
  try{ prev=document.activeElement; }catch(e){}
  __dgFire(el,'pointerdown',x,y);
  if(__dgEdit(target)){
    try{ target.focus(); }catch(e){}
  }else if(prev&&__dgEdit(prev)&&prev!==target){
    try{ prev.blur(); }catch(e){}
  }
  __dgFire(el,'pointerup',x,y,{buttons:0,pressure:0});
  try{ target.click(); }catch(e){
    try{ target.dispatchEvent(new MouseEvent('click',{bubbles:true,cancelable:true,view:window,clientX:x,clientY:y,button:0})); }catch(e2){}
  }
  if(__dgEdit(target)){ try{ target.focus(); }catch(e){} }
  return __dgEdit(target)?'edit':'ok';
})($x,$y);
"""

    /** Scrollsumme und Fokusziel: "scroll|fokus|0/1" (1 = Eingabefeld). */
    fun probe(): String = """
(function(){
  function sum(w,n){
    var s=0, d=w.document, el=d.scrollingElement||d.documentElement;
    if(el) s += (el.scrollTop||0) + (el.scrollLeft||0)*100000;
    try{
      var all=d.querySelectorAll('*');
      for(var i=0;i<all.length && i<400;i++){
        var e=all[i];
        if(e.scrollTop||e.scrollLeft) s += (e.scrollTop||0) + (e.scrollLeft||0)*17;
      }
    }catch(ex){}
    try{
      for(var i=0;i<w.frames.length && n<4;i++){
        try{ s += sum(w.frames[i], n+1); }catch(ex){}
      }
    }catch(ex){}
    return s;
  }
  var a=null, inp=0;
  try{ a=document.activeElement; }catch(e){}
  try{
    if(a && (a.tagName==='IFRAME') && a.contentDocument) a=a.contentDocument.activeElement;
  }catch(e){}
  try{
    var tag=(a&&a.tagName||'').toUpperCase();
    if(a && (tag==='INPUT'||tag==='TEXTAREA'||tag==='SELECT'||a.isContentEditable)) inp=1;
  }catch(e){}
  var id='';
  try{ id=(a&& (a.id||a.name||a.tagName||''))||''; }catch(e){}
  return String(sum(window,0))+'|'+id+'|'+inp;
})();
"""

    /** Treffer unter dem Zeiger: href, src, Text, getrennt mit ASCII-Unit-Separator. */
    fun inspectAt(x: Int, y: Int): String = """
(function(x,y){$POINT
  var el=__dgPoint(x,y);
  if(!el) return 'none';
  var href='', src='', text='';
  var n=el, hops=0;
  while(n && hops++<12){
    try{
      if(!href){
        var a=n.closest ? n.closest('a[href]') : null;
        if(a && a.href) href=String(a.href);
        else if(n.tagName==='A' && n.href) href=String(n.href);
      }
      if(!src){
        if(n.tagName==='IMG' && n.src) src=String(n.src);
        else if(n.currentSrc) src=String(n.currentSrc);
      }
    }catch(e){}
    try{ n=n.parentElement||n.parentNode; }catch(e){ break; }
  }
  try{ text=((el.alt||el.title||el.textContent||'')+'').replace(/\s+/g,' ').trim().slice(0,80); }catch(e){}
  if(!href && !src) return 'none';
  return href+'\t'+src+'\t'+text;
})($x,$y);
"""

    fun restoreScroll(y: Int): String = """
(function(y){
  try{
    var d=document.scrollingElement||document.documentElement||document.body;
    if(d) d.scrollTop=y;
    window.scrollTo(0,y);
  }catch(e){}
})($y);
"""

    fun scrollY(): String = """
(function(){
  try{
    var d=document.scrollingElement||document.documentElement||document.body;
    return String((d && d.scrollTop) || window.pageYOffset || 0);
  }catch(e){ return '0'; }
})();
"""

    /** PageUp/PageDown als Tastendruck in die Seite; 'go' wenn nicht abgebrochen. */
    fun pageKey(name: String): String {
        val key = if (name == "PageUp") "PageUp" else "PageDown"
        val code = if (key == "PageUp") 33 else 34
        return """
(function(){
  try{
    var el=document.activeElement||document.body||document.documentElement;
    var init={key:'$key',code:'$key',keyCode:$code,which:$code,bubbles:true,cancelable:true};
    var ev=new KeyboardEvent('keydown',init);
    var go=el.dispatchEvent(ev);
    try{ el.dispatchEvent(new KeyboardEvent('keyup',init)); }catch(e){}
    return go?'go':'stop';
  }catch(e){ return 'go'; }
})();
"""
    }

    /**
     * Frühes Seitenskript: Verlauf, neue Fenster, D-Pad-Meta, Themenfarbe, Inline-Video.
     * Läuft in jedem Dokument (Document-Start).
     */
    const val PAGE_AGENT = """
(function(){
  if (window.__dgPage) return;
  window.__dgPage = 1;
  function bridge(){ try { return window.DGBridge; } catch(e){ return null; } }
  function tell(kind){
    try {
      var b=bridge();
      if(b && b.pageEvent) b.pageEvent(kind, String(location.href||''), String(document.title||''));
    } catch(e){}
  }
  try {
    var _push=history.pushState, _rep=history.replaceState;
    history.pushState=function(){ var r=_push.apply(this, arguments); tell('push'); return r; };
    history.replaceState=function(){ var r=_rep.apply(this, arguments); tell('replace'); return r; };
  } catch(e){}
  window.addEventListener('popstate', function(){ tell('pop'); }, true);
  window.addEventListener('hashchange', function(){ tell('hash'); }, true);

  function openInApp(url){
    if(!url) return false;
    try { var b=bridge(); if(b && b.openTab){ b.openTab(String(url)); return true; } } catch(e){}
    return false;
  }
  try {
    var _open=window.open;
    window.open=function(url){
      if(url && openInApp(url)) return window;
      try { return _open ? _open.apply(this, arguments) : null; } catch(e){ return null; }
    };
  } catch(e){}
  document.addEventListener('click', function(ev){
    try {
      var n=ev.target;
      var a=null;
      while(n && !a){
        if(n.tagName && String(n.tagName).toLowerCase()==='a') a=n;
        n=n.parentElement||n.parentNode;
      }
      if(!a) return;
      var t=String(a.getAttribute('target')||'').toLowerCase();
      if(t==='_blank' && a.href && openInApp(a.href)){
        ev.preventDefault();
        ev.stopPropagation();
      }
    } catch(e){}
  }, true);

  function colorOf(v){
    if(!v) return '';
    v=String(v).trim();
    return v;
  }
  function theme(){
    try {
      var c='';
      var metas=document.getElementsByTagName('meta');
      for(var i=0;i<metas.length;i++){
        var n=String(metas[i].getAttribute('name')||metas[i].getAttribute('property')||'').toLowerCase();
        if(n==='theme-color' || n==='msapplication-navbutton-color'){
          c=colorOf(metas[i].getAttribute('content'));
          if(c) break;
        }
      }
      if(!c){
        try {
          var bg=getComputedStyle(document.documentElement).backgroundColor
              || getComputedStyle(document.body||document.documentElement).backgroundColor;
          if(bg && bg!=='rgba(0, 0, 0, 0)' && bg!=='transparent') c=bg;
        } catch(e){}
      }
      var b=bridge();
      if(b && b.pageTheme) b.pageTheme(c||'');
    } catch(e){}
  }

  function dpadFromMeta(){
    try {
      var metas=document.getElementsByTagName('meta');
      for(var i=0;i<metas.length;i++){
        var name=String(metas[i].getAttribute('name')||'').toLowerCase();
        var content=String(metas[i].getAttribute('content')||'');
        if(name==='mhub' || name==='dpad' || name==='d-pad' || name==='dpad-navigation' || name==='tv-web-app' || name==='tv-capable'){
          var b=bridge();
          if(b && b.pageDpad) b.pageDpad(name+'|'+content);
          return true;
        }
      }
    } catch(e){}
    return false;
  }

  function inlineVideo(v){
    try {
      v.setAttribute('playsinline','');
      v.setAttribute('webkit-playsinline','');
      v.playsInline=true;
    } catch(e){}
  }
  function videos(){
    try { document.querySelectorAll('video').forEach(inlineVideo); } catch(e){}
  }

  function boot(){ dpadFromMeta(); theme(); videos(); }
  boot();
  if(document.readyState==='loading'){
    document.addEventListener('DOMContentLoaded', boot, {once:true});
  }
  window.addEventListener('load', boot, {once:true});
  try {
    var start=Date.now();
    var mo=new MutationObserver(function(){
      dpadFromMeta(); theme(); videos();
      if(Date.now()-start>15000){ try{ mo.disconnect(); }catch(e){} }
    });
    mo.observe(document.documentElement, {subtree:true, childList:true, attributes:true, attributeFilter:['content','name','playsinline']});
    setTimeout(function(){ try{ mo.disconnect(); }catch(e){} }, 15000);
  } catch(e){}
  try {
    var lastY=0;
    function report(){
      try {
        var d=document.scrollingElement||document.documentElement||document.body;
        var y=(d && d.scrollTop) || window.pageYOffset || 0;
        var b=bridge();
        if(b && b.pageScroll) b.pageScroll(y|0, (y-lastY)|0);
        lastY=y;
      } catch(e){}
    }
    window.addEventListener('scroll', report, {capture:true, passive:true});
  } catch(e){}
})();
"""
}
