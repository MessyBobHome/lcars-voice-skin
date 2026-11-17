// Opened in a browser on its own, ?demo plays a made-up turn so the look can be checked. lcars.js loads this file
// only then. ?demo&phase=thinking (etc.) freezes on that step, for screenshots; ?demo=weather plays a weather turn.
(function () {
  'use strict';
  var params = new URLSearchParams(location.search);
  var Q = 'What is the weather like today?';
  var A = 'It is 14 degrees and partly cloudy, with light rain expected this evening. Take a coat if you are heading out.';
  var steps = [
    [0, { phase: 'listening' }],
    [2500, { phase: 'thinking', command: Q }],
    [4500, { phase: 'answering', command: Q, answer: 'It is 14 degrees and partly cloudy, ', streaming: true }],
    [5500, { phase: 'answering', command: Q, answer: A, tools: ['Turned on the porch light'] }],
    [12000, { phase: 'done', command: Q, answer: A, tools: ['Turned on the porch light'] }]
  ];
  if (params.get('demo') === 'weather') {
    Q = 'Show me the weather for the week.';
    A = 'The weather for the week will be rainy every day with temperatures ranging from 23 to 31 degrees. Precipitation is almost guaranteed on most days, with humidity between 67% and 80%.';
    steps.forEach(function (st) { if (st[1].command) { st[1].command = Q; if (st[1].answer) st[1].answer = A; st[1].tools = st[1].answer ? ['Get weather forecast'] : []; } });
  }
  // Settings can be tried in the demo too: ?demo&era=Picard&textAnswer=150
  var demoSet = {};
  params.forEach(function (v, k) { if (k !== 'demo' && k !== 'phase' && k !== 'mode') demoSet[k] = /^\d+$/.test(v) ? Number(v) : v; });
  steps.forEach(function (st) {
    st[1].settings = demoSet;
    // What the plugin itself would add: &night=1 for Night mode, &eraState=Picard for the era entity.
    st[1].night = params.has('night');
    st[1].eraState = params.get('eraState') || '';
  });
  var freeze = params.get('phase');
  if (freeze) {
    var pick = steps.filter(function (st) { return st[1].phase === freeze; }).pop();
    window.lcars.update(pick ? pick[1] : steps[0][1]);
  } else {
    steps.forEach(function (step) { setTimeout(function () { window.lcars.update(step[1]); }, step[0]); });
  }
  setInterval(function () {
    var t = performance.now() / 1000;
    var talking = freeze ? (freeze === 'answering' || freeze === 'listening') : (t % 13 < 2.5 || (t % 13 > 4.5 && t % 13 < 12));
    window.lcars.level(talking ? 0.3 + 0.4 * Math.abs(Math.sin(t * 7)) * Math.random() : 0);
  }, 33);
})();
