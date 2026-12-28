(function () {
  'use strict';

  document.documentElement.classList.add('js');

  var cfg = Object.assign({
    version: 'v0.7.5',
    size: '~101 MB',
    apkUrl: '#',
    sha256: '',
    repoUrl: '#',
    releasesUrl: '#',
    issuesUrl: '#',
    upstreamUrl: 'https://github.com/yetone/magpie',
    licenseUrl: 'https://github.com/yetone/magpie/blob/main/LICENSE',
    lanHost: '192.168.1.24:3425',
    localHost: '127.0.0.1:3425',
    demoKey: 'mgp_live_xxxxxxxxxxxx',
    downloadMirrors: []
  }, window.MAGPIE_SITE_CONFIG || {});

  var docEl = document.documentElement;
  var ROOT = docEl.getAttribute('data-root') || '';
  var RELEASE_NOTES_KEY = docEl.getAttribute('data-release-notes') || 'notes';

  function localText(name, fallback) {
    var value = docEl.getAttribute(name);
    return value === null || value === '' ? fallback : value;
  }

  var TEXT = {
    themeLight: localText('data-theme-light-label', '切換亮色模式'),
    themeDark: localText('data-theme-dark-label', '切換深色模式'),
    listenLan: localText('data-listen-lan-label', '區網共用中'),
    listenLocal: localText('data-listen-local-label', '本機運行中'),
    localOnly: localText('data-local-only-label', '僅限本機'),
    gateway: localText('data-gateway-label', '閘道'),
    lanShare: localText('data-lan-share-label', '區網共用'),
    localLoop: localText('data-local-loop-label', '本機回環'),
    copied: localText('data-copied-label', '已複製'),
    copyFailed: localText('data-copy-failed-label', '複製失敗'),
    expand: localText('data-expand-label', '展開完整紀錄'),
    collapse: localText('data-collapse-label', '收起完整紀錄'),
    qrAlt: localText('data-qr-alt', '下載 Magpie for Android APK'),
    qrFail: localText('data-qr-fail', 'QR Code 產生失敗'),
    latest: localText('data-latest-label', '最新'),
    liveNotesFallback: localText('data-live-notes-fallback', '本次發佈未附說明。'),
    shaMissing: localText('data-sha-missing-label', '此版本暫未提供 SHA-256 校驗碼，請謹慎安裝。')
  };

  function $(sel, root) { return (root || document).querySelector(sel); }
  function $$(sel, root) {
    return Array.prototype.slice.call((root || document).querySelectorAll(sel));
  }

  function hasValidUrl() {
    var url = String(cfg.apkUrl || '').trim();
    return /^https:\/\//.test(url) && !/YOUR-/.test(url);
  }

  function hasValidSha() {
    return /^[0-9a-f]{64}$/.test(String(cfg.sha256 || '').trim().toLowerCase());
  }

  /* 下載按鈕與 QR Code 只看網址；沒有校驗碼時隱藏 SHA-256 區塊並顯示提示。
     發行版剛推送、還沒附 .sha256 附件時，下載按鈕不該跟著消失。 */

  /* 下載加速鏡像：鏡像前綴 + 原始下載網址 */
  function mirrorHref(prefix, url) {
    var p = String(prefix || '').trim();
    var u = String(url || '').trim();
    if (!p || !/^https:\/\//.test(u)) return '';
    return p.replace(/\/*$/, '/') + u;
  }

  function renderMirrors(hasUrl) {
    var blocks = $$('[data-mirror-block]');
    if (!blocks.length) return;
    var list = Array.isArray(cfg.downloadMirrors) ? cfg.downloadMirrors : [];
    blocks.forEach(function (block) {
      var box = $('[data-mirror-list]', block) || block;
      box.textContent = '';
      if (hasUrl) {
        list.forEach(function (item) {
          if (!item) return;
          var href = mirrorHref(item.prefix, cfg.apkUrl);
          if (!href) return;
          var link = document.createElement('a');
          link.className = 'mirror-chip';
          link.href = href;
          link.target = '_blank';
          link.rel = 'noopener';
          link.textContent = item.name || String(item.prefix).replace(/^https?:\/\//, '').replace(/\/*$/, '');
          box.appendChild(link);
        });
      }
      block.hidden = !box.childNodes.length;
    });
  }

  /* ------------------------------------------------------------------
     主題切換
     ------------------------------------------------------------------ */
  var themeBtn = $('#themeToggle');
  var themeMeta = document.querySelector('meta[name="theme-color"]');

  function currentTheme() {
    return document.documentElement.getAttribute('data-theme') === 'light' ? 'light' : 'dark';
  }

  function applyTheme(theme, persist) {
    document.documentElement.setAttribute('data-theme', theme);
    if (persist) {
      try { localStorage.setItem('magpie-theme', theme); } catch (e) {}
    }
    if (themeBtn) {
      themeBtn.setAttribute('aria-label', theme === 'dark' ? TEXT.themeLight : TEXT.themeDark);
    }
    if (themeMeta) {
      var isOled = document.documentElement.getAttribute('data-oled') === 'on';
      themeMeta.setAttribute('content', theme === 'dark' ? (isOled ? '#000000' : '#0B0B0F') : '#EEF1F7');
    }
  }

  /* ------------------------------------------------------------------
     Mochi Floating Dynamic-Island Toast
     ------------------------------------------------------------------ */
  var toastEl = $('#mochiToast');
  var toastTextEl = $('#mochiToastText');
  var toastTimer = null;

  function showMochiToast(message) {
    if (!toastEl || !toastTextEl || !message) return;
    toastTextEl.textContent = message;
    toastEl.classList.add('show');
    if (toastTimer) window.clearTimeout(toastTimer);
    toastTimer = window.setTimeout(function () {
      toastEl.classList.remove('show');
    }, 2000);
  }

  /* ------------------------------------------------------------------
     Mochi Live Appearance Lab Switches (Liquid Glass & OLED Pure Black)
     ------------------------------------------------------------------ */
  var glassToggle = $('#toggleGlass');
  var oledToggle = $('#toggleOled');

  function applyGlass(enabled, persist, notify) {
    docEl.setAttribute('data-glass', enabled ? 'on' : 'off');
    if (glassToggle) {
      glassToggle.classList.toggle('on', enabled);
      glassToggle.setAttribute('aria-checked', enabled ? 'true' : 'false');
    }
    if (persist) {
      try { localStorage.setItem('magpie-glass', enabled ? 'on' : 'off'); } catch (e) {}
    }
    if (notify) {
      showMochiToast(enabled
        ? localText('data-glass-on-label', '已開啟 iOS 液態玻璃材質')
        : localText('data-glass-off-label', '已切換至純實色材質'));
    }
  }

  function applyOled(enabled, persist, notify) {
    docEl.setAttribute('data-oled', enabled ? 'on' : 'off');
    if (oledToggle) {
      oledToggle.classList.toggle('on', enabled);
      oledToggle.setAttribute('aria-checked', enabled ? 'true' : 'false');
    }
    if (enabled && currentTheme() === 'light' && notify) {
      applyTheme('dark', true);
    } else {
      applyTheme(currentTheme(), false);
    }
    if (persist) {
      try { localStorage.setItem('magpie-oled', enabled ? 'on' : 'off'); } catch (e) {}
    }
    if (notify) {
      showMochiToast(enabled
        ? localText('data-oled-on-label', '已開啟純黑 OLED 背景')
        : localText('data-oled-off-label', '已切換至分層深灰背景'));
    }
  }

  applyGlass(docEl.getAttribute('data-glass') !== 'off', false, false);
  applyOled(docEl.getAttribute('data-oled') === 'on', false, false);

  if (glassToggle) {
    glassToggle.addEventListener('click', function () {
      applyGlass(docEl.getAttribute('data-glass') === 'off', true, true);
    });
  }
  if (oledToggle) {
    oledToggle.addEventListener('click', function () {
      applyOled(docEl.getAttribute('data-oled') !== 'on', true, true);
    });
  }

  /* ------------------------------------------------------------------
     Mochi Sliding Segmented Controls & Phone TabBar Lens
     ------------------------------------------------------------------ */
  var segUpdaters = [];

  function positionSlider(container, thumb, activeEl) {
    if (!container || !thumb || !activeEl) return;
    var w = activeEl.offsetWidth;
    var x = activeEl.offsetLeft;
    if (w <= 0) return;
    thumb.style.width = w + 'px';
    thumb.style.transform = 'translate3d(' + x + 'px, 0, 0)';
    thumb.style.opacity = '1';
  }

  function initMochiSegmented() {
    $$('.mochi-seg').forEach(function (seg) {
      var thumb = $('.mochi-seg-thumb', seg);
      if (!thumb) {
        thumb = document.createElement('span');
        thumb.className = 'mochi-seg-thumb';
        thumb.setAttribute('aria-hidden', 'true');
        seg.insertBefore(thumb, seg.firstChild);
      }
      function update() {
        var active = seg.querySelector('button.on, span.on') || seg.querySelector('button, span:not(.mochi-seg-thumb)');
        positionSlider(seg, thumb, active);
      }
      segUpdaters.push(update);
      seg.addEventListener('click', function () {
        window.requestAnimationFrame(update);
      });
      update();
    });
  }

  var phoneNav = $('.p-nav');
  var phoneNavLens = phoneNav ? $('.p-nav-lens', phoneNav) : null;
  if (phoneNav && !phoneNavLens) {
    phoneNavLens = document.createElement('span');
    phoneNavLens.className = 'p-nav-lens';
    phoneNavLens.setAttribute('aria-hidden', 'true');
    phoneNav.insertBefore(phoneNavLens, phoneNav.firstChild);
  }

  function updatePhoneNavLens() {
    if (!phoneNav || !phoneNavLens) return;
    var activeBtn = phoneNav.querySelector('button.on');
    positionSlider(phoneNav, phoneNavLens, activeBtn);
  }

  /* Top Floating Liquid Glass Navbar Sliding Lens */
  var navLinksBox = $('.nav-links');
  var navLens = navLinksBox ? $('.nav-lens', navLinksBox) : null;
  if (navLinksBox && !navLens) {
    navLens = document.createElement('span');
    navLens.className = 'nav-lens';
    navLens.setAttribute('aria-hidden', 'true');
    navLinksBox.insertBefore(navLens, navLinksBox.firstChild);
  }
  var navAnchors = navLinksBox ? $$('a', navLinksBox) : [];
  var activeNavAnchor = null;

  function moveNavLens(target) {
    if (!navLens) return;
    if (!target) {
      navLens.style.opacity = '0';
      return;
    }
    var w = target.offsetWidth;
    var x = target.offsetLeft;
    if (w <= 0) return;
    navLens.style.width = w + 'px';
    navLens.style.transform = 'translate3d(' + x + 'px, -50%, 0)';
    navLens.style.opacity = '1';
  }

  if (navLinksBox && navAnchors.length) {
    navAnchors.forEach(function (a) {
      a.addEventListener('mouseenter', function () { moveNavLens(a); });
      a.addEventListener('focus', function () { moveNavLens(a); });
    });
    navLinksBox.addEventListener('mouseleave', function () {
      moveNavLens(activeNavAnchor);
    });

    if ('IntersectionObserver' in window) {
      var spySections = navAnchors
        .map(function (a) {
          var id = (a.getAttribute('href') || '').replace(/^#/, '');
          return { anchor: a, el: id ? document.getElementById(id) : null };
        })
        .filter(function (item) { return !!item.el; });

      var spyIo = new IntersectionObserver(function (entries) {
        entries.forEach(function (entry) {
          if (!entry.isIntersecting) return;
          var found = spySections.filter(function (s) { return s.el === entry.target; })[0];
          if (!found) return;
          activeNavAnchor = found.anchor;
          navAnchors.forEach(function (a) { a.classList.toggle('active', a === activeNavAnchor); });
          moveNavLens(activeNavAnchor);
        });
      }, { rootMargin: '-28% 0px -56% 0px', threshold: 0 });

      spySections.forEach(function (s) { spyIo.observe(s.el); });
    }
  }

  /* Cursor-following Optical Glass Spotlight (desktop hover only) */
  if (window.matchMedia && window.matchMedia('(hover: hover)').matches) {
    $$('.glass-surface').forEach(function (card) {
      card.addEventListener('pointermove', function (e) {
        var rect = card.getBoundingClientRect();
        card.style.setProperty('--mx', (e.clientX - rect.left) + 'px');
        card.style.setProperty('--my', (e.clientY - rect.top) + 'px');
      }, { passive: true });
    });
  }

  /* Bento C: Interactive Reasoning Effort Pill Selector */
  var effortBtns = $$('[data-effort]');
  var effortStatus = $('#effortStatus');
  if (effortBtns.length) {
    effortBtns.forEach(function (btn) {
      btn.addEventListener('click', function () {
        effortBtns.forEach(function (b) {
          var on = b === btn;
          b.classList.toggle('on', on);
          b.setAttribute('aria-pressed', on ? 'true' : 'false');
        });
        if (effortStatus) {
          effortStatus.textContent = btn.getAttribute('data-effort-desc') || '';
        }
      });
    });
  }

  function refreshAllSliders() {
    segUpdaters.forEach(function (fn) { fn(); });
    updatePhoneNavLens();
    moveNavLens(activeNavAnchor);
  }

  window.addEventListener('resize', refreshAllSliders);
  if (document.fonts && document.fonts.ready) {
    document.fonts.ready.then(refreshAllSliders);
  }

  applyTheme(currentTheme(), false);

  if (themeBtn) {
    themeBtn.addEventListener('click', function () {
      applyTheme(currentTheme() === 'dark' ? 'light' : 'dark', true);
    });
  }

  var mq = window.matchMedia ? window.matchMedia('(prefers-color-scheme: light)') : null;
  if (mq && mq.addEventListener) {
    mq.addEventListener('change', function (event) {
      var stored = null;
      try { stored = localStorage.getItem('magpie-theme'); } catch (e) {}
      if (!stored) applyTheme(event.matches ? 'light' : 'dark', false);
    });
  }

  /* ------------------------------------------------------------------
     導航列滾動狀態
     ------------------------------------------------------------------ */
  function onScroll() {
    document.body.classList.toggle('scrolled', window.scrollY > 8);
  }
  window.addEventListener('scroll', onScroll, { passive: true });
  onScroll();

  /* ------------------------------------------------------------------
     手機選單
     ------------------------------------------------------------------ */
  var menuBtn = $('#menuBtn');
  var drawer = $('#mobileDrawer');
  var backdrop = $('#drawerBackdrop');
  var drawerClose = $('#drawerClose');
  var drawerScrollY = 0;

  function setDrawer(open) {
    if (!drawer) return;
    if (open) drawerScrollY = window.scrollY;
    drawer.classList.toggle('open', open);
    if (backdrop) backdrop.classList.toggle('open', open);
    document.body.classList.toggle('drawer-open', open);
    drawer.setAttribute('aria-hidden', open ? 'false' : 'true');
    if (menuBtn) menuBtn.setAttribute('aria-expanded', open ? 'true' : 'false');

    if (open) {
      var first = drawer.querySelector('a, button');
      if (first) window.setTimeout(function () { first.focus({ preventScroll: true }); }, 40);
    } else if (menuBtn) {
      menuBtn.focus({ preventScroll: true });
      // 鎖定捲動期間若瀏覽器改變了 scrollY，關閉時補回去，避免畫面跳動
      if (window.scrollY !== drawerScrollY) jumpTo(drawerScrollY);
    }
  }

  if (menuBtn) {
    menuBtn.addEventListener('click', function () {
      setDrawer(!drawer.classList.contains('open'));
    });
  }
  if (drawerClose) drawerClose.addEventListener('click', function () { setDrawer(false); });
  if (backdrop) backdrop.addEventListener('click', function () { setDrawer(false); });
  if (drawer) {
    $$('a', drawer).forEach(function (link) {
      link.addEventListener('click', function () { setDrawer(false); });
    });
  }
  document.addEventListener('keydown', function (event) {
    if (event.key === 'Escape' && drawer && drawer.classList.contains('open')) {
      setDrawer(false);
    }
  });

  /* ------------------------------------------------------------------
     手機模擬器：分頁
     ------------------------------------------------------------------ */
  var phoneTabs = $$('.p-nav [data-tab]');
  var phonePanels = $$('.p-panel[data-panel]');

  function showPhoneTab(name) {
    phoneTabs.forEach(function (btn) {
      var on = btn.getAttribute('data-tab') === name;
      btn.classList.toggle('on', on);
      btn.setAttribute('aria-selected', on ? 'true' : 'false');
      btn.tabIndex = on ? 0 : -1;
    });
    phonePanels.forEach(function (panel) {
      var on = panel.getAttribute('data-panel') === name;
      panel.classList.toggle('active', on);
      panel.setAttribute('aria-hidden', on ? 'false' : 'true');
      if (on) panel.scrollTop = 0;
    });
    updatePhoneNavLens();
    window.requestAnimationFrame(refreshAllSliders);
  }

  phoneTabs.forEach(function (btn, index) {
    btn.addEventListener('click', function () {
      showPhoneTab(btn.getAttribute('data-tab'));
    });
    btn.addEventListener('keydown', function (event) {
      var next = null;
      if (event.key === 'ArrowRight' || event.key === 'ArrowDown') {
        next = phoneTabs[(index + 1) % phoneTabs.length];
      } else if (event.key === 'ArrowLeft' || event.key === 'ArrowUp') {
        next = phoneTabs[(index - 1 + phoneTabs.length) % phoneTabs.length];
      } else if (event.key === 'Home') {
        next = phoneTabs[0];
      } else if (event.key === 'End') {
        next = phoneTabs[phoneTabs.length - 1];
      }
      if (next) {
        event.preventDefault();
        next.focus({ preventScroll: true });
        showPhoneTab(next.getAttribute('data-tab'));
      }
    });
  });

  /* ------------------------------------------------------------------
     手機模擬器：監聽模式
     ------------------------------------------------------------------ */
  var listenBtns = $$('.p-seg [data-listen]');
  var gwListenMode = 'local';
  var gwRunning = true;
  var gwCard = $('#p-gw-card');
  var gwDot = $('#p-gw-dot');
  var gwToggle = $('#pGwToggle');
  var gwToggleLabel = $('#pGwToggleLabel');
  var gwListenHint = $('#p-gw-listen-hint');

  function gatewayLabel(name, fallback) {
    return (gwToggle && gwToggle.getAttribute('data-' + name)) || fallback;
  }

  function renderGateway() {
    var lan = gwListenMode === 'lan';
    var host = lan ? cfg.lanHost : cfg.localHost;
    var bracketEnd = host.lastIndexOf(']');
    var colon = host.lastIndexOf(':');
    var hasPort = colon > -1 && colon > bracketEnd;
    var ip = hasPort ? host.slice(0, colon) : host;
    var port = hasPort ? host.slice(colon + 1) : '3425';

    var status = $('#p-gw-status');
    var addr = $('#p-gw-addr');
    var sub = $('#p-gw-sub');
    var url = $('#p-gw-url');

    if (status) {
      status.textContent = gwRunning
        ? (lan ? TEXT.listenLan : TEXT.listenLocal)
        : gatewayLabel('stopped-label', '已停止');
    }
    if (addr) addr.textContent = lan ? ('0.0.0.0:' + port + ' · ' + ip) : ('127.0.0.1:' + port + ' · ' + TEXT.localOnly);
    if (sub) sub.textContent = lan ? (TEXT.gateway + ' · 0.0.0.0:' + port) : (TEXT.gateway + ' · 127.0.0.1:' + port);
    if (url) url.textContent = 'http://' + host + '/v1';
    if (gwCard) gwCard.classList.toggle('is-stopped', !gwRunning);
    if (gwDot) {
      gwDot.classList.toggle('pulse', gwRunning);
      gwDot.classList.toggle('is-off', !gwRunning);
      gwDot.classList.toggle('lan', gwRunning && lan);
      gwDot.classList.toggle('sage', gwRunning && !lan);
    }
    if (gwToggleLabel) {
      gwToggleLabel.textContent = gwRunning
        ? gatewayLabel('stop-label', '停止')
        : gatewayLabel('start-label', '啟動');
    }
    if (gwListenHint) {
      gwListenHint.textContent = lan
        ? (gwListenHint.getAttribute('data-lan-hint') || '')
        : (gwListenHint.getAttribute('data-local-hint') || '');
    }
    $$('[data-endpoint]').forEach(function (el) {
      el.textContent = el.getAttribute('data-endpoint') === 'gemini'
        ? 'http://' + host + '/v1beta'
        : 'http://' + host;
    });
  }

  function setListen(mode) {
    gwListenMode = mode === 'lan' ? 'lan' : 'local';
    listenBtns.forEach(function (btn) {
      var on = btn.getAttribute('data-listen') === gwListenMode;
      btn.classList.toggle('on', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
    renderGateway();
  }

  listenBtns.forEach(function (btn) {
    btn.addEventListener('click', function () {
      setListen(btn.getAttribute('data-listen'));
    });
  });

  if (gwToggle) {
    gwToggle.addEventListener('click', function () {
      gwRunning = !gwRunning;
      renderGateway();
    });
  }

  var endpointsBtn = $('#pEndpointsBtn');
  var endpointsList = $('#pEndpointsList');
  if (endpointsBtn && endpointsList) {
    endpointsBtn.addEventListener('click', function () {
      var open = endpointsList.hasAttribute('hidden');
      if (open) endpointsList.removeAttribute('hidden');
      else endpointsList.setAttribute('hidden', '');
      endpointsBtn.setAttribute('aria-expanded', open ? 'true' : 'false');
    });
  }

  $$('[data-phone-tab]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      showPhoneTab(btn.getAttribute('data-phone-tab'));
    });
  });

  var gwUrlCopy = $('#pGwCopyUrl');
  if (gwUrlCopy) {
    gwUrlCopy.addEventListener('click', function () {
      var urlEl = $('#p-gw-url');
      if (urlEl) copyText(urlEl.textContent, gwUrlCopy, null);
    });
  }

  var MOCK_KEY_FULL = 'sk-magpie-key-8f3a1c92e4b7d605';
  var gwKeyCopy = $('#pGwCopyKey');
  if (gwKeyCopy) {
    gwKeyCopy.addEventListener('click', function () {
      copyText(MOCK_KEY_FULL, gwKeyCopy, null);
    });
  }

  var gwKeyEye = $('#pGwKeyEye');
  var gwKeyText = $('#pGwKeyText');
  if (gwKeyEye && gwKeyText) {
    gwKeyEye.addEventListener('click', function () {
      var show = gwKeyEye.getAttribute('aria-pressed') !== 'true';
      gwKeyEye.setAttribute('aria-pressed', show ? 'true' : 'false');
      var label = show ? gwKeyEye.getAttribute('data-hide-label') : gwKeyEye.getAttribute('data-show-label');
      if (label) {
        gwKeyEye.setAttribute('aria-label', label);
        gwKeyEye.setAttribute('title', label);
      }
      gwKeyText.textContent = show ? MOCK_KEY_FULL : 'sk-magpie-key-...xxxxxx';
    });
  }

  setListen('local');

  /* ------------------------------------------------------------------
     手機模擬器：開關 + 平台三分頁 + 批次補齊 + 實測 + 一鍵簽到 + 4 檔活動切換
     ------------------------------------------------------------------ */
  var platToggles = $$('[data-plat-toggle]');
  var platSegConnEl = $('#pPlatSegConn');
  var kpiPlatEl = $('#pKpiPlat');

  function updateActivePlatformCount() {
    if (!platToggles.length) return;
    var count = platToggles.filter(function (el) { return el.classList.contains('on'); }).length;
    if (kpiPlatEl) kpiPlatEl.textContent = String(count);
    if (platSegConnEl) {
      platSegConnEl.textContent = platSegConnEl.textContent.replace(/\(\d+\)/, '(' + count + ')');
    }
  }

  $$('.p-toggle').forEach(function (toggle) {
    toggle.addEventListener('click', function () {
      var on = toggle.classList.toggle('on');
      toggle.setAttribute('aria-checked', on ? 'true' : 'false');
      if (toggle.hasAttribute('data-plat-toggle')) updateActivePlatformCount();
    });
  });

  var platSegBtns = $$('[data-plat-seg]');
  var platViews = $$('[data-plat-view]');
  platSegBtns.forEach(function (btn) {
    btn.addEventListener('click', function () {
      var name = btn.getAttribute('data-plat-seg');
      platSegBtns.forEach(function (b) {
        var on = b === btn;
        b.classList.toggle('on', on);
        b.setAttribute('aria-pressed', on ? 'true' : 'false');
      });
      platViews.forEach(function (v) {
        v.hidden = v.getAttribute('data-plat-view') !== name;
      });
    });
  });

  var batchReasonBtn = $('#pBatchReasonBtn');
  if (batchReasonBtn) {
    batchReasonBtn.addEventListener('click', function () {
      var done = batchReasonBtn.getAttribute('data-done-label') || '已補齊官方檔位';
      batchReasonBtn.textContent = '✓ ' + done;
      showMochiToast(done);
    });
  }

  $$('[data-effort-test]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      if (btn.getAttribute('data-busy') === '1') return;
      btn.setAttribute('data-busy', '1');
      var tok = btn.getAttribute('data-effort-test') || '380 tok';
      var testingText = btn.getAttribute('data-testing') || '實測中…';
      var toastMsg = btn.getAttribute('data-toast') || '';
      btn.classList.remove('is-ok');
      btn.textContent = testingText;
      window.setTimeout(function () {
        btn.classList.remove('primary');
        btn.classList.add('is-ok');
        btn.textContent = '✓ ' + tok;
        btn.removeAttribute('data-busy');
        if (toastMsg) showMochiToast(toastMsg + ' · ' + tok);
      }, 450);
    });
  });

  var checkinBtn = $('#pCheckinBtn');
  if (checkinBtn) {
    checkinBtn.addEventListener('click', function () {
      var done = checkinBtn.getAttribute('data-done') || '今日已簽完';
      checkinBtn.classList.remove('primary');
      checkinBtn.classList.add('is-ok');
      checkinBtn.textContent = '✓ ' + done;
      showMochiToast(done);
    });
  }

  var actRangeBtns = $$('[data-act-range]');
  var actReqEl = $('#pActReq');
  var actTokEl = $('#pActTok');
  var actReqLabelEl = $('#pActReqLabel');
  var actTokLabelEl = $('#pActTokLabel');
  actRangeBtns.forEach(function (btn) {
    btn.addEventListener('click', function () {
      actRangeBtns.forEach(function (b) {
        var on = b === btn;
        b.classList.toggle('on', on);
        b.setAttribute('aria-pressed', on ? 'true' : 'false');
      });
      if (actReqEl) actReqEl.textContent = btn.getAttribute('data-req') || '4,185';
      if (actTokEl) actTokEl.textContent = btn.getAttribute('data-tok') || '26.2M';
      if (actReqLabelEl && btn.getAttribute('data-req-label')) actReqLabelEl.textContent = btn.getAttribute('data-req-label');
      if (actTokLabelEl && btn.getAttribute('data-tok-label')) actTokLabelEl.textContent = btn.getAttribute('data-tok-label');
    });
  });

  /* ------------------------------------------------------------------
     手機模擬器：額度環「已用 / 剩餘」
     ------------------------------------------------------------------ */
  var quotaBtns = $$('[data-quota]');

  function setQuotaMode(mode) {
    quotaBtns.forEach(function (btn) {
      var on = btn.getAttribute('data-quota') === mode;
      btn.classList.toggle('on', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });

    $$('.p-ring').forEach(function (ring) {
      ['a', 'b'].forEach(function (key) {
        var raw = ring.getAttribute('data-used-' + key);
        if (raw === null || raw === '') return;
        var used = Number(raw);
        if (isNaN(used)) return;
        var value = mode === 'used' ? used : Math.max(0, 100 - used);

        var circle = ring.querySelector('[data-ring="' + key + '"]');
        if (circle) circle.style.strokeDasharray = value + ' 100';

        var num = ring.querySelector('[data-ring-num="' + key + '"]');
        if (num) num.textContent = value + '%';
      });
    });
  }

  quotaBtns.forEach(function (btn) {
    btn.addEventListener('click', function () {
      setQuotaMode(btn.getAttribute('data-quota'));
    });
  });
  setQuotaMode('left');

  /* ------------------------------------------------------------------
     Bento：分配模式切換
     ------------------------------------------------------------------ */
  var strategyChips = $$('.chip-row .chip');
  var strategyNote = $('#strategyNote');

  strategyChips.forEach(function (chip) {
    chip.addEventListener('click', function () {
      strategyChips.forEach(function (c) { c.classList.toggle('on', c === chip); });
      if (strategyNote) strategyNote.textContent = chip.getAttribute('data-desc') || '';
    });
  });

  /* ------------------------------------------------------------------
     快速接入：客戶端與網路模式
     ------------------------------------------------------------------ */
  var HOSTS = { local: cfg.localHost, lan: cfg.lanHost };
  var KEY = cfg.demoKey;

  var CLIENTS = {
    claude: {
      label: 'Claude Code',
      code: 'export ANTHROPIC_BASE_URL="http://{HOST}"\n' +
            'export ANTHROPIC_AUTH_TOKEN="{KEY}"\n' +
            'claude --model group/daily'
    },
    codex: {
      label: 'Codex CLI',
      code: 'export OPENAI_BASE_URL="http://{HOST}/v1"\n' +
            'export OPENAI_API_KEY="{KEY}"\n' +
            'codex --model group/daily'
    },
    opencode: {
      label: 'OpenCode',
      code: '{\n' +
            '  "$schema": "https://opencode.ai/config.json",\n' +
            '  "provider": {\n' +
            '    "magpie": {\n' +
            '      "npm": "@ai-sdk/openai-compatible",\n' +
            '      "options": {\n' +
            '        "baseURL": "http://{HOST}/v1",\n' +
            '        "apiKey": "{KEY}"\n' +
            '      },\n' +
            '      "models": {\n' +
            '        "group/daily": {}\n' +
            '      }\n' +
            '    }\n' +
            '  }\n' +
            '}'
    },
    cherry: {
      label: 'Cherry Studio',
      code: '# Cherry Studio → 設定 → 模型服務 → 新增\n' +
            'API 位址：http://{HOST}/v1\n' +
            'API 金鑰：{KEY}\n' +
            '模型 ID：group/daily'
    },
    curl: {
      label: 'curl 測試',
      code: 'curl http://{HOST}/v1/chat/completions \\\n' +
            '  -H "Authorization: Bearer {KEY}" \\\n' +
            '  -H "Content-Type: application/json" \\\n' +
            '  -d \'{"model":"group/daily","messages":[{"role":"user","content":"Hello"}]}\''
    }
  };

  var clientDataEl = $('#clientExamples');
  if (clientDataEl) {
    try {
      var customClients = JSON.parse(clientDataEl.textContent);
      if (customClients && typeof customClients === 'object') CLIENTS = customClients;
    } catch (e) {}
  }

  var connectState = { client: 'claude', host: 'lan' };
  var codeEl = $('#connectCode');
  var codeLabel = $('#codeLabel');
  var copyCodeBtn = $('#copyCode');

  function renderCode() {
    var client = CLIENTS[connectState.client] || CLIENTS.claude;
    var host = HOSTS[connectState.host] || HOSTS.lan;
    var text = client.code
      .replace(/\{HOST\}/g, host)
      .replace(/\{KEY\}/g, KEY);

    if (codeEl) codeEl.textContent = text;
    if (codeLabel) {
      codeLabel.textContent = client.label + ' · ' +
        (connectState.host === 'lan' ? TEXT.lanShare : TEXT.localLoop);
    }
    $$('[data-connect-hint]').forEach(function (el) {
      el.hidden = el.getAttribute('data-connect-hint') !== connectState.host;
    });
  }

  var clientTabsEl = $('.client-tabs');
  var clientTabsWrap = clientTabsEl ? clientTabsEl.closest('.client-tabs-wrap') : null;

  function updateClientTabsFade() {
    if (!clientTabsEl || !clientTabsWrap) return;
    var overflow = clientTabsEl.scrollWidth > clientTabsEl.clientWidth + 1;
    var atEnd = clientTabsEl.scrollLeft + clientTabsEl.clientWidth >= clientTabsEl.scrollWidth - 1;
    clientTabsWrap.classList.toggle('has-overflow', overflow);
    clientTabsWrap.classList.toggle('at-end', atEnd);
  }

  function revealClientTab(btn) {
    if (!clientTabsEl || !btn) return;
    var tabRect = btn.getBoundingClientRect();
    var listRect = clientTabsEl.getBoundingClientRect();
    if (tabRect.left < listRect.left) {
      clientTabsEl.scrollLeft -= (listRect.left - tabRect.left) + 8;
    } else if (tabRect.right > listRect.right) {
      clientTabsEl.scrollLeft += (tabRect.right - listRect.right) + 8;
    }
    updateClientTabsFade();
  }

  if (clientTabsEl) {
    clientTabsEl.addEventListener('scroll', updateClientTabsFade, { passive: true });
    window.addEventListener('resize', updateClientTabsFade);
    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(updateClientTabsFade);
    }
    updateClientTabsFade();
  }

  $$('.client-tabs [data-client]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      connectState.client = btn.getAttribute('data-client');
      $$('.client-tabs [data-client]').forEach(function (b) {
        var on = b === btn;
        b.classList.toggle('on', on);
        b.setAttribute('aria-selected', on ? 'true' : 'false');
      });
      renderCode();
      revealClientTab(btn);
    });
  });

  $$('.net-switch [data-host]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      connectState.host = btn.getAttribute('data-host');
      $$('.net-switch [data-host]').forEach(function (b) {
        var on = b === btn;
        b.classList.toggle('on', on);
        b.setAttribute('aria-pressed', on ? 'true' : 'false');
      });
      renderCode();
    });
  });

  /* ------------------------------------------------------------------
     複製工具
     ------------------------------------------------------------------ */
  function copyText(text, btn, labelEl) {
    var originalLabel = btn ? btn.getAttribute('aria-label') : null;
    var originalText = labelEl ? labelEl.textContent : null;

    function reset() {
      if (!btn) return;
      btn.classList.remove('copied');
      if (originalLabel !== null) btn.setAttribute('aria-label', originalLabel);
      else btn.removeAttribute('aria-label');
      if (labelEl && originalText !== null) labelEl.textContent = originalText;
    }

    function finish(ok) {
      if (!btn) return;
      if (ok) {
        btn.classList.add('copied');
        btn.setAttribute('aria-label', TEXT.copied);
        if (labelEl) labelEl.textContent = TEXT.copied;
        showMochiToast(TEXT.copied);
        window.setTimeout(reset, 1800);
      } else if (labelEl) {
        labelEl.textContent = TEXT.copyFailed;
        window.setTimeout(reset, 1800);
      }
    }

    function fallback() {
      var ta = null;
      try {
        ta = document.createElement('textarea');
        ta.value = text;
        ta.setAttribute('readonly', '');
        ta.setAttribute('aria-hidden', 'true');
        ta.tabIndex = -1;
        // 放在視口內的 1px 透明元素：focus / select 不會觸發瀏覽器捲動
        ta.style.position = 'fixed';
        ta.style.top = '0';
        ta.style.left = '0';
        ta.style.width = '1px';
        ta.style.height = '1px';
        ta.style.padding = '0';
        ta.style.border = '0';
        ta.style.opacity = '0';
        ta.style.pointerEvents = 'none';
        document.body.appendChild(ta);
        ta.focus({ preventScroll: true });
        ta.select();
        var ok = document.execCommand('copy');
        document.body.removeChild(ta);
        ta = null;
        finish(ok);
      } catch (e) {
        if (ta && ta.parentNode) ta.parentNode.removeChild(ta);
        finish(false);
      }
    }

    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(text).then(function () {
        finish(true);
      }, fallback);
    } else {
      fallback();
    }
  }

  if (copyCodeBtn) {
    copyCodeBtn.addEventListener('click', function () {
      if (codeEl) copyText(codeEl.textContent, copyCodeBtn, $('span', copyCodeBtn));
    });
  }

  var hashCopy = $('.hash-copy');
  if (hashCopy) {
    hashCopy.addEventListener('click', function () {
      var hash = $('[data-sha]');
      if (hash) copyText(hash.textContent.trim(), hashCopy, null);
    });
  }

  /* ------------------------------------------------------------------
     保活指南分頁
     ------------------------------------------------------------------ */
  var deviceBtns = $$('.device-tabs [data-device]');
  var devicePanels = $$('.device-panel[data-device-panel]');

  deviceBtns.forEach(function (btn) {
    btn.addEventListener('click', function () {
      var name = btn.getAttribute('data-device');
      deviceBtns.forEach(function (b) {
        var on = b === btn;
        b.classList.toggle('on', on);
        b.setAttribute('aria-selected', on ? 'true' : 'false');
      });
      devicePanels.forEach(function (panel) {
        panel.hidden = panel.getAttribute('data-device-panel') !== name;
      });
    });
  });

  /* ------------------------------------------------------------------
     FAQ 手風琴
     ------------------------------------------------------------------ */
  $$('.faq-item').forEach(function (item) {
    var question = $('.faq-q', item);
    if (!question) return;
    question.addEventListener('click', function () {
      var open = item.classList.toggle('open');
      question.setAttribute('aria-expanded', open ? 'true' : 'false');
    });
  });

  /* ------------------------------------------------------------------
     完整版本紀錄展開
     ------------------------------------------------------------------ */
  var releaseMore = $('#releaseMore');
  if (releaseMore) {
    releaseMore.addEventListener('click', function () {
      var expanded = releaseMore.getAttribute('aria-expanded') === 'true';
      $$('.release-list .release-item').slice(3).forEach(function (item) {
        item.hidden = expanded;
      });
      releaseMore.setAttribute('aria-expanded', expanded ? 'false' : 'true');
      releaseMore.textContent = expanded ? TEXT.expand : TEXT.collapse;
    });
  }

  /* ------------------------------------------------------------------
     品牌跑馬燈：複製一組以無縫循環
     ------------------------------------------------------------------ */
  $$('[data-marquee]').forEach(function (row) {
    var track = $('.marquee-track', row);
    var group = $('.marquee-group', row);
    if (!track || !group) return;

    var clone = group.cloneNode(true);
    clone.setAttribute('aria-hidden', 'true');
    $$('.brand-tile', clone).forEach(function (tile) {
      tile.tabIndex = -1;
      tile.removeAttribute('aria-label');
    });
    track.appendChild(clone);
  });

  /* ------------------------------------------------------------------
     區塊進場動效（僅觸發一次）
     ------------------------------------------------------------------ */
  var revealEls = $$('.reveal');
  var reduceMotion = window.matchMedia &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  if (!('IntersectionObserver' in window) || reduceMotion) {
    revealEls.forEach(function (el) { el.classList.add('in'); });
  } else {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          entry.target.classList.add('in');
          io.unobserve(entry.target);
        }
      });
    }, { threshold: 0.15, rootMargin: '0px 0px -40px 0px' });
    revealEls.forEach(function (el) { io.observe(el); });
  }

  /* ------------------------------------------------------------------
     套用設定
     ------------------------------------------------------------------ */
  function applyConfig() {
    $$('[data-version]').forEach(function (el) { el.textContent = cfg.version; });
    $$('[data-size]').forEach(function (el) { el.textContent = cfg.size; });
    var hasUrl = hasValidUrl();
    var hasSha = hasValidSha();
    $$('script[type="application/ld+json"]').forEach(function (el) {
      try {
        var data = JSON.parse(el.textContent);
        if (data && data.softwareVersion !== undefined) {
          data.softwareVersion = String(cfg.version || '').replace(/^v/i, '');
          el.textContent = JSON.stringify(data, null, 2);
        }
      } catch (e) { /* 非 JSON-LD 或格式異常：略過 */ }
    });
    $$('[data-apk-link]').forEach(function (el) {
      if (hasUrl) {
        el.href = cfg.apkUrl;
        el.hidden = false;
      } else {
        el.removeAttribute('href');
        el.hidden = true;
      }
    });
    $$('[data-sha]').forEach(function (el) { el.textContent = cfg.sha256 || ''; });
    $$('.hash-block').forEach(function (el) { el.hidden = !(hasUrl && hasSha); });
    $$('.hash-copy').forEach(function (el) { el.hidden = !(hasUrl && hasSha); });
    $$('[data-sha-missing]').forEach(function (el) {
      el.textContent = TEXT.shaMissing;
      el.hidden = !(hasUrl && !hasSha);
    });
    renderMirrors(hasUrl);

    [
      ['data-repo-link', 'repoUrl'],
      ['data-issues-link', 'issuesUrl'],
      ['data-releases-link', 'releasesUrl'],
      ['data-upstream-link', 'upstreamUrl'],
      ['data-license-link', 'licenseUrl']
    ].forEach(function (pair) {
      var value = cfg[pair[1]];
      if (!value) return;
      $$('[' + pair[0] + ']').forEach(function (el) { el.href = value; });
    });
  }

  function renderQr() {
    var box = $('#qrCode');
    if (!box) return;
    var card = box.closest('.qr-card');
    if (!hasValidUrl()) {
      box.textContent = '';
      box.hidden = true;
      if (card) card.hidden = true;
      return;
    }
    box.hidden = false;
    if (card) card.hidden = false;
    if (typeof window.qrcode !== 'function') return;
    try {
      var qr = window.qrcode(0, 'M');
      qr.addData(cfg.apkUrl);
      qr.make();
      box.innerHTML = qr.createSvgTag({
        cellSize: 8,
        margin: 2,
        scalable: true,
        alt: TEXT.qrAlt
      });
    } catch (e) {
      box.textContent = TEXT.qrFail;
    }
  }

  /* ------------------------------------------------------------------
     版本資料同步（可選）：assets/data/release.json
     ------------------------------------------------------------------ */
  function renderReleases(list) {
    var container = $('.release-list');
    if (!container) return;

    container.textContent = '';
    list.forEach(function (rel, index) {
      var article = document.createElement('article');
      article.className = 'release-item';

      var ver = document.createElement('div');
      ver.className = 'release-ver';

      var version = document.createElement('span');
      version.className = 'mono';
      version.textContent = rel.version || '';
      ver.appendChild(version);

      if (index === 0) {
        var tag = document.createElement('span');
        tag.className = 'release-tag';
        tag.textContent = TEXT.latest;
        ver.appendChild(tag);
      }

      var p = document.createElement('p');
      var noteText = String(rel[RELEASE_NOTES_KEY] || rel.notes || '');
      var points = noteText
        .split(/\s*[·•]\s*(?=[\u4e00-\u9fff「『（(])|\r?\n+/)
        .map(function (part) { return part.trim(); })
        .filter(Boolean);
      if (points.length > 1) {
        p.className = 'release-points';
        points.forEach(function (point) {
          var span = document.createElement('span');
          span.className = 'release-point';
          span.textContent = point;
          p.appendChild(span);
        });
      } else {
        p.textContent = noteText;
      }

      article.appendChild(ver);
      article.appendChild(p);
      if (index >= 3) {
        article.hidden = true;
        article.setAttribute('data-release-item', '');
      }
      container.appendChild(article);
    });

    var more = $('#releaseMore');
    if (more) {
      if (list.length <= 3) {
        more.hidden = true;
      } else {
        more.hidden = false;
        more.setAttribute('aria-expanded', 'false');
        more.textContent = TEXT.expand;
      }
    }
  }

  function applyReleaseData(data) {
    if (!data) return;
    if (data.version) cfg.version = data.version;
    if (data.size) cfg.size = data.size;
    if (typeof data.apkUrl === 'string') cfg.apkUrl = data.apkUrl;
    if (typeof data.sha256 === 'string') cfg.sha256 = data.sha256;
    if (Array.isArray(data.mirrors)) cfg.downloadMirrors = data.mirrors;
    if (Array.isArray(data.releases) && data.releases.length) {
      renderReleases(data.releases);
    }
    applyConfig();
    renderQr();
    renderCode();
    applyPendingScroll();
  }

  /* ------------------------------------------------------------------
     捲動工具：瞬間定位（不受任何 smooth 設定影響）
     ------------------------------------------------------------------ */
  function jumpTo(y) {
    var prev = docEl.style.scrollBehavior;
    docEl.style.scrollBehavior = 'auto';
    window.scrollTo(0, y);
    if (prev) docEl.style.scrollBehavior = prev;
    else docEl.style.removeProperty('scroll-behavior');
  }

  /* ------------------------------------------------------------------
     語言切換：保留閱讀位置
     舊版會把 location.hash 帶到新頁面（window.location.href = base + hash），
     只要網址上留有 #disclaimer / #download，換語言後新頁面就會自動滾到
     該區塊。改為記錄捲動位置，換頁後原位還原。
     ------------------------------------------------------------------ */
  var SCROLL_KEY = 'magpie-lang-scroll';
  var pendingScroll = null;
  var userMoved = false;

  try {
    var savedScroll = sessionStorage.getItem(SCROLL_KEY);
    if (savedScroll !== null) {
      sessionStorage.removeItem(SCROLL_KEY);
      var savedY = parseInt(savedScroll, 10);
      if (isFinite(savedY) && savedY > 0) pendingScroll = savedY;
    }
  } catch (e) {}

  ['wheel', 'touchmove', 'keydown'].forEach(function (type) {
    window.addEventListener(type, function () { userMoved = true; }, { passive: true });
  });

  function applyPendingScroll() {
    if (pendingScroll === null) return;
    if (userMoved) { pendingScroll = null; return; }
    jumpTo(pendingScroll);
  }

  $$('a[data-lang-switch]').forEach(function (link) {
    link.addEventListener('click', function () {
      try {
        sessionStorage.setItem(SCROLL_KEY, String(Math.round(window.scrollY)));
      } catch (e) {}
    });
  });

  /* ------------------------------------------------------------------
     頁內錨點：平滑捲動
     不再依賴 html { scroll-behavior: smooth } —— 那會讓瀏覽器自發的
     focus / 還原捲動也變成動畫，看起來就像「點了按鈕就自動往下滑」。
     ------------------------------------------------------------------ */
  document.addEventListener('click', function (event) {
    if (event.defaultPrevented || event.button !== 0) return;
    if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    var link = event.target && event.target.closest
      ? event.target.closest('a[href^="#"]')
      : null;
    if (!link) return;
    var id = link.getAttribute('href').slice(1);
    if (!id) return;
    var target = document.getElementById(id);
    if (!target) return;
    event.preventDefault();
    if (target.scrollIntoView) {
      target.scrollIntoView({
        behavior: reduceMotion ? 'auto' : 'smooth',
        block: 'start'
      });
    }
    if (history.replaceState) {
      try { history.replaceState(null, '', '#' + id); } catch (e) {}
    }
  });

  initMochiSegmented();
  updatePhoneNavLens();
  applyConfig();
  renderCode();
  renderQr();
  applyPendingScroll();
  window.addEventListener('load', function () {
    applyPendingScroll();
    refreshAllSliders();
  });

  /* ------------------------------------------------------------------
     發行版即時同步：GitHub Releases API
     發佈流程會直接把 APK 推到發行版，所以官網的版本號、
     下載連結、檔案大小與 SHA-256 一律以發行版當下狀態為準；
     assets/data/release.json 只是離線或 API 限流時的後備。
     ------------------------------------------------------------------ */
  var LIVE_CACHE_KEY = 'magpie-live-release';
  var STATIC_CACHE_KEY = 'magpie-release-static';
  var LIVE_CACHE_TTL = 5 * 60 * 1000;

  function repoSlug() {
    var match = /^https?:\/\/github\.com\/([^/]+\/[^/]+?)(?:\.git)?\/?$/.exec(String(cfg.repoUrl || ''));
    return match ? match[1] : '';
  }

  function formatSize(bytes) {
    if (!isFinite(bytes) || bytes <= 0) return '';
    var mb = bytes / 1048576;
    return mb >= 10 ? '~' + Math.round(mb) + ' MB' : '~' + mb.toFixed(1) + ' MB';
  }

  function stripMarkdown(text) {
    return String(text || '')
      .replace(/\[([^\]]+)\]\([^)]+\)/g, '$1')
      .replace(/\*\*([^*]+)\*\*/g, '$1')
      .replace(/__([^_]+)__/g, '$1')
      .replace(/[`>#]/g, '')
      .replace(/\s+/g, ' ')
      .trim();
  }

  function extractChangelog(body) {
    if (!body) return '';
    var items = String(body)
      .split(/\r?\n/)
      .map(function (line) { return line.trim(); })
      .filter(function (line) { return /^[-*]\s+/.test(line); })
      .map(function (line) { return stripMarkdown(line.replace(/^[-*]\s+/, '')); })
      .filter(Boolean);
    if (items.length) return items.join(' · ');
    return stripMarkdown(body).slice(0, 300);
  }

  function splitLanguageSections(body) {
    if (!body) return null;
    var text = String(body);
    var heading = /^#{2,4}\s*(繁體中文|繁体中文|正體中文|简体中文|簡體中文)\s*$/gm;
    var matches = [];
    var found;
    while ((found = heading.exec(text)) !== null) {
      matches.push({ index: found.index, length: found[0].length, name: found[1] });
    }
    if (matches.length < 2) return null;
    var sections = {};
    matches.forEach(function (match, index) {
      var start = match.index + match.length;
      var end = index + 1 < matches.length ? matches[index + 1].index : text.length;
      var key = /繁|正/.test(match.name) ? 'hant' : 'hans';
      var notes = extractChangelog(text.slice(start, end));
      if (notes && !sections[key]) sections[key] = notes;
    });
    return sections.hant && sections.hans ? sections : null;
  }

  function extractSha(text) {
    if (!text) return '';
    var value = String(text);
    var labelled = value.match(/(?:sha[- ]?256|checksum|校驗碼|雜湊)[^\n]*?([a-fA-F0-9]{64})/i);
    if (labelled) return labelled[1].toLowerCase();
    var plain = value.match(/\b([a-fA-F0-9]{64})\b/);
    return plain ? plain[1].toLowerCase() : '';
  }

  function extractAssetDigest(asset) {
    var digest = asset && typeof asset.digest === 'string' ? asset.digest : '';
    var match = /^sha256:([0-9a-f]{64})$/i.exec(digest.trim());
    return match ? match[1].toLowerCase() : '';
  }

  function toReleaseEntry(release) {
    var sections = splitLanguageSections(release.body || '');
    return {
      version: release.tag_name || release.name || '',
      date: (release.published_at || '').slice(0, 10),
      notes: (sections && sections.hant) || extractChangelog(release.body || ''),
      notesSimplified: (sections && sections.hans) || '',
      page: release.html_url || ''
    };
  }

  function fetchLiveRelease(slug) {
    return fetch('https://api.github.com/repos/' + slug + '/releases?per_page=10', {
      headers: { Accept: 'application/vnd.github+json' }
    }).then(function (response) {
      if (!response.ok) throw new Error('GitHub API ' + response.status);
      return response.json();
    }).then(function (list) {
      var published = (Array.isArray(list) ? list : []).filter(function (release) {
        return release && !release.draft;
      });
      if (!published.length) throw new Error('沒有可用的發行版');

      var latest = published[0];
      var assets = latest.assets || [];
      var apk = assets.filter(function (asset) { return /\.apk$/i.test(asset.name); })[0];
      var shaAsset = assets.filter(function (asset) { return /\.sha256$/i.test(asset.name); })[0];
      var entry = toReleaseEntry(latest);

      var live = {
        version: entry.version,
        date: entry.date,
        notes: entry.notes,
        notesSimplified: entry.notesSimplified,
        page: entry.page,
        size: apk ? formatSize(apk.size) : '',
        apkUrl: apk ? apk.browser_download_url : '',
        sha256: extractAssetDigest(apk) || extractSha(latest.body || ''),
        shaAssetUrl: shaAsset ? shaAsset.url : '',
        history: published.slice(1).map(toReleaseEntry)
      };

      if (live.sha256 || !live.shaAssetUrl) return live;
      return fetch(live.shaAssetUrl, { headers: { Accept: 'application/octet-stream' } })
        .then(function (response) { return response.ok ? response.text() : ''; })
        .then(function (text) {
          live.sha256 = extractSha(text) || live.sha256;
          return live;
        })
        .catch(function () { return live; });
    });
  }

  function readJsonCache(key) {
    try {
      var parsed = JSON.parse(localStorage.getItem(key) || 'null');
      return parsed && typeof parsed === 'object' ? parsed : null;
    } catch (e) {
      return null;
    }
  }

  function writeJsonCache(key, value) {
    try {
      localStorage.setItem(key, JSON.stringify(value));
    } catch (e) { /* 無痕模式或配額用盡：忽略 */ }
  }

  function readLiveCache() {
    var cached = readJsonCache(LIVE_CACHE_KEY);
    return cached && cached.data && cached.data.version ? cached : null;
  }

  function mergeReleases(live, staticList) {
    var list = [];
    var seen = {};
    function push(rel) {
      if (!rel || !rel.version || seen[rel.version]) return;
      seen[rel.version] = true;
      list.push(rel);
    }
    if (live) {
      push({
        version: live.version,
        date: live.date,
        notes: live.notes,
        notesSimplified: live.notesSimplified,
        page: live.page
      });
    }
    (live && live.history ? live.history : []).forEach(push);
    (staticList || []).forEach(push);
    return list;
  }

  function versionParts(version) {
    var raw = String(version || '').trim().replace(/^v/i, '');
    var mainPart = raw.split(/[-+]/)[0];
    var numbers = mainPart.split('.').map(function (part) {
      var n = parseInt(part, 10);
      return isFinite(n) ? n : 0;
    });
    var isPre = /-/.test(raw);
    if (isPre) numbers.push(-1);
    return numbers;
  }

  /* 比較版本：a 較新回傳 > 0，b 較新回傳 < 0，相同回傳 0 */
  function compareVersion(a, b) {
    var pa = versionParts(a);
    var pb = versionParts(b);
    var len = Math.max(pa.length, pb.length);
    for (var i = 0; i < len; i++) {
      var diff = (pa[i] || 0) - (pb[i] || 0);
      if (diff) return diff;
    }
    return 0;
  }

  function isOlderThan(live, staticData) {
    var staticVersion = staticData && staticData.version;
    if (!live || !live.version || !staticVersion) return false;
    return compareVersion(live.version, staticVersion) < 0;
  }

  function applyLive(live, staticData) {
    if (!live || !live.version) return;
    var staticList = (staticData && Array.isArray(staticData.releases)) ? staticData.releases : [];
    var sameVersion = !!(staticData && staticData.version === live.version);
    var sameEntry = staticList.filter(function (rel) { return rel && rel.version === live.version; })[0];
    var sameUrl = sameVersion && (!live.apkUrl || !staticData.apkUrl || live.apkUrl === staticData.apkUrl);

    var entry = {
      version: live.version,
      date: live.date || (sameEntry && sameEntry.date) || '',
      notes: live.notes || (sameEntry && sameEntry.notes) || TEXT.liveNotesFallback,
      notesSimplified: live.notesSimplified || (sameEntry && sameEntry.notesSimplified) || '',
      page: live.page || (sameEntry && sameEntry.page) || ''
    };

    applyReleaseData({
      version: live.version,
      size: live.size || (sameUrl ? staticData.size : ''),
      apkUrl: live.apkUrl || (sameVersion ? staticData.apkUrl : ''),
      sha256: live.sha256 || (sameUrl ? staticData.sha256 : ''),
      releases: mergeReleases(Object.assign({}, entry, {
        history: Array.isArray(live.history) ? live.history : []
      }), staticList)
    });
  }

  function syncLiveRelease(staticData) {
    var slug = repoSlug();
    if (!slug) return;

    var cached = readLiveCache();
    if (cached && isOlderThan(cached.data, staticData)) cached = null;
    if (cached && Date.now() - cached.at < LIVE_CACHE_TTL) {
      applyLive(cached.data, staticData);
      return;
    }

    fetchLiveRelease(slug)
      .then(function (live) {
        if (isOlderThan(live, staticData)) return;
        writeJsonCache(LIVE_CACHE_KEY, { at: Date.now(), data: live });
        applyLive(live, staticData);
      })
      .catch(function () {
        /* 限流、離線或 API 變動：沿用靜態資料；快取若仍比靜態資料新才套用 */
        if (cached && !isOlderThan(cached.data, staticData)) applyLive(cached.data, staticData);
      });
  }

  fetch(ROOT + 'assets/data/release.json', { cache: 'no-store' })
    .then(function (response) { return response.ok ? response.json() : null; })
    .then(function (data) {
      if (data) {
        writeJsonCache(STATIC_CACHE_KEY, data);
        applyReleaseData(data);
      } else {
        applyReleaseData(readJsonCache(STATIC_CACHE_KEY));
      }
      syncLiveRelease(data || readJsonCache(STATIC_CACHE_KEY));
    })
    .catch(function () {
      var cached = readJsonCache(STATIC_CACHE_KEY);
      applyReleaseData(cached);
      syncLiveRelease(cached);
    });
})();
