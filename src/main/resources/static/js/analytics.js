'use strict';
Shell.ready(async (me, root) => {
  root.innerHTML = `<div class="pagehead"><div><h1>Analytics</h1><p class="muted">Calculated live from your applications and interviews. Each application is counted once; saved jobs are excluded.</p></div></div>${rangeFilters()}<div id="body">${spinner()}</div>`;
  const pct = v => v == null ? '–' : v + '%';
  async function load() {
    try {
      const a = await API.get('/api/analytics' + API.qs({ from: $('#from').value, to: $('#to').value }));
      const card = (n, l, tip) => `<div class="card"><div class="metric"><div class="n">${n}</div><div class="l">${l}</div></div><div class="muted small" style="margin-top:.4rem">${tip}</div></div>`;
      $('#body').innerHTML = `<div class="grid g3">${card(a.totalApplications, 'Total applications', 'Submitted applications (not saved/archived).')}
        ${card(pct(a.interviewInvitationRate), 'Interview invitation rate', 'Applications with at least one interview ÷ total.')}${card(pct(a.rejectionRate), 'Rejection rate', 'Applications currently Rejected ÷ total.')}
        ${card(pct(a.offerRate), 'Offer rate', 'Applications with an offer ÷ total.')}${card(pct(a.interviewConversion), 'Interview conversion', 'Interviewed applications that reached an offer.')}
        ${card(a.interviewRounds, 'Interview rounds', a.averageRoundsPerInterviewedApplication == null ? 'No interviews yet.' : 'Average ' + a.averageRoundsPerInterviewedApplication + ' per interviewed application.')}</div>
        <div class="grid g2 mt"><div class="card"><h2>Applications per month</h2><canvas id="a1" height="180"></canvas></div><div class="card"><h2>Applications by status</h2><canvas id="a2" height="180"></canvas></div>
        <div class="card"><h2>By job type</h2><canvas id="a3" height="180"></canvas></div><div class="card"><h2>By source</h2><canvas id="a4" height="180"></canvas></div>
        <div class="card"><h2>Interview rounds per application</h2><canvas id="a5" height="180"></canvas></div></div>`;
      const k = o => Object.keys(o), v = o => Object.values(o);
      Charts.draw('a1', 'line', k(a.applicationsPerMonth), v(a.applicationsPerMonth), 'Applications');
      Charts.draw('a2', 'doughnut', k(a.byStatus).map(x => STATUS_LABEL[x] || x), v(a.byStatus));
      Charts.draw('a3', 'bar', k(a.byJobType), v(a.byJobType), 'Applications'); Charts.draw('a4', 'bar', k(a.bySource), v(a.bySource), 'Applications');
      Charts.draw('a5', 'bar', k(a.interviewRoundsDistribution), v(a.interviewRoundsDistribution), 'Applications');
    } catch (e) { fail(e); $('#body').innerHTML = empty('Could not load analytics'); }
  }
  $('#apply').onclick = load; $('#clear').onclick = () => { $('#from').value = $('#to').value = ''; load(); }; load();
});
