// Navegação por setas. Injetado em cada página; não depende do conteúdo dela.
(function () {
  if (window.__tvNav) return;

  var SELECTOR = 'a[href], button, input:not([type=hidden]), select, textarea, video, iframe, ' +
    '[onclick], [role=button], [tabindex]:not([tabindex="-1"])';
  var current = null;
  var savedStyle = null;

  function frameDoc(el) {
    try { return el.contentDocument; } catch (e) { return null; } // outro domínio
  }

  function rectOf(item) {
    var r = item.el.getBoundingClientRect();
    return { left: r.left + item.dx, top: r.top + item.dy, width: r.width, height: r.height,
      x: r.left + item.dx + r.width / 2, y: r.top + item.dy + r.height / 2 };
  }

  function visible(el) {
    var r = el.getBoundingClientRect();
    if (r.width < 2 || r.height < 2) return false;
    var style = el.ownerDocument.defaultView.getComputedStyle(el);
    return style.visibility !== 'hidden' && style.display !== 'none' && style.opacity !== '0';
  }

  // Calculado a cada tecla, para incluir conteúdo carregado depois.
  function collect(doc, dx, dy, out) {
    if (!doc || !doc.body) return out;
    var view = doc.defaultView;
    var all = doc.body.getElementsByTagName('*');
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      var match = el.matches(SELECTOR);
      if (!match) {
        // Botões feitos só com JavaScript costumam ter cursor "pointer".
        match = view.getComputedStyle(el).cursor === 'pointer' &&
          view.getComputedStyle(el.parentElement).cursor !== 'pointer' &&
          !el.closest(SELECTOR) && !el.querySelector(SELECTOR);
      }
      if (!match || !visible(el)) continue;
      if (el.tagName === 'IFRAME' && frameDoc(el)) {
        var r = el.getBoundingClientRect();
        collect(frameDoc(el), dx + r.left, dy + r.top, out);
        continue;
      }
      out.push({ el: el, dx: dx, dy: dy });
    }
    return out;
  }

  function highlight(item) {
    if (current && savedStyle !== null) {
      current.el.style.outline = savedStyle.outline;
      current.el.style.boxShadow = savedStyle.boxShadow;
    }
    current = item;
    savedStyle = { outline: item.el.style.outline, boxShadow: item.el.style.boxShadow };
    item.el.style.outline = '5px solid #FFD600';
    item.el.style.boxShadow = '0 0 0 9px rgba(0,0,0,0.85)';
  }

  function alive() {
    return current && current.el.isConnected && visible(current.el);
  }

  function onScreen(r) {
    return r.x >= 0 && r.y >= 0 && r.x <= window.innerWidth && r.y <= window.innerHeight;
  }

  function move(dir) {
    var items = collect(document, 0, 0, []);
    if (!items.length) return 'none';
    if (!alive() || !onScreen(rectOf(current))) {
      var first = items.filter(function (it) { return onScreen(rectOf(it)); })[0];
      if (!first) return 'none'; // nada visível: a página rola
      highlight(first);
      return 'moved';
    }
    var from = rectOf(current);
    var vertical = dir === 'up' || dir === 'down';
    var sign = (dir === 'down' || dir === 'right') ? 1 : -1;
    var limit = vertical ? window.innerHeight : window.innerWidth;
    var best = null, bestScore = Infinity;
    items.forEach(function (it) {
      if (it.el === current.el) return;
      var r = rectOf(it);
      var along = sign * (vertical ? r.y - from.y : r.x - from.x);
      var across = Math.abs(vertical ? r.x - from.x : r.y - from.y);
      if (along <= 1 || along > limit) return;
      var score = along + 3 * across;
      if (score < bestScore) { best = it; bestScore = score; }
    });
    if (!best) return 'none';
    highlight(best);
    best.el.scrollIntoView({ block: 'nearest', inline: 'nearest' });
    return 'moved';
  }

  function clamp(v) {
    return Math.min(Math.max(v, 0.001), 0.999).toFixed(4);
  }

  function activate() {
    if (!alive()) return 'none';
    if (!onScreen(rectOf(current))) current.el.scrollIntoView({ block: 'center' });
    var r = rectOf(current);
    var kind = current.el.tagName === 'IFRAME' ? 'iframe' : 'tap';
    return kind + ':' + clamp(r.x / window.innerWidth) + ':' + clamp(r.y / window.innerHeight);
  }

  function findVideo(doc) {
    if (!doc) return null;
    var video = doc.querySelector('video');
    var frames = doc.querySelectorAll('iframe');
    for (var i = 0; !video && i < frames.length; i++) video = findVideo(frameDoc(frames[i]));
    return video;
  }

  function playPause() {
    var video = findVideo(document);
    if (!video) return 'none';
    if (video.paused) video.play(); else video.pause();
    return 'moved';
  }

  // --- Uma única janela ---

  function hasFrame(name) {
    var frames = document.querySelectorAll('iframe, frame');
    for (var i = 0; i < frames.length; i++) if (frames[i].name === name) return true;
    return false;
  }

  function staysInPage(target) {
    // Links que apontam para um quadro da própria página (ex.: player) são mantidos.
    return !target || /^_(self|parent|top)$/i.test(target) || (target !== '_blank' && hasFrame(target));
  }

  // Link ou formulário que abriria outra aba passa a abrir na mesma tela.
  function keepHere(el) {
    var base = el.ownerDocument.querySelector('base[target]');
    var target = el.getAttribute('target') || (base && base.getAttribute('target'));
    if (!staysInPage(target)) el.setAttribute('target', '_self');
  }

  document.addEventListener('click', function (ev) {
    var a = ev.target && ev.target.closest ? ev.target.closest('a[href], area[href]') : null;
    if (a) keepHere(a);
  }, true);

  document.addEventListener('submit', function (ev) {
    if (ev.target && ev.target.getAttribute) keepHere(ev.target);
  }, true);

  // window.open para o próprio site abre aqui. Para outros sites segue ao navegador,
  // onde o app bloqueia e avisa.
  var nativeOpen = window.open;
  window.open = function (url, name) {
    if (url && !(name && staysInPage(name))) {
      var next = new URL(url, location.href);
      if (next.protocol === location.protocol && next.host === location.host) {
        location.assign(next.href);
        return null;
      }
    }
    return nativeOpen.apply(window, arguments);
  };

  // --- Texto ditado por voz ---

  function type(text) {
    var el = document.activeElement;
    if (!el || !/^(INPUT|TEXTAREA)$/.test(el.tagName) || el.readOnly) return 'none';
    var proto = el.tagName === 'INPUT' ? HTMLInputElement.prototype : HTMLTextAreaElement.prototype;
    // O setter nativo faz sites com React e similares perceberem a mudança.
    Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, text);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
    return 'moved';
  }

  // --- Último item escolhido (para favoritos que reabrem o mesmo canal) ---

  var ACTIONABLE = 'li[onclick], [onclick], a[href], button, [role=button], input[type=submit]';
  var clicks = [];
  var KEEP_MS = 180000;

  function squash(text, max) {
    return (text || '').replace(/\s+/g, ' ').trim().slice(0, max);
  }

  function describe(el) {
    return { t: el.tagName, x: squash(el.getAttribute('onclick'), 160), a: squash(el.getAttribute('href'), 160),
      s: squash(el.textContent, 80) };
  }

  document.addEventListener('click', function (ev) {
    var el = ev.target && ev.target.closest ? ev.target.closest(ACTIONABLE) : null;
    if (!el) return;
    var now = Date.now();
    clicks = clicks.filter(function (c) { return now - c.at < KEEP_MS; });
    var d = describe(el);
    var last = clicks[clicks.length - 1];
    if (!last || JSON.stringify(last.d) !== JSON.stringify(d)) clicks.push({ d: d, at: now });
    if (clicks.length > 3) clicks.shift();
  }, true);

  // Os últimos cliques (até 3, nos últimos 3 minutos). Alguns sites pedem mais de uma escolha
  // até o vídeo começar (canal, depois fonte); o título é o rótulo curto mais longo.
  function lastAction() {
    var now = Date.now();
    var steps = clicks.filter(function (c) { return now - c.at < KEEP_MS; }).map(function (c) { return c.d; });
    if (!steps.length) return 'none';
    var title = '';
    steps.forEach(function (s) { if (s.s.length <= 40 && s.s.length > title.length) title = s.s; });
    return JSON.stringify({ title: title, steps: steps });
  }

  // Reencontra o item: pelo onclick, senão pelo endereço, senão pelo texto.
  function replay(json) {
    var want;
    try { want = JSON.parse(json); } catch (e) { return 'none'; }
    var found = null;
    if (want.t === 'OPT') {
      // Primeira fonte da lista que não exija proxy (o site marca com um selo ao lado).
      var opts = [].slice.call(document.querySelectorAll('#areaopcoesp a'));
      found = opts.filter(function (o) {
        return !(o.nextElementSibling && String(o.nextElementSibling.className).indexOf('proxy') >= 0);
      })[0] || opts[0] || null;
      if (!found) return 'none';
    }
    var all = found ? [] : document.querySelectorAll(want.t || '*');
    for (var i = 0; i < all.length && !found; i++) {
      var d = describe(all[i]);
      if (want.x ? d.x === want.x : want.a ? d.a === want.a : (want.s && d.s === want.s)) found = all[i];
    }
    if (!found) return 'none';
    if (!visible(found)) {
      // Item dentro de uma lista recolhida: só o próprio site sabe abrir; dispara o clique dele.
      found.click();
      return 'moved';
    }
    found.scrollIntoView({ block: 'center' });
    var r = found.getBoundingClientRect();
    return 'tap:' + clamp((r.left + r.width / 2) / window.innerWidth) + ':' + clamp((r.top + r.height / 2) / window.innerHeight);
  }

  // --- Tela cheia do vídeo ---

  var fsBox = null;
  var fsStyle = null;
  var fsInner = null;
  var fsInnerStyle = null;
  var fsLifted = [];

  function area(el) {
    var r = el.getBoundingClientRect();
    return r.width * r.height;
  }

  // O maior vídeo visível; senão o maior quadro de outro domínio (player incorporado).
  function findPlayer() {
    var best = null;
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) if (area(videos[i]) > 10000 && (!best || area(videos[i]) > area(best))) best = videos[i];
    if (best) return best;
    var frames = document.querySelectorAll('iframe[src]');
    for (var j = 0; j < frames.length; j++) {
      var fr = frames[j];
      if (area(fr) > 20000 && getComputedStyle(fr).opacity > 0.1 && (!best || area(fr) > area(best))) best = fr;
    }
    return best;
  }

  // Sobe enquanto o pai tiver o mesmo tamanho: pega o player com seus controles.
  function playerBox(el) {
    var box = el;
    var r = el.getBoundingClientRect();
    while (box.parentElement && box.parentElement !== document.body) {
      var pr = box.parentElement.getBoundingClientRect();
      if (pr.width > r.width + 6 || pr.height > r.height + 6) break;
      box = box.parentElement;
    }
    return box;
  }

  function fullscreen() {
    if (fsBox) {
      if (fsStyle === null) fsBox.removeAttribute('style'); else fsBox.setAttribute('style', fsStyle);
      if (fsInner) {
        if (fsInnerStyle === null) fsInner.removeAttribute('style'); else fsInner.setAttribute('style', fsInnerStyle);
      }
      fsLifted.forEach(function (l) {
        if (l.style === null) l.el.removeAttribute('style'); else l.el.setAttribute('style', l.style);
      });
      fsLifted = [];
      fsBox = null;
      fsInner = null;
      window.dispatchEvent(new Event('resize'));
      return 'off';
    }
    var player = findPlayer();
    if (!player) return 'none';
    fsBox = playerBox(player);
    fsStyle = fsBox.getAttribute('style');
    if (player !== fsBox) {
      // O vídeo ou quadro costuma ter tamanho fixo em pixels: passa a preencher a caixa.
      fsInner = player;
      fsInnerStyle = player.getAttribute('style');
      player.style.cssText += ';width:100%!important;height:100%!important;max-width:none!important;max-height:none!important;top:0!important;left:0!important';
      // O player dentro do quadro limita o próprio vídeo a 854x480: amplia o quadro para o vídeo preencher a tela.
      if (player.tagName === 'IFRAME') {
        var k = Math.min(window.innerWidth / 854, window.innerHeight / 480);
        // zoom (e não transform): o vídeo do Fire TV é uma camada própria e ignora transform.
        if (k > 1.01) player.style.cssText += ';zoom:' + k + '!important;width:' + (window.innerWidth / k) + 'px!important;height:' + (window.innerHeight / k) + 'px!important';
      }
    }
    fsBox.style.cssText += ';position:fixed!important;top:0!important;left:0!important;width:100vw!important;' +
      'height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;' +
      'z-index:2147483647!important;background:#000!important;transform:none!important';
    // Um pai com position ou z-index forma uma camada que impede o player de passar por cima
    // de cabeçalhos fixos do site: sobe cada uma dessas camadas.
    for (var a = fsBox.parentElement; a && a !== document.documentElement; a = a.parentElement) {
      var cs = getComputedStyle(a);
      if (cs.position !== 'static' || cs.zIndex !== 'auto' || cs.transform !== 'none') {
        fsLifted.push({ el: a, style: a.getAttribute('style') });
        a.style.cssText += ';z-index:2147483647!important;transform:none!important;filter:none!important';
      }
    }
    window.dispatchEvent(new Event('resize'));
    return 'on';
  }

  // --- Camada invisível que captura o primeiro clique ---

  function isTrap(el) {
    if (el.nodeType !== 1 || el === document.body || el === document.documentElement) return false;
    var style = getComputedStyle(el);
    return style.position === 'fixed' && parseFloat(style.opacity) < 0.05 && area(el) > 0.5 * window.innerWidth * window.innerHeight;
  }

  // Anúncios põem um quadro transparente por cima da página: o primeiro toque vira pop-up.
  function sweep(nodes) {
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      if (el.nodeType !== 1) continue;
      if (isTrap(el)) el.remove();
      else if (el.querySelectorAll) {
        var inner = el.querySelectorAll('iframe, div, a');
        for (var j = 0; j < inner.length; j++) if (isTrap(inner[j])) inner[j].remove();
      }
    }
  }

  new MutationObserver(function (changes) {
    // Espera o estilo existir antes de medir.
    requestAnimationFrame(function () {
      changes.forEach(function (c) { sweep(c.addedNodes); });
    });
  }).observe(document.documentElement, { childList: true, subtree: true });
  sweep(document.querySelectorAll('iframe, div, a'));

  window.__tvNav = {
    move: move,
    activate: activate,
    playPause: playPause,
    type: type,
    lastAction: lastAction,
    replay: replay,
    fullscreen: fullscreen,
    current: function () { return current && current.el; }
  };
})();
