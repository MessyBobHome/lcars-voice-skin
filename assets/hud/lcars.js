// The LCARS console: the voice skin (full screen or docked) and the screensaver. Kiosk Satellite calls
// lcars.update(state) as the turn changes and lcars.level(value) with the voice level; the screensaver reads its
// options from the address's fragment. Layout and look are in lcars.css, the markup in index.html.
(function () {
  'use strict';
  var params = new URLSearchParams(location.search);
  // As a screensaver, Kiosk Satellite passes the settings in the address's fragment. ?mode=screensaver tries it.
  var saverOpts = null;
  if (location.hash.length > 1) {
    try { saverOpts = JSON.parse(decodeURIComponent(location.hash.slice(1))); } catch (e) { saverOpts = null; }
  }
  // New options that change only the fragment don't reload the page, as in the plugin's own screensaver view for a font
  // from Home Assistant: start again, so they show.
  if (saverOpts) window.addEventListener('hashchange', function () { location.reload(); });
  var saver = !!(saverOpts && saverOpts.mode === 'screensaver') || params.get('mode') === 'screensaver';
  var mode = !saver && params.get('mode') === 'docked' ? 'docked' : 'full';
  var root = document.documentElement.style;
  // Page-wide variables, each written only when it changes: a write restyles the whole page.
  var vars = {};
  function setVar(name, value) {
    value = String(value);
    if (vars[name] === value) return false;
    vars[name] = value;
    root.setProperty(name, value);
    return true;
  }
  // Between turns the plugin keeps the page loaded but out of sight (visible: false). It rests then: no clock, timers
  // or frames.
  var onScreen = true;
  var $ = function (id) { return document.getElementById(id); };
  var stage = $('stage'), dock = $('dock');
  var pills = Array.prototype.slice.call(document.querySelectorAll('.pill'));
  if (mode === 'docked') { dock.hidden = false; $('backdrop').hidden = true; }
  else { stage.hidden = false; }
  // Kept out of sight until it is drawn as it will stay: the plugin's settings in, the fonts loaded and everything
  // measured with them (see reveal), so the first frame shown is never at another size, font or color.
  stage.classList.add('booting'); dock.classList.add('booting');
  if (saver) stage.classList.add('saver');

  // ── Scale the canvas to the screen: 800 design pixels tall in landscape (1280×800 on an
  //    Echo Show 8 is exactly 1:1), 800 wide in portrait. ──
  function layout() {
    var w = window.innerWidth || 1280, h = window.innerHeight || 800, portrait = h > w;
    var s = portrait ? w / 800 : Math.min(h / 800, w / 1000);
    stage.classList.toggle('portrait', portrait);
    // What you said: up top on one line in landscape; in portrait, in the words as before.
    var home = portrait ? $('words') : $('asked'), before = portrait ? $('ansTag') : null;
    if ($('said').parentNode !== home) { home.insertBefore($('saidTag'), before); home.insertBefore($('said'), before); }
    stage.style.width = (w / s) + 'px';
    stage.style.height = (h / s) + 'px';
    stage.style.transform = 'scale(' + s + ')';
    scaleNow = s;
  }

  // ── Data cascade: rows of numbers, flickering as on the template. ──
  var COLS = [4, 7, 1, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 2], ROWS = 6;
  var cascade = $('cascade'), cells = [];
  function digits(n) {
    var r = Math.random(), len = r < 0.1 ? 0 : r < 0.28 ? Math.max(1, n - 2) : r < 0.42 ? Math.max(1, n - 1) : n, s = '';
    for (var i = 0; i < len; i++) s += Math.floor(Math.random() * 10);
    return s;
  }
  for (var r = 0; r < ROWS; r++) {
    var row = document.createElement('div');
    row.className = 'row';
    for (var c = 0; c < COLS.length; c++) {
      var span = document.createElement('span');
      span.style.minWidth = COLS[c] + 'ch';
      span.textContent = digits(COLS[c]);
      row.appendChild(span);
      cells.push(span);
    }
    cascade.appendChild(row);
  }
  // Whole numbers only: columns that don't fit are hidden, not cut. Returns how many were hidden.
  function fitCascade() {
    showCascade(0);
    var W = cascade.clientWidth, n = 0;
    for (var col = COLS.length - 1; col > 0; col--) {
      if (cascade.firstChild.scrollWidth <= W + 1) break;
      for (var rr = 0; rr < ROWS; rr++) cells[rr * COLS.length + col].hidden = true;
      n++;
    }
    return n;
  }
  // Hides the last n columns.
  function showCascade(n) {
    for (var i = 0; i < cells.length; i++) {
      var hide = i % COLS.length >= COLS.length - n;
      if (cells[i].hidden !== hide) cells[i].hidden = hide;
    }
  }

  // ── Audio monitor: VU ladders lit from the bottom, 070 at the top down to 000. ──
  var SEGS = ['c0', 'c0', 'c0', 'c0', 'c0', 'c0', 'c1', 'c1', 'c2', 'c2'];
  Array.prototype.forEach.call(document.querySelectorAll('.meter'), function (m) {
    var lad = m.querySelector('.ladder'), tk = m.querySelector('.ticks'), nm = m.querySelector('.nums');
    SEGS.forEach(function (cls) { var i = document.createElement('i'); i.className = cls; lad.appendChild(i); });
    for (var k = 0; k <= 14; k++) {
      var b = document.createElement('b');
      b.style.top = (k / 14 * 100) + '%';
      if (k % 2 === 0) b.className = 'm';
      tk.appendChild(b);
    }
    for (var n = 7; n >= 0; n--) { var s = document.createElement('span'); s.textContent = '0' + n + '0'; nm.appendChild(s); }
  });
  var markers = document.querySelectorAll('.marker');
  var ladders = Array.prototype.map.call(document.querySelectorAll('.ladder'), function (l) { return l.children; });
  var litNow = [-1, -1], markNow = [-1, -1], meterH = 300;
  // The ripple: 15 bars, the middle one showing the voice now, each pair out from it a moment older.
  var BARS = 15, HALF = 7, vbars = [], vb = $('vbars');
  for (var j = 0; j < BARS; j++) {
    var bi = document.createElement('i'), dist = Math.abs(j - HALF);
    bi.className = 'd' + (dist === 0 ? 0 : dist <= 2 ? 1 : dist <= 4 ? 2 : dist <= 6 ? 3 : 4);
    vb.appendChild(bi); vbars.push(bi);
  }
  var levels = [], lastSample = 0, barNow = [];
  var vu = $('vu'), vus = [];
  for (var q = 0; q < 8; q++) { var vi = document.createElement('i'); vu.appendChild(vi); vus.push(vi); }

  // ── Clock and stardate. ──
  // Stardates. TNG style reads like 41986.0: the century (24th is 4, so the 21st is 1), the year (TNG's season
  // digit; here the year's last digit), then 1,000 units across the year. 9 November 2026 is 16856.8. Continuous is
  // the earlier style, 1,000 a year counting on from 1946, so 2026 is in the 80000s and the years never repeat.
  function stardate(d) {
    var year = d.getFullYear(), start = new Date(year, 0, 1), end = new Date(year + 1, 0, 1);
    var through = (d - start) / (end - start) * 1000;
    var value;
    if (bannerSet.stardateStyle === 'Continuous') {
      value = (year - 1946) * 1000 + through;
    } else {
      var century = Math.floor((year - 1) / 100) + 1;
      value = (((century - 20) % 10 + 10) % 10) * 10000 + (year % 10) * 1000 + through;
    }
    // Down, never up, so the last moments of a year don't read as the next one.
    return (Math.floor(value * 10) / 10).toFixed(1);
  }
  // The Clock setting: 24-hour, or 12-hour with AM and PM.
  function pad(n) { return (n < 10 ? '0' : '') + n; }
  function timeParts(d, seconds) {
    var h = d.getHours(), m = pad(d.getMinutes()), s = seconds ? ':' + pad(d.getSeconds()) : '';
    var format = String(bannerSet.clockFormat || '24-hour');
    var ampm = format === '12-hour, no AM/PM' ? '' : (h < 12 ? 'AM' : 'PM');
    if (format.indexOf('12-hour') === 0) return { time: ((h + 11) % 12 + 1) + ':' + m + s, ampm: ampm };
    return { time: pad(h) + ':' + m + s, ampm: '' };
  }
  function timeText(d, seconds) { var p = timeParts(d, seconds); return p.time + (p.ampm ? ' ' + p.ampm : ''); }
  var DAYS = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
  var MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
  // Sidebar readings: a block with a row shows that text; the others keep their LCARS codes, time, stardate, status
  // and voice level.
  var SIDEBAR = { sb1: ['p1', 'LCARS'], sb2: ['clockLbl', null], sb3: ['sdLbl', null], sb4: ['p4', '04-765466'],
    sb5: ['modeLbl', null], sb6: ['lvLbl', null], sb7: ['p7', '07-224353'] };
  var sideNow = {};
  function sideOwn(id) { return Object.keys(sideNow).some(function (k) { return SIDEBAR[k][0] === id; }); }
  function applySidebar(texts) {
    var next = {};
    Object.keys(SIDEBAR).forEach(function (k) { if (typeof texts[k] === 'string' && texts[k].trim()) next[k] = texts[k].trim(); });
    Object.keys(SIDEBAR).forEach(function (k) {
      var el = $(SIDEBAR[k][0]);
      if (next[k]) setText(el, next[k]);
      else if (sideNow[k] && SIDEBAR[k][1]) setText(el, SIDEBAR[k][1]);
    });
    var released = Object.keys(sideNow).some(function (k) { return !next[k]; });
    sideNow = next;
    if (released) { lastLvText = ''; clock(); showPhase(); }
  }
  function clock() {
    if (!onScreen) return;
    var now = new Date();
    if (!sideOwn('clockLbl')) setText($('clockLbl'), timeText(now, true));
    if (!sideOwn('sdLbl')) setText($('sdLbl'), 'SD ' + stardate(now));
    if (saver) {
      var p = timeParts(now, false), el = $('cfTime');
      var html = p.time + (p.ampm ? '<small>' + p.ampm + '</small>' : '');
      if (el.innerHTML !== html) { el.innerHTML = html; fitClock(); }
      setText($('cfDate'), DAYS[now.getDay()] + ' ' + now.getDate() + ' ' + MONTHS[now.getMonth()] + ' ' + now.getFullYear());
      var place = (bannerSet.room && String(bannerSet.room).trim()) || roomNow;
      setText($('cfSd'), 'Stardate ' + stardate(now) + (place ? ' \u2022 ' + place : ''));
    }
    showBanner();
  }

  // ── The banner: typed text with {room}, {device}, {stardate} and {time}, the room, or the device name. ──
  var bannerSet = {}, roomNow = '', deviceNow = '', bannerNow = null, alertNow = null;
  function bannerText() {
    if (alertNow) return typed(alertNow.label) || alertNow.banner;
    var room = (bannerSet.room && String(bannerSet.room).trim()) || roomNow || deviceNow;
    var source = bannerSet.bannerSource || 'Custom text';
    if (source === 'Room') return room || 'LCARS';
    if (source === 'Device name') return deviceNow || 'LCARS';
    var text = bannerSet.banner == null ? 'LCARS ACCESS 47' : String(bannerSet.banner);
    var now = new Date();
    return text.replace(/\{room\}/gi, room).replace(/\{device\}/gi, deviceNow)
      .replace(/\{stardate\}/gi, stardate(now))
      .replace(/\{time\}/gi, timeText(now, false))
      .replace(/\s+/g, ' ').trim();
  }
  function showBanner() {
    var text = bannerText();
    if (text === bannerNow) return;
    bannerNow = text;
    var el = $('banner');
    el.textContent = text; el.hidden = !text;
    fitBanner();
    if (trayGeo) drawTrays();
  }
  // A long room name shrinks to fit beside the sidebar instead of running into it.
  // What you said, up top: smaller only if Kiosk Satellite's Text size makes it taller than its space.
  function fitAsked() {
    var box = $('asked');
    if (mode !== 'full' || box.hidden) return;
    var f = 1;
    box.style.setProperty('--qfit', '1');
    while (box.scrollHeight > box.clientHeight + 1 && f > 0.4) { f -= 0.05; box.style.setProperty('--qfit', f.toFixed(2)); }
  }
  function fitBanner() {
    var el = $('banner');
    if (mode !== 'full' || el.hidden) return;
    var room = stage.offsetWidth - parseFloat(getComputedStyle(stage).getPropertyValue('--L')) - 30;
    // In landscape the banner keeps to the right of what you said, over the picture frame.
    if (!stage.classList.contains('portrait')) room = Math.min(room, parseFloat(getComputedStyle(stage).getPropertyValue('--pww')) - 44);
    var f = 1;
    setVar('--bfit', '1');
    while (el.offsetWidth > room && f > 0.4) { f -= 0.05; setVar('--bfit', f.toFixed(2)); }
  }
  clock();
  setInterval(clock, 1000);

  // ── Settings: color era, text sizes and the rest. ──
  // Eras after thelcars.com/colors.php, each color given a role in the console.
  var ROLES = ['primary', 'secondary', 'accent', 'highlight', 'alert', 'text', 'aux', 'readout', 'bright'];
  var ERAS = {
    'Classic': {primary: '#8899ff', secondary: '#d29b7f', accent: '#eb943a', highlight: '#baa4e5', alert: '#cf4f4f', text: '#fcc19f', aux: '#ea9c72', readout: '#8899ff', bright: '#fcc19f'},
    'Nemesis Blue': {primary: '#6699ff', secondary: '#2266ff', accent: '#ff8833', highlight: '#88bbff', alert: '#da2537', text: '#ebf0ff', aux: '#d1a16c', readout: '#88bbff', bright: '#ebf0ff'},
    'Lower Decks': {primary: '#ff7700', secondary: '#ffcc99', accent: '#ff9911', highlight: '#ffaa44', alert: '#ff4400', text: '#ffeecc', aux: '#cc5500', readout: '#ffcc99', bright: '#ffeecc'},
    'Lower Decks PADD': {primary: '#5588ee', secondary: '#99ccff', accent: '#88eeff', highlight: '#7799dd', alert: '#ff3500', text: '#f3f3fc', aux: '#66ccff', readout: '#99ccff', bright: '#f3f3fc'},
    'Picard': {primary: '#37a6d1', secondary: '#9ea5ba', accent: '#ff6753', highlight: '#41c4f7', alert: '#e7442a', text: '#f3f4f7', aux: '#ff977b', readout: '#d2d5df', bright: '#f3f4f7'},
    'Voyager': {primary: '#55a7ff', secondary: '#cc9966', accent: '#fb9004', highlight: '#ffbb33', alert: '#ff3300', text: '#ffe1ca', aux: '#e98181', readout: '#99ccff', bright: '#e6f2ff'}
  };
  var TEXT = { textAnswer: 'answer', textCommand: 'command', textTags: 'tags', textBanner: 'banner', textStatus: 'status',
    textLabels: 'labels', textData: 'data', textMeter: 'meter', textDocked: 'docked',
    textClock: 'clock', textClockInfo: 'clockinfo', textWeather: 'weather' };
  // Each size's top: as large as it grows on an Echo Show 8 before it would run into its neighbours. Text sizes'
  // Larger and Largest arrive as 150 and 200, and are spread over each part's own range: 200 is its top.
  var TEXT_MAX = { textCommand: 1.25, textBanner: 1.2, textStatus: 1.5, textLabels: 1.5, textData: 1.2, textMeter: 1.25,
    textClock: 1.5, textClockInfo: 1.25, textWeather: 1.2 };
  var lastLook = '';
  // The shades the page uses: d (dim) for resting buttons, m and s for the frozen readout and the weather frame.
  var SHADE = { d: 0.45, m: 0.75, s: 0.86 };
  var SHADES = { primary: ['d'], secondary: ['d', 's'], accent: ['d', 'm'], highlight: ['d'] };
  function shade(hex, f) {
    var n = parseInt(hex.slice(1), 16);
    return 'rgb(' + Math.round((n >> 16 & 255) * f) + ',' + Math.round((n >> 8 & 255) * f) + ',' + Math.round((n & 255) * f) + ')';
  }
  function validColor(v) { return typeof v === 'string' && /^#[0-9a-fA-F]{6}$/.test(v) ? v.toLowerCase() : null; }
  // An entity's state names the era: case, spaces, dashes and underscores don't matter.
  function eraFromState(state) {
    var want = String(state || '').toLowerCase().replace(/[^a-z0-9]/g, '');
    if (want === 'custom') return 'Custom';
    var found = 'Classic';
    Object.keys(ERAS).forEach(function (name) { if (name.toLowerCase().replace(/[^a-z0-9]/g, '') === want) found = name; });
    return found;
  }
  // The alerts, each replacing the era while it is on. Red is thelcars.com's Red Alert theme; yellow and blue follow
  // its pattern in amber and in blue, with a slower pulse.
  var ALERTS = {
    'Yellow alert': { banner: 'YELLOW ALERT', label: 'labelYellowAlert', pulse: '#ffaa00', text: '#ffcc33', period: 2,
      colors: { primary: '#ffaa00', secondary: '#f7f7f7', accent: '#ffcc33', highlight: '#dfdfdf', alert: '#ff8800',
        text: '#f7f7f7', aux: '#ffaa00', readout: '#dfdfdf', bright: '#ffffff' } },
    'Red alert': { banner: 'RED ALERT', label: 'labelRedAlert', pulse: '#cc0000', text: '#ff0000', period: 1,
      colors: { primary: '#cc0000', secondary: '#f7f7f7', accent: '#ff0000', highlight: '#dfdfdf', alert: '#ee0000',
        text: '#f7f7f7', aux: '#cc0000', readout: '#dfdfdf', bright: '#ffffff' } },
    'Blue alert': { banner: 'BLUE ALERT', label: 'labelBlueAlert', pulse: '#2a5cff', text: '#4d8dff', period: 1.5,
      colors: { primary: '#2a5cff', secondary: '#f7f7f7', accent: '#4d8dff', highlight: '#dfdfdf', alert: '#1a3fd6',
        text: '#f7f7f7', aux: '#2a5cff', readout: '#dfdfdf', bright: '#ffffff' } }
  };
  // Applies the colors and text sizes. Returns true when the layout needs measuring again.
  function applyLook(set, eraState) {
    var name = set.era === 'Follow Home Assistant' ? eraFromState(eraState) : set.era;
    var era = ERAS[name] || ERAS.Classic, colors = {};
    ROLES.forEach(function (r) {
      var key = 'color' + r.charAt(0).toUpperCase() + r.slice(1);
      colors[r] = name === 'Custom' ? (validColor(set[key]) || ERAS.Classic[r]) : era[r];
    });
    if (alertNow) colors = alertNow.colors;
    var sizes = {};
    Object.keys(TEXT).forEach(function (k) {
      var v = Number(set[k]);
      var top = TEXT_MAX[k] || 2, f = v / 100;
      sizes[TEXT[k]] = !isFinite(v) || v <= 0 ? 1 : f <= 1 ? Math.max(0.5, f) : Math.min(top, 1 + (f - 1) * (top - 1));
    });
    var look = JSON.stringify([colors, sizes]);
    if (look === lastLook) return false;
    lastLook = look;
    ROLES.forEach(function (r) {
      setVar('--' + r, colors[r]);
      (SHADES[r] || []).forEach(function (x) { setVar('--' + r + '-' + x, shade(colors[r], SHADE[x])); });
    });
    Object.keys(sizes).forEach(function (k) { setVar('--t-' + k, String(sizes[k])); });
    return true;
  }

  // ── Phase: listening, thinking, answering or done. ──
  var phase = 'listening', reactive = true;
  var LABEL = { listening: 'LISTENING', thinking: 'PROCESSING', answering: 'RESPONDING', done: 'STANDING BY' };
  var SHORT = { listening: 'LISTEN', thinking: 'PROCESS', answering: 'RESPOND', done: 'STANDBY' };
  var SCOPE = { listening: 'VOCAL INPUT MONITOR', thinking: 'COMPUTER CORE ACCESS', answering: 'AUDIO OUTPUT MONITOR', done: 'SUBSPACE MONITOR IDLE' };
  // Labels from the settings; empty ones keep these defaults. The sidebar and docked cap use a short form unless
  // a label is typed.
  var LABEL_KEYS = { listening: 'labelListening', thinking: 'labelProcessing', answering: 'labelResponding', done: 'labelStandby' };
  var MONITOR_KEYS = { listening: 'monitorListening', thinking: 'monitorProcessing', answering: 'monitorResponding', done: 'monitorStandby' };
  var labelSet = {}, labelsNow = null, answerFontNow = '';
  // The Font setting's built-in choices, and the class that sets each. Anything else, such as Custom before its font
  // is here, is Antonio, the body's own font.
  var FONT_CLASS = {'Antonio': 'af-antonio', 'Atkinson Hyperlegible': 'af-atkinson', 'Oswald': 'af-oswald', 'League Gothic': 'af-league',
    'Barlow Condensed': 'af-barlow', 'Saira Condensed': 'af-saira', 'Fjalla One': 'af-fjalla', 'Roboto Condensed': 'af-roboto',
    'Big Shoulders Display': 'af-shoulders'};
  function typed(key) { var v = labelSet[key]; return typeof v === 'string' && v.trim() ? v.trim() : ''; }
  function label(p) { return typed(LABEL_KEYS[p]) || LABEL[p]; }
  function shortLabel(p) { return typed(LABEL_KEYS[p]) || SHORT[p]; }
  // Returns whether it changed.
  function setText(el, text) { if (el.textContent === text) return false; el.textContent = text; return true; }
  function applyLabels() {
    pills.forEach(function (p) { setText(p, label(p.dataset.phase)); });
    var prompt = typed('labelPrompt') || 'AWAITING VOCAL INPUT';
    setText($('prompt'), prompt); setText($('dprompt'), prompt);
    setText($('saidTag'), typed('labelInput') || 'INPUT');
    showPhase();
    fitPills();
  }
  // ── Weather panel ──
  // Each condition Home Assistant reports, as words and as a flat LCARS-colored icon.
  var CONDITIONS = { 'clear-night': 'Clear', cloudy: 'Cloudy', exceptional: 'Warning', fog: 'Fog', hail: 'Hail', lightning: 'Lightning',
    'lightning-rainy': 'Thunderstorms', partlycloudy: 'Partly cloudy', pouring: 'Heavy rain', rainy: 'Rain', snowy: 'Snow',
    'snowy-rainy': 'Sleet', sunny: 'Sunny', windy: 'Windy', 'windy-variant': 'Windy' };
  function wxIcon(cond) {
    var sun = '<circle cx="34" cy="34" r="16" fill="var(--accent)"/>' + [0, 45, 90, 135, 180, 225, 270, 315].map(function (a) {
      return '<rect x="31" y="4" width="6" height="11" rx="3" fill="var(--accent)" transform="rotate(' + a + ' 34 34)"/>'; }).join('');
    var cloud = '<rect x="18" y="46" width="68" height="26" rx="13" fill="var(--secondary)"/><circle cx="42" cy="46" r="15" fill="var(--secondary)"/><circle cx="62" cy="42" r="19" fill="var(--secondary)"/>';
    var drops = function (n) { var out = ''; for (var i = 0; i < n; i++) out += '<rect x="' + (28 + i * (44 / Math.max(1, n - 1 || 1))) + '" y="' + (78 + (i % 2) * 6) + '" width="6" height="14" rx="3" fill="var(--primary)" transform="rotate(15 ' + (31 + i * 11) + ' 85)"/>'; return out; };
    var flakes = '<circle cx="34" cy="84" r="4" fill="var(--text)"/><circle cx="52" cy="90" r="4" fill="var(--text)"/><circle cx="70" cy="84" r="4" fill="var(--text)"/>';
    var bolt = '<path d="M55 64 L44 84 L54 84 L47 98 L66 76 L56 76 L63 64 Z" fill="var(--alert)"/>';
    var moon = '<path d="M60 14 A32 32 0 1 0 88 62 A26 26 0 1 1 60 14 Z" fill="var(--highlight)"/>';
    var lines = function (y, color) { return [0, 1, 2].map(function (i) { return '<rect x="' + (14 + i * 8) + '" y="' + (y + i * 14) + '" width="' + (70 - i * 12) + '" height="7" rx="3.5" fill="' + color + '"/>'; }).join(''); };
    // Sun alone sits in the middle; beside a cloud it keeps to the top left.
    var sunAlone = '<g transform="translate(5.8 5.8) scale(1.3)">' + sun + '</g>';
    var body = { sunny: sunAlone, 'clear-night': moon, partlycloudy: sun + cloud, cloudy: cloud, fog: lines(38, 'var(--readout)'),
      rainy: cloud + drops(3), pouring: cloud + drops(5), snowy: cloud + flakes, 'snowy-rainy': cloud + drops(2) + flakes,
      hail: cloud + flakes, lightning: cloud + bolt, 'lightning-rainy': cloud + bolt + drops(2), windy: lines(30, 'var(--readout)'),
      'windy-variant': cloud + lines(76, 'var(--readout)'),
      exceptional: '<path d="M50 10 L92 86 L8 86 Z" fill="var(--alert)"/><rect x="46" y="36" width="8" height="28" rx="4" fill="#000"/><circle cx="50" cy="74" r="5" fill="#000"/>' }[cond];
    return '<svg viewBox="0 0 100 100" aria-hidden="true">' + (body || cloud) + '</svg>';
  }
  var COMPASS = ['N', 'NE', 'E', 'SE', 'S', 'SW', 'W', 'NW'];
  function esc(v) { return String(v).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; }); }
  function num(v) { return typeof v === 'number' && isFinite(v) ? v : null; }
  function on(v, dflt) { return v == null ? dflt : v === true || v === 'true'; }
  var wxNow = '';
  function showWeather(o, set) {
    var weatherOn = saver && (set.screensaverPanel === 'Weather' || set.screensaverPanel === 'Readings');
    stage.classList.toggle('wxmode', weatherOn);
    if (!weatherOn) return;
    if (set.screensaverPanel === 'Readings') return showReadings(o);
    $('wxBody').classList.remove('rd-solo');
    setText($('wxCap'), typed('weatherCaption') || (o.wName ? String(o.wName) + ' conditions' : 'Environmental conditions'));
    var html;
    if (!o.wCond && num(o.wTemp) == null) {
      html = '<div class="wx-none">' + (set.weatherEntity ? 'Awaiting sensor data' : 'Pick a weather entity in the plugin settings') + '</div>';
    } else {
      var feels = on(set.weatherFeelsLike, false) && num(o.wFeels) != null;
      var temp = feels ? o.wFeels : o.wTemp, unit = String(o.wTempUnit || '\u00b0').replace(/^\u00b0?/, '\u00b0');
      html = '<div class="wx-now"><div class="wx-icon">' + wxIcon(o.wCond) + '</div>' +
        (num(temp) != null ? '<div class="wx-temp">' + Math.round(temp) + '<small>' + esc(unit) + '</small></div>' : '') + '</div>' +
        '<div class="wx-cond">' + esc(CONDITIONS[o.wCond] || o.wCond || '') + (feels ? '<em>feels like</em>' : '') + '</div>';
      var rows = [];
      if (on(set.weatherHumidity, true) && num(o.wHumidity) != null) rows.push(['Humidity', Math.round(o.wHumidity) + '%']);
      if (on(set.weatherWind, false) && num(o.wWind) != null)
        rows.push(['Wind', Math.round(o.wWind) + ' ' + esc(o.wWindUnit || '') + (num(o.wBearing) != null ? ' ' + COMPASS[Math.round(o.wBearing / 45) % 8] : '')]);
      if (on(set.weatherVisibility, false) && num(o.wVis) != null) rows.push(['Visibility', o.wVis + ' ' + esc(o.wVisUnit || '')]);
      if (feels && num(o.wTemp) != null) rows.push(['Actual', Math.round(o.wTemp) + esc(unit)]);
      if (rows.length) html += '<div class="wx-rows">' + rows.map(function (r) { return '<div class="wx-row"><span>' + r[0] + '</span><b>' + r[1] + '</b></div>'; }).join('') + '</div>';
      if (on(set.weatherForecast, true)) {
        var days = '';
        for (var i = 0; i < 5; i++) {
          if (!o['f' + i + 'Cond'] && num(o['f' + i + 'Hi']) == null) continue;
          var d = new Date(o['f' + i + 'Date']);
          var name = isNaN(d) ? '' : ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'][d.getDay()];
          days += '<div class="wx-day"><span>' + name + '</span><i>' + wxIcon(o['f' + i + 'Cond']) + '</i>' +
            (num(o['f' + i + 'Hi']) != null ? '<b>' + Math.round(o['f' + i + 'Hi']) + '\u00b0</b>' : '') +
            (num(o['f' + i + 'Lo']) != null ? '<em>' + Math.round(o['f' + i + 'Lo']) + '\u00b0</em>' : '') + '</div>';
        }
        if (days) html += '<div class="wx-fc">' + days + '</div>';
      }
    }
    if (html !== wxNow) { wxNow = html; $('wxBody').innerHTML = html; }
    fitWeather();
  }
  // Readings from the user's own entities, in the weather's frame: the first large, like the temperature, and the
  // rest as rows. A reading on its own is larger still, in the middle. Long labels end in an ellipsis rather than
  // shrink everything.
  function showReadings(o) {
    setText($('wxCap'), typed('readingsCaption') || 'Sensor readings');
    var html = '', rows = [];
    for (var i = 0; i < 6; i++) {
      if (o['r' + i + 'Label'] == null) continue;
      // Words in capitals, as everywhere else on LCARS; units as they are. No value yet, or unavailable, in red.
      var raw = o['r' + i + 'Value'] == null ? '--' : String(o['r' + i + 'Value']);
      var label = esc(o['r' + i + 'Label']), value = raw === '--' ? '<i class="rd-off">--</i>' : esc(raw.toUpperCase());
      var unit = esc(o['r' + i + 'Unit'] || '');
      // Past its warning, in the alert colour.
      var warn = o['r' + i + 'Warn'] === true || o['r' + i + 'Warn'] === 'true' ? ' rd-warn' : '';
      if (!html) html = '<div class="wx-now' + warn + '"><div class="wx-temp rd-big">' + value + (unit ? '<small>' + unit + '</small>' : '') + '</div></div>' +
        '<div class="wx-cond' + warn + '"><span class="rd-name">' + label + '</span></div>';
      else rows.push('<div class="wx-row rd' + warn + '"><span>' + label + '</span><b>' + value + (unit ? ('%' === unit ? '' : ' ') + unit : '') + '</b></div>');
    }
    $('wxBody').classList.toggle('rd-solo', !!html && !rows.length);
    if (!html) html = '<div class="wx-none">Add readings in the plugin settings</div>';
    else if (rows.length) html += '<div class="wx-rows">' + rows.join('') + '</div>';
    if (html !== wxNow) { wxNow = html; $('wxBody').innerHTML = html; }
    fitWeather();
  }

  // The weather at its chosen size. If it runs past the panel, the readings and forecast make room first, so turning
  // on another reading doesn't shrink the temperature and conditions until it must.
  function fitWeather() {
    if (!stage.classList.contains('wxmode')) return;
    drawFrame();
    var body = $('wxBody'), main = 1, more = 1;
    setVar('--wfit', '1'); setVar('--wfit2', '1');
    // Measured by where the last row's box ends, not by what scrolls: the letters of a tall font hang a few pixels
    // below their rows however small they get.
    var over = function () {
      var last = body.lastElementChild;
      return (last && last.offsetTop + last.offsetHeight > body.clientHeight + 1) || Array.prototype.some.call(body.querySelectorAll('.wx-now, .wx-cond, .wx-row, .wx-fc'),
        function (el) { return el.scrollWidth > body.clientWidth + 1; });
    };
    // The readings and forecast go down to three quarters of the temperature's size, then both go down together.
    while (over() && main > 0.4) {
      if (more > main * 0.75 + 0.001) { more -= 0.05; setVar('--wfit2', more.toFixed(2)); }
      else { main -= 0.05; setVar('--wfit', main.toFixed(2)); }
    }
  }

  // Draws the two elbows from the frame's sizes (which differ in portrait), each as a single path.
  function drawElbows() {
    var cs = getComputedStyle(stage), v = function (n) { return parseFloat(cs.getPropertyValue(n)); };
    var L = v('--L'), B = v('--bar'), Ro = v('--r-out'), Ri = v('--r-in'), W = L + v('--run');
    var hu = v('--bar1') + B - v('--p1') - v('--seam'), hd = v('--elb2');
    var size = function (el, w, h, d) {
      el.setAttribute('width', w); el.setAttribute('height', h); el.setAttribute('viewBox', '0 0 ' + w + ' ' + h);
      el.firstElementChild.setAttribute('d', d);
    };
    // Top: down the sidebar, the outer curve at the bottom left, along the bar and back by the inner curve.
    var up = 'M0 0 H' + L + ' V' + (hu - B - Ri) + ' A' + Ri + ' ' + Ri + ' 0 0 0 ' + (L + Ri) + ' ' + (hu - B) +
      ' H' + W + ' V' + hu + ' H' + Ro + ' A' + Ro + ' ' + Ro + ' 0 0 1 0 ' + (hu - Ro) + ' Z';
    size($('elbowUp'), W, hu, up); size($('elbowUpW'), W, hu, up);
    // Bottom: the mirror image, curving from the lower bar down into the sidebar.
    var dn = 'M' + Ro + ' 0 H' + W + ' V' + B + ' H' + (L + Ri) + ' A' + Ri + ' ' + Ri + ' 0 0 0 ' + L + ' ' + (B + Ri) +
      ' V' + hd + ' H0 V' + Ro + ' A' + Ro + ' ' + Ro + ' 0 0 1 ' + Ro + ' 0 Z';
    size($('elbowDn'), W, hd, dn); size($('elbowDnW'), W, hd, dn);
  }

  // Draws thelcars.com's image frame to a box's size and its title's width: the screensaver's weather, or the space
  // Kiosk Satellite's panel lands in.
  // With bleed, the box runs that far past the screen's right edge: the outline and the bottom bar run off it, and
  // the title and end cap stay on screen. Span sets the width the bottom bar's pieces are measured from.
  function drawFrame(box, title, svg, bleed, span) {
    box = box || $('wx'); title = title || $('wxCap'); svg = svg || $('wxFrame'); bleed = bleed || 0;
    var W = box.clientWidth, H = box.clientHeight, E = W - bleed;
    if (!W || !H) return;
    var cs = getComputedStyle(box), V = parseFloat(cs.getPropertyValue('--fv')), T = parseFloat(cs.getPropertyValue('--ft'));
    var Ro = 40, Ri = 18, gap = 5, cap = T;
    if (bleed) title.style.right = (T + 14 + bleed) + 'px';
    // A long title shrinks so the top bar keeps at least a stub.
    var room = E - V - cap - 14 - 60, tf = 1;
    box.style.setProperty('--tfit', '1');
    while (title.offsetWidth > room && tf > 0.5) { tf -= 0.05; box.style.setProperty('--tfit', tf.toFixed(2)); }
    var x1 = E - cap - 14 - title.offsetWidth - 10;
    var y1 = Math.round(H * 0.55), y2 = y1 + gap + Math.round(H * 0.08), x3 = V + 36;
    var light = 'var(--text)', main = 'var(--secondary)', dark = 'var(--secondary-s)';
    var parts = [
      // Top elbow: outer curve, the top bar to the title, the inner curve and down the left.
      '<path fill="' + main + '" d="M0 ' + Ro + ' A' + Ro + ' ' + Ro + ' 0 0 1 ' + Ro + ' 0 L' + x1 + ' 0 L' + x1 + ' ' + T +
        ' L' + (V + Ri) + ' ' + T + ' A' + Ri + ' ' + Ri + ' 0 0 0 ' + V + ' ' + (T + Ri) + ' L' + V + ' ' + y1 + ' L0 ' + y1 + ' Z"/>',
      '<rect fill="' + light + '" x="0" y="' + (y1 + gap) + '" width="' + V + '" height="' + (y2 - y1 - gap) + '"/>',
      // Bottom elbow, up from the bottom bar's first piece.
      '<path fill="' + light + '" d="M0 ' + (y2 + gap) + ' L' + V + ' ' + (y2 + gap) + ' L' + V + ' ' + (H - T - Ri) +
        ' A' + Ri + ' ' + Ri + ' 0 0 0 ' + (V + Ri) + ' ' + (H - T) + ' L' + x3 + ' ' + (H - T) + ' L' + x3 + ' ' + H +
        ' L' + Ro + ' ' + H + ' A' + Ro + ' ' + Ro + ' 0 0 1 0 ' + (H - Ro) + ' Z"/>',
      // End cap after the title.
      '<path fill="' + dark + '" d="M' + (E - cap) + ' 0 L' + (E - cap / 2) + ' 0 A' + (T / 2) + ' ' + (T / 2) + ' 0 0 1 ' + (E - cap / 2) + ' ' + T + ' L' + (E - cap) + ' ' + T + ' Z"/>'
    ];
    // The broken bar along the bottom, in the frame's proportions. Bleeding, its last piece runs off the edge.
    var x = x3 + gap + 2, run = (span || E) * 0.62;
    [[0.30, dark], [0.19, light], [0.02, dark], [0.02, light], [0.22, light]].forEach(function (seg, i) {
      var w = bleed && i === 4 ? W - x : Math.max(4, Math.round(run * seg[0]));
      parts.push('<rect fill="' + seg[1] + '" x="' + x + '" y="' + (H - T) + '" width="' + w + '" height="' + T + '"/>');
      x += w + gap + 2;
    });
    svg.setAttribute('viewBox', '0 0 ' + W + ' ' + H);
    svg.innerHTML = parts.join('');
  }

  // The screensaver clock at its chosen size. Each line only ever shrinks itself, to fit the width: a long date or
  // room name shrinks its own line, never the time. The sliders stop where everything still fits together, so the
  // last step, for height, is only a safety net.
  function fitClock() {
    if (!saver) return;
    var face = $('clockface'), W = face.clientWidth + 1;
    var shrinkLine = function (el, name, floor) {
      var f = 1;
      el.style.setProperty(name, '1');
      while (el.scrollWidth > W && f > floor) { f -= 0.05; el.style.setProperty(name, f.toFixed(2)); }
      return f;
    };
    var time = $('cfTime'), date = $('cfDate'), sd = $('cfSd');
    var t = shrinkLine(time, '--cfit', 0.3), d = shrinkLine(date, '--lfit', 0.3), s = shrinkLine(sd, '--lfit', 0.3);
    while (face.scrollHeight > face.clientHeight + 1 && t > 0.3) {
      t -= 0.05; d = Math.min(d, t); s = Math.min(s, t);
      [[time, t], [date, d], [sd, s]].forEach(function (p) { p[0].style.setProperty(p[0] === time ? '--cfit' : '--lfit', p[1].toFixed(2)); });
    }
  }
  function fitPills() {
    if (mode !== 'full') return;
    pills.forEach(function (p) {
      var f = 1;
      p.style.setProperty('--pfit', '1');
      while (p.scrollWidth > p.clientWidth + 1 && f > 0.5) { f -= 0.05; p.style.setProperty('--pfit', f.toFixed(2)); }
    });
  }
  function showPhase() {
    stage.classList.toggle('thinking', phase === 'thinking');
    stage.classList.toggle('done', phase === 'done');
    pills.forEach(function (p) { p.classList.toggle('on', p.dataset.phase === phase); });
    setText($('footer'), label(phase));
    if (!sideOwn('modeLbl')) setText($('modeLbl'), '05-' + shortLabel(phase));
    setText($('scopeLbl'), typed(MONITOR_KEYS[phase]) || (saver ? 'LONG RANGE SENSORS' : SCOPE[phase]));
    setText($('dmode'), shortLabel(phase));
    $('dcap').classList.toggle('thinking-cap', phase === 'thinking');
    if (window.lcars) { stepAll(); tickDigits(); wake(); }
    if (setText($('pfCap'), label(phase)) + setText($('pfwCap'), label(phase)) && panelGeo) drawPanelFrame();
  }
  showPhase();

  // New numbers now and then; constantly while processing.
  var lastTick = 0;
  // spdTicked: the speed the readout's timer last started at (none until the first state).
  var calm = false, spd = 1, spdTicked = null;
  function tickCascade(now) {
    // Animation off: the digits hold, except while processing, where they show the computer at work.
    if (calm && phase !== 'thinking') return;
    var every = (phase === 'thinking' ? 90 : phase === 'done' ? 2000 : 500) / spd;
    if (now - lastTick < every) return;
    lastTick = now;
    var changes = phase === 'thinking' ? 12 : 2;
    for (var i = 0; i < changes; i++) {
      var k = Math.floor(Math.random() * cells.length);
      cells[k].textContent = digits(COLS[k % COLS.length]);
    }
  }

  // ── Stepped animations ──
  // thelcars.com's readout, top sidebar block and button animations jump from one color to the next. As CSS
  // animations the browser restyles and repaints them every frame even while nothing changes, so they run from timers
  // instead, changing a class or color only at the moments the CSS keyframes did, with the same timings. (Fades of
  // opacity, such as the processing chase, stay CSS: the graphics chip runs those without the page.)
  // Each track runs while active() holds, restarts when it becomes active or key() changes (as a CSS animation
  // restarts when it's applied again), and calls apply(element, state) with the state for each step, null for none.
  var SKEW = window.__lcarsSkew || 0;   // Screenshots of the page set this to look a fixed time into each animation.
  var tracks = [], stepTimer = 0;
  function track(t) { t.on = false; t.keyNow = null; t.els = []; t.states = []; tracks.push(t); return t; }
  function stepAll() {
    var now = performance.now(), next = Infinity;
    tracks.forEach(function (t) {
      var on = onScreen && t.active(), key = on ? t.key() : null;
      if (!on || key !== t.keyNow) {
        t.els.forEach(function (el, i) { if (t.states[i] !== null) t.apply(el, null); });
        t.els = []; t.states = [];
      }
      if (on && (!t.on || key !== t.keyNow)) { t.origin = now; t.els = t.elements(); t.states = t.els.map(function () { return null; }); }
      t.on = on; t.keyNow = key;
      if (!on) return;
      var P = t.period() * 1000;
      t.els.forEach(function (el, i) {
        var e = now - t.origin + SKEW - t.delay(i) * 1000, state = null, until;
        if (e < 0) until = -e;
        else {
          var f = (e % P) / P, s = 0;
          while (s + 1 < t.steps.length && t.steps[s + 1][0] <= f) s++;
          state = t.steps[s][1];
          until = ((s + 1 < t.steps.length ? t.steps[s + 1][0] : 1) - f) * P;
        }
        if (state !== t.states[i]) { t.states[i] = state; t.apply(el, state); }
        next = Math.min(next, until);
      });
    });
    clearTimeout(stepTimer);
    if (next < Infinity) stepTimer = setTimeout(stepAll, Math.max(4, Math.ceil(next) + 1));
  }
  var full = function () { return mode === 'full'; };
  var setClass = function (name) { return function (el, state) { el.classList.toggle(name, state !== null); }; };
  // The readout: rows appear out of black from the top down in three waves, each flashing white twice, as the site's
  // data-group-1, -1a, -2 and -2b keyframes do. A cycle is 6 seconds (2 while processing) at 100%, after 0.2 s.
  var ROW_STEPS = [
    [[0, 'k'], [0.04, 'a'], [0.46, 'f'], [0.5, 'a'], [0.64, 'f'], [0.68, 'a']],
    [[0, 'k'], [0.05, 'a'], [0.46, 'f'], [0.5, 'a'], [0.64, 'f'], [0.68, 'a']],
    [[0, 'k'], [0.13, 'a'], [0.5, 'f'], [0.54, 'a'], [0.68, 'f'], [0.72, 'a']],
    [[0, 'k'], [0.15, 'a'], [0.5, 'f'], [0.54, 'a'], [0.68, 'f'], [0.72, 'a'], [0.82, 'f']]
  ];
  var ROW_COLOR = { k: '#000', a: 'var(--accent)', f: 'var(--flash)' };
  [[0, 1], [2], [3, 4], [5]].forEach(function (rows, g) {
    track({ steps: ROW_STEPS[g], key: function () { return 'run'; },
      active: function () { return full() && !calm && !alertNow && !(phase === 'done' && !saver); },
      elements: function () { return rows.map(function (r) { return cascade.children[r]; }); },
      period: function () { return (phase === 'thinking' ? 2 : 6) / spd; }, delay: function () { return 0.2 / spd; },
      apply: function (el, state) { el.style.color = state ? ROW_COLOR[state] : ''; } });
  });
  // The top sidebar block swaps colors every 2.75 seconds at 100%.
  track({ steps: [[0, null], [0.5, 'alt']], key: function () { return 'run'; },
    active: function () { return full() && !calm && !alertNow; }, elements: function () { return [$('p1')]; },
    period: function () { return 5.5 / spd; }, delay: function () { return 0; }, apply: setClass('alt') });
  // The lit button dims for the last 30% of each 6 seconds; it starts over when another button lights.
  track({ steps: [[0, null], [0.7, 'dim']], key: function () { return phase; },
    active: function () { return full() && !calm; }, elements: function () { return pills.filter(function (p) { return p.dataset.phase === phase; }); },
    period: function () { return 6 / spd; }, delay: function () { return 0; }, apply: setClass('dim') });
  // New readout digits now and then on a timer of their own, constantly while processing.
  var digitTimer = 0;
  function tickDigits() {
    clearTimeout(digitTimer);
    if (mode !== 'full' || !onScreen) return;
    tickCascade(performance.now());
    digitTimer = setTimeout(tickDigits, (phase === 'thinking' ? 90 : phase === 'done' ? 2000 : 500) / spd);
  }

  // ── Frame rate: Full, 30 fps, 20 fps, or Auto, which steps down on a device that can't keep up. ──
  var frameSetting = 'Auto', minGap = 0, slowFrames = 0, frameCount = 0;
  function setFrameRate(v) {
    if (v === frameSetting) return;
    frameSetting = v;
    minGap = v === '30 fps' ? 32 : v === '20 fps' ? 48 : 0;
    slowFrames = frameCount = 0;
  }
  function autoStep(delta) {
    if (frameSetting !== 'Auto' || document.hidden) return;
    frameCount++;
    var budget = minGap ? minGap * 1.35 : 24;
    if (delta > budget) slowFrames++;
    if (frameCount < 90) return;
    // Most of the last 90 frames ran late: drop to the next rate.
    if (slowFrames > 45 && minGap < 48) minGap = minGap ? 48 : 32;
    slowFrames = frameCount = 0;
  }

  // ── The voice level, eased toward the latest reading on every drawn frame. ──
  var target = 0, shown = 0, peak = 0, t0 = performance.now(), lastFrame = 0, lastLabel = 0, lastLvText = '';
  var levelBar = document.querySelector('.bars-row.up .b2'), levelNow = '';
  function setLit(m, n) {
    if (litNow[m] === n) return;
    litNow[m] = n;
    for (var s = 0; s < ladders[m].length; s++) ladders[m][s].className = SEGS[s] + (s < n ? ' on' : '');
  }
  function setBar(b, w) {
    var v = Math.round(Math.max(0.04, Math.min(1, w)) * 200) / 200;
    if (barNow[b] === v) return;
    barNow[b] = v;
    vbars[b].style.transform = 'scaleX(' + v + ')';
  }
  // The meters' loop sleeps while nothing on it moves (no voice, nothing processing, no sweep, nothing to scroll), so a
  // still console draws nothing at all, and wakes for the next voice level, state or scroll.
  var looping = false;
  function wake() {
    if (looping) return;
    looping = true;
    lastFrame = performance.now() - 16;
    requestAnimationFrame(frame);
  }
  function still() {
    if (!onScreen) return true;
    if (phase === 'thinking' || target || shown || peak) return false;
    if (mode !== 'full') return true;
    if ((saver && !calm) || paceWanted) return false;
    for (var i = 0; i < levels.length; i++) if (levels[i]) return false;
    return sideOwn('lvLbl') || lastLvText === '' || lastLvText === '06-000000';
  }
  function frame(now) {
    var delta = now - lastFrame;
    if (minGap && delta < minGap - 4) { requestAnimationFrame(frame); return; }
    lastFrame = now;
    autoStep(delta);
    if (mode === 'full') pace(now);
    // Ease per real time, so the motion feels the same at any frame rate.
    var k = 1 - Math.pow(0.75, Math.min(delta, 100) / 16.7);
    shown += ((reactive ? target : 0) - shown) * k;
    if (shown < 0.001) shown = 0;
    peak = Math.max(shown, peak - 0.006 * Math.min(delta, 100) / 16.7);
    var t = (now - t0) / 1000;
    if (mode === 'full') {
      var lvText = shown.toFixed(2);
      if (lvText !== levelNow) { levelNow = lvText; levelBar.style.setProperty('--lv', lvText); }
      var pos = [shown, peak];
      for (var m = 0; m < markers.length; m++) {
        var p = Math.min(1, pos[m] * 1.25);
        var y = Math.round(46 + (meterH - 92) * (1 - p));
        if (markNow[m] !== y) { markNow[m] = y; markers[m].style.transform = 'translateY(' + y + 'px)'; }
        setLit(m, Math.round(p * SEGS.length));
      }
      if (now - lastSample > 45) { lastSample = now; levels.unshift(shown); if (levels.length > HALF + 1) levels.pop(); }
      for (var b = 0; b < BARS; b++) {
        var dist = Math.abs(b - HALF), w;
        if (phase === 'thinking' || saver) {
          // A bright band scans down the bars: quick while processing, a slow sensor sweep on the screensaver.
          var sweep = ((t * (saver ? (calm ? 0 : 0.3 * spd) : 1.6)) % 1.3) * BARS;
          w = 0.1 + 0.8 * Math.max(0, 1 - Math.abs(b - sweep) / 2.5);
        } else {
          var level = levels[dist] || 0;
          w = 0.05 + Math.min(1, level * 1.5) * (1 - dist * 0.06);
        }
        setBar(b, w);
      }
      if (now - lastLabel > 120) {
        lastLabel = now;
        var lv = '06-' + ('000000' + Math.round(shown * 999999)).slice(-6);
        if (lv !== lastLvText && !sideOwn('lvLbl')) { lastLvText = lv; $('lvLbl').textContent = lv; }
      }
    } else {
      var lit = phase === 'thinking' ? Math.floor((t * 10) % 8) : Math.round(Math.min(1, shown * 1.4) * 8);
      for (var v = 0; v < vus.length; v++) {
        var cls = phase === 'thinking' ? (v === lit ? 'on' : '') : (v < lit ? 'on' : '');
        if (vus[v].className !== cls) vus[v].className = cls;
      }
    }
    if (still()) looping = false;
    else requestAnimationFrame(frame);
  }
  looping = true;
  frame(performance.now());

  // ── The words. ──
  var words = $('words'), reply = $('reply'), fitNow = 1, fitKey = null, fitAnswer = null;
  // Whether the words run past their space: the reply scrolls then.
  function over() { return words.scrollHeight > words.clientHeight + 1 || reply.scrollHeight > reply.clientHeight + 1; }
  // Steps the words down from the size given until they fit, or to the floor.
  function shrink(floor, from) {
    var scale = from;
    setVar('--fit', scale === 1 ? 1 : scale.toFixed(2));
    while (over() && scale > floor) {
      scale -= 0.05;
      setVar('--fit', scale.toFixed(2));
    }
    return scale;
  }
  // A long answer shrinks a little, then takes the meters' space, and past that scrolls at a size that still reads
  // across a room. While an answer streams in, the words only ever grow, so the search carries on from the size the
  // last part fitted at instead of starting over: the same steps, the same result, without measuring every larger
  // size again for every word.
  var FLOOR = 0.75;
  function fit(grown) {
    if (mode === 'docked') return;
    var from = grown ? fitNow : 1;
    // On a landscape screen the words always keep out of where Kiosk Satellite's pictures land and never take the
    // meters' space; with what you said up top there's room for them at full size, and a long answer scrolls.
    if (stage.classList.contains('panel') || !stage.classList.contains('portrait')) {
      stage.classList.remove('wide');
      fitNow = shrink(1, 1);
      // An answer running past its space beside the monitor, with no panel coming, takes the monitor's space.
      if (!roomyTurn && over() && canRoom()) {
        roomyTurn = true;
        placePanel();
        fitNow = shrink(1, 1);
      }
      return;
    }
    if (grown && stage.classList.contains('wide')) { fitNow = shrink(FLOOR, from); return; }
    stage.classList.remove('wide');
    fitNow = shrink(FLOOR, from);
    if (fitNow > FLOOR || !over()) return;
    stage.classList.add('wide');
    fitNow = shrink(FLOOR, 1);
  }

  // ── Scrolling: a reply taller than its space scrolls at reading pace, and a finger can scroll it back. ──
  // As Kiosk Satellite's own skins do (its _PacedScroll): the text reaches its end about when the speech does. Each
  // frame the speed eases toward the pixels left over the seconds of speech left, between 10 and 200 px a second.
  // Plugins get no playback clock, so the seconds come from the same estimate from the words (2.8 a second, numbers
  // longer), counted from when the speech starts (Responding), or from when the text is complete if it never plays.
  // Until then it holds at the top, where the speech starts.
  // Kiosk Satellite's overlay takes no touches, so a double tap still dismisses the turn. While the reply has more
  // than fits, the plugin lays a touch area over it alone, which hands its touches to this page (scrollArea).
  var following = true, paceWanted = false, paceClock = 0, paceLast = 0, paceSpeed = 0, paceTop = 0, paceSeconds = 0, areaNow = '';
  var FADE = 56;
  // Answer scroll speed: 100% paces for about 2.8 words a second; a faster voice wants a higher setting.
  var scrollRate = 1;
  function speechSeconds(text) {
    var t = String(text || '').trim();
    if (!t) return 0;
    var words = t.split(/\s+/).length, numbers = (t.match(/\d[\d,.]*%?/g) || []).length;
    return Math.max(3, words / 2.8 + numbers * 0.7) / scrollRate;
  }
  function atBottom() { return reply.scrollHeight - reply.scrollTop - reply.clientHeight < 4; }
  // The text fades out at an edge it runs past, over the first and last stretch scrolled.
  // The fades are set only when they change, so scrolling doesn't restyle them each step.
  var edgeU = '', edgeD = '';
  function markEdges() {
    var max = reply.scrollHeight - reply.clientHeight, more = max > 1;
    reply.classList.toggle('scrolls', more);
    if (!more) return;
    var fu = Math.min(1, reply.scrollTop / FADE).toFixed(2), fd = Math.min(1, Math.max(0, max - reply.scrollTop) / FADE).toFixed(2);
    if (fu !== edgeU) reply.style.setProperty('--fu', edgeU = fu);
    if (fd !== edgeD) reply.style.setProperty('--fd', edgeD = fd);
  }
  reply.addEventListener('touchstart', function () { following = false; paceWanted = false; }, { passive: true });
  reply.addEventListener('touchend', function () { if (atBottom()) following = true; }, { passive: true });
  reply.addEventListener('scroll', function () { if (atBottom()) following = true; markEdges(); }, { passive: true });
  // Starts the speech clock and the pacing once the speech starts or the text is complete.
  function paceFrom(answer, complete) {
    if (!paceClock && (phase === 'answering' || complete) && answer) paceClock = performance.now();
    paceSeconds = speechSeconds(answer);
    if (paceClock && following) { paceWanted = true; wake(); }
  }
  // One step of the reading-paced scroll, on the frame loop.
  function pace(now) {
    if (!paceWanted) return;
    var max = reply.scrollHeight - reply.clientHeight;
    if (max <= 0 || !following) { paceWanted = false; paceLast = 0; return; }
    if (!paceLast) { paceLast = now; paceTop = reply.scrollTop; if (!paceSpeed) paceSpeed = 30 * scrollRate; return; }
    var dt = Math.min(100, now - paceLast) / 1000;
    paceLast = now;
    var remaining = paceSeconds - (now - paceClock) / 1000, left = max - paceTop;
    if (remaining > 0.1 && left > 0) {
      var target = Math.max(10 * scrollRate, Math.min(200 * scrollRate, left / remaining));
      paceSpeed += (target - paceSpeed) * (1 - Math.pow(1 - 0.12, dt * 60));
    }
    paceTop = Math.min(max, paceTop + paceSpeed * dt);
    // The text moves only on whole pixels, which is all the screen shows, not a fraction of one each frame.
    var px = Math.round(paceTop);
    if (px !== reply.scrollTop) reply.scrollTop = px;
    // At the end; text that grows past it starts it again.
    if (paceTop >= max) { paceWanted = false; paceLast = 0; }
  }
  // When the panel's frame comes or goes, it is painted first and the words are fitted to their new width on the next
  // frame, so the frame shows as soon as it can. Updates in between only leave their words for that fit.
  var fitLater = null;
  function fitAfterPaint(sizing, answer) {
    var pending = !!fitLater;
    fitLater = [sizing, answer];
    if (pending) return;
    requestAnimationFrame(function () {
      setTimeout(function () {
        var job = fitLater;
        fitLater = null;
        if (!job) return;
        fitWords(job[0], job[1]);
        settleWords();
      }, 0);
    });
  }
  function settleWords() {
    markEdges();
    reportArea();
  }
  // Tells the plugin where the reply is, as shares of the screen, while it has more than fits.
  function reportArea() {
    var a = '';
    if (mode === 'full' && !saver && onScreen && !reply.hidden && reply.scrollHeight > reply.clientHeight + 1) {
      var r = reply.getBoundingClientRect(), W = window.innerWidth || 1, H = window.innerHeight || 1;
      a = [r.left / W, r.top / H, r.right / W, r.bottom / H].map(function (v) { return v.toFixed(4); }).join(',');
    }
    if (a === areaNow) return;
    areaNow = a;
    try { if (window.lcarsHost) window.lcarsHost.scrollArea(a); } catch (e) { /* Opened in a browser: no plugin. */ }
  }
  // Fits the words when something that sizes them changed: the words, the tags, the text size or the panel.
  function fitWords(key, answer) {
    if (key === fitKey && answer === fitAnswer) return;
    var grown = key === fitKey && fitAnswer !== null && answer.indexOf(fitAnswer) === 0;
    fitKey = key; fitAnswer = answer;
    fit(grown);
  }
  // Kiosk Satellite's result panel. KS draws weather, quotes, images and videos over the skin at the right of a
  // landscape screen and doesn't tell skins when, so, as Hovi does, it is guessed from the actions in the turn. The
  // action arrives about when the panel does, so everything the frame needs is worked out ahead, with the layout, and
  // putting it up is a class change: it shows on the next frame, and the words are refitted after it (fitAfterPaint).
  // Weather and quotes come in a card of one width. Anything with a picture (images, videos, cameras, Wikipedia) varies
  // in size, so it gets the largest space KS gives one.
  // Actions that bring a panel when they work, and Wikipedia and web searches, which bring a picture only sometimes.
  var PANEL_WIDE = /image|video|camera|picture|photo|snapshot/, PANEL_CARD = /weather|forecast|financial|stock/;
  var PANEL_MAYBE = /wikipedia|web/;
  var panelWanted = '', panelNow = '', panelGeo = '', cascadeHide = [0, 0, 0], scaleNow = 1, toolsNow = null;
  // With Draw picture frames early, the plugin follows LLM Tool Call Helper's sensor and says which frame the panel
  // will need as soon as the tool's result is in, while the answer is still being written (aheadNow). The wide frame
  // wins over a card.
  //
  // When panels are heard of ahead (earlyNow), what the plugin says decides: "wide" or "card" draws that frame, and
  // "none" (the tools returned nothing to show) none, whatever the actions are called. A turn it says nothing of has
  // no panel coming, so an answer too long for its space beside the audio monitor takes the whole width (roomy): the
  // monitor and the status word make way for the rest of the turn. A short one leaves them be.
  // Otherwise, or before it says anything, the actions decide: an image, video or weather action draws its frame;
  // a Wikipedia or web search, whose picture isn't certain, keeps the words in the safe zone with no frame (safeOnly).
  var toolsSeen = [], aheadNow = '', earlyNow = false, safeOnly = false, roomyTurn = false;
  // Whether the words could take the monitor's space: no panel is coming, as far as is known.
  function canRoom() {
    return earlyNow && !panelWanted && !safeOnly && !stage.classList.contains('portrait') && !$('reply').hidden;
  }
  function guessPanel(tools) {
    if (tools) toolsSeen = tools;
    var lines = toolsSeen.map(function (line) { return String(line).toLowerCase(); });
    if (earlyNow && aheadNow) {
      panelWanted = aheadNow === 'none' ? '' : aheadNow;
      safeOnly = false;
      return;
    }
    panelWanted = lines.some(function (a) { return PANEL_WIDE.test(a); }) ? 'wide'
      : lines.some(function (a) { return PANEL_CARD.test(a); }) ? 'card' : '';
    safeOnly = !panelWanted && lines.some(function (a) { return PANEL_MAYBE.test(a); });
  }
  // The console makes way and draws thelcars.com's image frame round the space. KS puts a card 67.5% to 92.5% across,
  // a picture at most from 62.5% (it keeps 37.5% of the width for one), and either at most 15% to 85% down the screen
  // (864 or 800 to 1184 by 120 to 680 on an Echo Show 8), so the frame's outline sits just outside the largest.
  function preparePanel() {
    // Measured without the frame up; placePanel puts it back.
    stage.classList.remove('panel');
    var cw = stage.offsetWidth, ch = stage.offsetHeight;
    var t = Math.round(ch * 0.15) - 42, r = Math.round(cw * 0.925) + 12, b = Math.round(ch * 0.85) + 42;
    var place = function (pf, l, bars, words, right) {
      right = right || r;
      pf.style.left = l + 'px'; pf.style.top = t + 'px'; pf.style.width = (right - l) + 'px'; pf.style.height = (b - t) + 'px';
      pf.dataset.span = r - l;
      stage.style.setProperty(bars, (cw - l + 24) + 'px');
      stage.style.setProperty(words, (cw - l + 30) + 'px');
      return l;
    };
    panelGeo = [place($('pf'), Math.round(cw * 0.675) - 44, '--pb', '--pw'), place($('pfw'), Math.round(cw * 0.625) - 44, '--pbw', '--pww', cw + PF_BLEED - 12), t, r, b].join();
    drawPanelFrame();
    prepareTrays(cw, ch);
    // The readout's columns for each width.
    stage.classList.add('narrow');
    cascadeHide[1] = fitCascade();
    stage.classList.remove('narrow');
    stage.classList.add('narrow-w');
    cascadeHide[2] = fitCascade();
    stage.classList.remove('narrow-w');
    cascadeHide[0] = fitCascade();
  }
  function placePanel() {
    var portrait = stage.classList.contains('portrait');
    var on = !!panelWanted, wide = on && panelWanted === 'wide';
    var roomy = roomyTurn && !on && canRoom();
    var key = on ? panelWanted + (portrait ? trayGeo : panelGeo) : roomy ? 'roomy' : '';
    if (key === panelNow) return;
    panelNow = key;
    stage.classList.toggle('roomy', roomy);
    stage.classList.toggle('panel', on);
    stage.classList.toggle('pwide', wide);
    showCascade(cascadeHide[wide ? 2 : on ? 1 : 0]);
  }
  // Draws both frames, out of sight, so whichever is wanted is ready. The picture frame runs off the right edge, its
  // end cap 12 px in from it.
  var PF_BLEED = 36;
  function drawPanelFrame() {
    stage.classList.add('pf-ready');
    drawFrame($('pf'), $('pfCap'), $('pfFrame'));
    var w = $('pfw');
    drawFrame(w, $('pfwCap'), $('pfwFrame'), PF_BLEED, parseFloat(w.dataset.span));
    stage.classList.remove('pf-ready');
  }
  // Portrait: KS puts a panel across the top, from 3% down to halfway, centered: 90% of the width, a card at most
  // 460 wide. The frame hangs from the top edge round the largest it can be: an arm down each side, curving into a
  // broken bar just under the halfway line, with the banner on it. The console starts below the bar.
  var trayGeo = '';
  function prepareTrays(cw, ch) {
    if (!stage.classList.contains('portrait')) { trayGeo = ''; return; }
    var B = Math.round(ch * 0.5) + 14 + 22;
    stage.style.setProperty('--ptb', (B + 26) + 'px');
    var size = function (el, bw) {
      var x0 = (cw - bw) / 2;
      el.dataset.l = Math.max(0, Math.round(x0 - 34));
      el.dataset.r = Math.min(cw, Math.round(x0 + bw + 34));
      el.style.height = B + 'px';
    };
    size($('pt'), Math.min(cw * 0.9, 460 / scaleNow));
    size($('ptw'), cw * 0.9);
    trayGeo = 'p' + B + ',' + cw;
    drawTrays();
  }
  function drawTrays() {
    stage.classList.add('pt-ready');
    drawTray($('pt'), $('ptCap'), $('ptFrame'));
    drawTray($('ptw'), $('ptwCap'), $('ptwFrame'));
    stage.classList.remove('pt-ready');
  }
  function drawTray(box, title, svg) {
    var cs = getComputedStyle(box), V = parseFloat(cs.getPropertyValue('--fv')), T = parseFloat(cs.getPropertyValue('--ft'));
    var L = +box.dataset.l, R = +box.dataset.r, B = box.clientHeight, yb = B - T, Ro = 40, Ri = 18, gap = 5;
    var stub = Math.round(Math.max(40, Math.min(120, (R - L) * 0.18)));
    if (!B || R <= L) return;
    var text = bannerNow || '';
    title.textContent = text;
    // A long banner shrinks so the bar keeps its pieces.
    var room = R - L - 2 * V - Ri - stub - 48, tf = 1;
    box.style.setProperty('--tfit', '1');
    while (text && title.offsetWidth > room && tf > 0.4) { tf -= 0.05; box.style.setProperty('--tfit', tf.toFixed(2)); }
    var tw = text ? title.offsetWidth : 0, tx = R - V - Ri - 12 - tw;
    title.style.left = tx + 'px';
    title.style.top = (yb + T * 1.1 - title.offsetHeight) + 'px';
    var light = 'var(--text)', main = 'var(--secondary)', dark = 'var(--secondary-s)';
    var parts = [
      // Down the left, the outer curve and along the bar to its first break.
      '<path fill="' + main + '" d="M' + L + ' 0 H' + (L + V) + ' V' + (yb - Ri) + ' A' + Ri + ' ' + Ri + ' 0 0 0 ' + (L + V + Ri) + ' ' + yb +
        ' H' + (L + V + stub) + ' V' + B + ' H' + (L + Ro) + ' A' + Ro + ' ' + Ro + ' 0 0 1 ' + L + ' ' + (B - Ro) + ' Z"/>',
      // The right arm, from the bar up to the top edge.
      '<path fill="' + main + '" d="M' + R + ' 0 V' + (B - Ro) + ' A' + Ro + ' ' + Ro + ' 0 0 1 ' + (R - Ro) + ' ' + B + ' H' + (R - V - Ri) +
        ' V' + yb + ' A' + Ri + ' ' + Ri + ' 0 0 0 ' + (R - V) + ' ' + (yb - Ri) + ' V0 Z"/>',
    ];
    // The outline round the panel's space, its top above the screen.
    var ol = box.querySelector('.pt-in');
    ol.style.left = (L + V + 6) + 'px'; ol.style.top = '-20px'; ol.style.width = (R - L - 2 * V - 12) + 'px'; ol.style.height = (yb - 6 + 20) + 'px';
    // The broken bar, from the first piece to the banner (or the right arm).
    var x = L + V + stub + gap + 2, end = (text ? tx - 12 : R - V - Ri - gap), run = end - x;
    [[0.38, dark], [0.24, light], [0.03, dark], [0.03, light], [0.32, light]].forEach(function (seg, i) {
      var w = i === 4 ? end - x : Math.max(4, Math.round(run * seg[0]) - gap - 2);
      if (w > 0) parts.push('<rect fill="' + seg[1] + '" x="' + x + '" y="' + yb + '" width="' + w + '" height="' + T + '"/>');
      x += w + gap + 2;
    });
    svg.setAttribute('viewBox', '0 0 ' + box.clientWidth + ' ' + B);
    svg.innerHTML = parts.join('');
  }
  function relayout() {
    if (mode !== 'full') return;
    layout(); drawElbows(); preparePanel(); panelNow = null; placePanel(); fit(); fitAsked(); fitBanner(); fitPills(); fitClock(); fitWeather();
    markEdges(); reportArea();
    var m = document.querySelector('.meter');
    if (m && m.offsetHeight) { meterH = m.offsetHeight; markNow = [-1, -1]; }
    if (window.lcars) wake();
  }
  window.addEventListener('resize', relayout);
  relayout();
  // Shows the console once the first state is in, after laying it out and loading
  // every font that state uses (an answer font is only fetched once text uses it), then laying it out again with them.
  var stateIn, firstState = new Promise(function (resolve) { stateIn = resolve; }), revealed = false;
  function reveal() {
    if (revealed) return;
    revealed = true;
    stage.classList.remove('booting'); dock.classList.remove('booting');
    // The plugin brings the console on screen now. (Not from a frame callback: the view is out of sight until then.)
    try { if (window.lcarsHost) window.lcarsHost.ready(); } catch (e) { /* Opened in a browser: no plugin. */ }
  }
  firstState.then(function () {
    relayout();
    return document.fonts ? document.fonts.ready : null;
  }).then(function () { relayout(); reveal(); }, reveal);
  // Never kept hidden for long, whatever happens.
  setTimeout(reveal, 1500);
  if (document.fonts) {
    document.fonts.ready.then(relayout);
    // A face that loads late, such as the bold one the first time a label uses it, is measured again too.
    document.fonts.addEventListener('loadingdone', relayout);
  }

  // A font from Home Assistant: one file the plugin keeps and serves at fonts/user-font, its stamp changing with
  // it. It's sized to fill the console about as Antonio does, by width or, for a narrow face, by its capitals' height,
  // the same way the bundled fonts were.
  var userFontNow = '';
  function useUserFont(stamp) {
    if (stamp === userFontNow) return;
    userFontNow = stamp;
    var face = document.getElementById('userFace');
    if (!face) { face = document.createElement('style'); face.id = 'userFace'; document.head.appendChild(face); }
    var src = 'url("fonts/user-font?v=' + encodeURIComponent(stamp) + '")';
    face.textContent = '@font-face { font-family: "LCARS User"; font-weight: 400; src: ' + src + '; }\n' +
      '@font-face { font-family: "LCARS User"; font-weight: 700; src: ' + src + '; }';
    if (!document.fonts || !document.fonts.load) return;
    Promise.all([document.fonts.load('100px "LCARS User"'), document.fonts.load('100px Antonio')]).then(function (found) {
      if (stamp !== userFontNow || !found[0].length) return;
      setVar('--ku', String(userFontScale()));
      relayout();
    }, function () {});
  }
  function userFontScale() {
    var c = document.createElement('canvas').getContext('2d');
    var sample = 'LISTENING PROCESSING 04-765466 STANDING BY It is 14 degrees and partly cloudy 20:15';
    var measure = function (family) {
      c.font = '100px ' + family;
      return [c.measureText(sample).width, c.measureText('H').actualBoundingBoxAscent || 0];
    };
    var a = measure('Antonio'), u = measure('"LCARS User"');
    var k = Math.min(u[0] ? a[0] / u[0] : 1, u[1] ? a[1] / u[1] : 1);
    return isFinite(k) && k > 0 ? Math.round(Math.max(0.7, Math.min(1.3, k)) * 1000) / 1000 : 1;
  }

  window.lcars = {
    update: function (s) {
      s = s || {};
      stateIn();
      // Out of sight between turns: rest. Back on screen: pick the clock, timers and frames up again.
      var showing = s.visible !== false;
      if (showing !== onScreen) {
        onScreen = showing;
        if (showing) { clock(); tickDigits(); wake(); }
      }
      reactive = s.reactive !== false;
      var set = s.settings || {};
      alertNow = ALERTS[set.alert] || null;
      stage.classList.toggle('alerting', !!alertNow); dock.classList.toggle('alerting', !!alertNow);
      if (alertNow) {
        setVar('--al-pulse', alertNow.pulse); setVar('--al-text', alertNow.text);
        setVar('--al-period', alertNow.period + 's');
      }
      applySidebar(s.sidebar || {});
      var relook = applyLook(set, s.eraState);
      // Font, and Dim at night. A font from Home Assistant only once the plugin has it, as it says by its stamp:
      // Antonio until then.
      var userFont = String(s.userFont || '');
      var af = userFont ? 'af-user' : FONT_CLASS[set.answerFont] || '';
      if (userFont) useUserFont(userFont);
      if (af !== answerFontNow) {
        Object.keys(FONT_CLASS).forEach(function (f) { document.documentElement.classList.remove(FONT_CLASS[f]); });
        document.documentElement.classList.remove('af-user');
        if (af) document.documentElement.classList.add(af);
        answerFontNow = af; relook = true;
      }
      // The plugin works out dark from the light sensor and Dim below (0 is off).
      var dim = !!s.night;
      stage.classList.toggle('night', dim); dock.classList.toggle('night', dim);
      labelSet = set;
      var labels = JSON.stringify(Object.keys(set).filter(function (k) { return /^(label|monitor)/.test(k); }).map(function (k) { return [k, set[k]]; }));
      if (labels !== labelsNow) { labelsNow = labels; applyLabels(); }
      setFrameRate(set.frameRate || 'Auto');
      // Console animation, timed as on thelcars.com, at the chosen speed.
      // Animation speed 0 turns the console's animation off.
      // The skin and the screensaver each have their own speed.
      var speedSetting = saver ? set.screensaverAnimationSpeed : set.animationSpeed;
      var speed = speedSetting == null ? 100 : Number(speedSetting);
      calm = speed === 0 || !isFinite(speed);
      stage.classList.toggle('calm', calm);
      spd = calm ? 1 : Math.max(0.05, Math.min(3, speed / 100));
      if (spd !== spdTicked) { spdTicked = spd; tickDigits(); }
      var rate = Number(set.scrollSpeed == null ? 100 : set.scrollSpeed) / 100;
      scrollRate = isFinite(rate) && rate > 0 ? Math.max(0.25, Math.min(3, rate)) : 1;
      bannerSet = set; roomNow = s.room || ''; deviceNow = s.device || '';
      showBanner();
      var name = set.name == null || !String(set.name).trim() ? 'Computer' : String(set.name);
      setText($('ansTag'), name); setText($('dcap').firstChild, name.length > 9 ? 'LCARS' : name);
      setVar('--scale', Math.max(0.5, Math.min(2, Number(s.textScale) || 1)));
      setVar('--backdrop', s.background == null ? 0.94 : Math.max(0, Math.min(1, Number(s.background))));
      var next = LABEL[s.phase] ? s.phase : 'listening';
      // KS can still say listening while a quick answer starts. Once the command is in, it's past listening.
      if (next === 'listening' && s.answer) next = 'answering';
      else if (next === 'listening' && s.command) next = 'thinking';
      if (next !== phase) { phase = next; showPhase(); }
      var cmd = s.command || '', ans = s.answer || '', idle = !cmd && !ans;
      if (mode === 'docked') {
        $('dprompt').hidden = !idle;
        setText($('dsaid'), cmd); $('dsaid').hidden = !cmd;
        setText($('danswer'), ans); $('danswer').hidden = !ans;
        $('danswer').classList.toggle('typing', !!s.streaming);
        stepAll(); wake();
        return;
      }
      $('prompt').hidden = !idle;
      setText($('said'), cmd);
      $('said').hidden = $('saidTag').hidden = !cmd;
      $('asked').hidden = !cmd || stage.classList.contains('portrait');
      fitAsked();
      // A new turn starts at the top, with a new speech clock.
      if (fitAnswer === null || ans.indexOf(fitAnswer) !== 0 || cmd !== $('said').dataset.turn) {
        $('said').dataset.turn = cmd;
        following = true;
        reply.scrollTop = 0;
        roomyTurn = false;
        paceClock = 0; paceSpeed = 0; paceLast = 0; paceWanted = false;
      }
      setText($('answer'), ans); $('answer').hidden = $('ansTag').hidden = !ans;
      $('answer').classList.toggle('typing', !!s.streaming);
      stepAll(); wake();
      // The last three actions, rebuilt only when they change.
      var lines = (s.tools || []).slice(-3).map(String), linesKey = JSON.stringify(lines);
      if (linesKey !== toolsNow) {
        toolsNow = linesKey;
        var tools = $('tools');
        tools.innerHTML = '';
        lines.forEach(function (line) {
          var li = document.createElement('li');
          li.textContent = line;
          tools.appendChild(li);
        });
        tools.hidden = !tools.firstChild;
      }
      reply.hidden = !ans;
      aheadNow = s.ahead || '';
      earlyNow = s.early === true;
      guessPanel(s.tools || []);
      var panelWas = panelNow;
      if (relook) relayout(); else placePanel();
      var sizing = JSON.stringify([cmd, toolsNow, !!s.streaming, vars['--scale'], labelsNow, name, panelNow]);
      // relayout() has just fitted them.
      paceFrom(ans, !!ans && !s.streaming);
      if (relook) { fitKey = sizing; fitAnswer = ans; settleWords(); }
      else if (panelNow !== panelWas || fitLater) fitAfterPaint(sizing, ans);
      else { fitWords(sizing, ans); settleWords(); }
    },
    // The turn's actions, sent by the plugin on their own ahead of the next state, so the console makes way for
    // Kiosk Satellite's panel as soon as it can. The words are refitted after the frame is painted.
    actions: function (tools) { makeWay(tools, aheadNow); },
    // The frame Kiosk Satellite's coming panel needs, from LLM Tool Call Helper, ahead of the next state.
    ahead: function (kind) { makeWay(null, String(kind || '')); },
    level: function (value) {
      target = Math.max(0, Math.min(1, Number(value) || 0));
      if (target) wake();
    }
  };

  // The frame goes up at once and the words are refitted after it's painted.
  function makeWay(tools, ahead) {
    if (mode !== 'full' || saver) return;
    aheadNow = ahead;
    var panelWas = panelNow;
    guessPanel(tools);
    placePanel();
    if (panelNow === panelWas) return;
    fitKey = null;
    requestAnimationFrame(function () { setTimeout(function () { fit(); settleWords(); }, 0); });
  }

  // As a screensaver, the options are the settings. The plugin's own screensaver view, for a font from Home
  // Assistant, hands new ones to lcars.screensaver while it shows, so it changes in place without reloading.
  function applySaver(opts) {
    window.lcars.update({ phase: 'done', settings: opts, room: opts.foundRoom || '', device: opts.device || '',
      eraState: opts.eraState || '', night: opts.night === true || opts.night === 'true', background: 1, userFont: opts.userFont || '',
      sidebar: { sb1: opts.sb1, sb2: opts.sb2, sb3: opts.sb3, sb4: opts.sb4, sb5: opts.sb5, sb6: opts.sb6, sb7: opts.sb7 } });
    showWeather(opts, opts);
    if (document.fonts) document.fonts.ready.then(fitWeather);
    clock();
  }
  if (saver) {
    var opts = saverOpts || {};
    if (!saverOpts) params.forEach(function (v, k) { if (k !== 'mode') opts[k] = /^\d+$/.test(v) ? Number(v) : v; });
    applySaver(opts);
    window.lcars.screensaver = function (next) { if (next && typeof next === 'object') applySaver(next); };
  }

  // Opened in a browser on its own, ?demo plays a made-up turn: see demo.js.
  if (params.has('demo') && !saver) {
    var demoScript = document.createElement('script');
    demoScript.src = 'demo.js';
    document.body.appendChild(demoScript);
  }
})();
