(function () {
  'use strict';

  document.documentElement.classList.add('js');

  var cfg = Object.assign({
    version: 'v0.7.4',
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
    demoKey: 'mgp_live_xxxxxxxxxxxx'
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
    latest: localText('data-latest-label', '最新')
  };

  function $(sel, root) { return (root || document).querySelector(sel); }
  function $$(sel, root) {
    return Array.prototype.slice.call((root || document).querySelectorAll(sel));
  }

  function hasValidDownload() {
    var url = String(cfg.apkUrl || '').trim();
    var sha = String(cfg.sha256 || '').trim().toLowerCase();
    if (!/^https:\/\//.test(url) || /YOUR-/.test(url)) return false;
    return /^[0-9a-f]{64}$/.test(sha);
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
      themeMeta.setAttribute('content', theme === 'dark' ? '#141316' : '#F2F2F7');
    }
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

  function setListen(mode) {
    var lan = mode === 'lan';
    var host = lan ? cfg.lanHost : cfg.localHost;
    var bracketEnd = host.lastIndexOf(']');
    var colon = host.lastIndexOf(':');
    var hasPort = colon > -1 && colon > bracketEnd;
    var ip = hasPort ? host.slice(0, colon) : host;
    var port = hasPort ? host.slice(colon + 1) : '3425';

    listenBtns.forEach(function (btn) {
      var on = btn.getAttribute('data-listen') === mode;
      btn.classList.toggle('on', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });

    var status = $('#p-gw-status');
    var addr = $('#p-gw-addr');
    var sub = $('#p-gw-sub');
    var url = $('#p-gw-url');

    if (status) status.textContent = lan ? TEXT.listenLan : TEXT.listenLocal;
    if (addr) addr.textContent = lan ? ('0.0.0.0:' + port + ' · ' + ip) : ('127.0.0.1:' + port + ' · ' + TEXT.localOnly);
    if (sub) sub.textContent = lan ? (TEXT.gateway + ' · 0.0.0.0:' + port) : (TEXT.gateway + ' · 127.0.0.1:' + port);
    if (url) url.textContent = 'http://' + host + '/v1';
  }

  listenBtns.forEach(function (btn) {
    btn.addEventListener('click', function () {
      setListen(btn.getAttribute('data-listen'));
    });
  });
  setListen('local');

  /* ------------------------------------------------------------------
     手機模擬器：開關
     ------------------------------------------------------------------ */
  $$('.p-toggle').forEach(function (toggle) {
    toggle.addEventListener('click', function () {
      var on = toggle.classList.toggle('on');
      toggle.setAttribute('aria-checked', on ? 'true' : 'false');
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
  setQuotaMode('used');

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
    var hasDownload = hasValidDownload();
    $$('[data-apk-link]').forEach(function (el) {
      if (hasDownload) {
        el.href = cfg.apkUrl;
        el.hidden = false;
      } else {
        el.removeAttribute('href');
        el.hidden = true;
      }
    });
    $$('[data-sha]').forEach(function (el) { el.textContent = cfg.sha256 || ''; });
    $$('.hash-block').forEach(function (el) { el.hidden = !hasDownload; });
    $$('.hash-copy').forEach(function (el) { el.hidden = !hasDownload; });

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
    if (!hasValidDownload()) {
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
      p.textContent = rel[RELEASE_NOTES_KEY] || rel.notes || '';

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

  applyConfig();
  renderCode();
  renderQr();
  applyPendingScroll();
  window.addEventListener('load', applyPendingScroll);

  fetch(ROOT + 'assets/data/release.json', { cache: 'no-store' })
    .then(function (response) { return response.ok ? response.json() : null; })
    .then(applyReleaseData)
    .catch(function () { /* 離線或檔案不存在時使用靜態設定 */ });
})();
