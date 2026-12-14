'use strict';
Shell.ready(async (me, root) => {
  const s = await API.get('/api/settings'); const days = s.preferences.defaultRangeDays || 0;
  root.innerHTML = `<div class="pagehead"><div><h1>Dashboard</h1><p class="muted">Welcome back, ${esc(me.fullName.split(' ')[0])}.</p></div>
    <div class="row"><a class="btn" href="/application-form.html">＋ Add application</a></div></div>${rangeFilters()}<div id="body">${spinner()}</div>`;
  if (days > 0) { const d = new Date(); d.setDate(d.getDate() - days); $('#from').value = d.toLocaleDateString('en-CA'); }
  const load = async () => {
    try {
      const q = API.qs({ from: $('#from').value, to: $('#to').value });
      const [m, act] = await Promise.all([API.get('/api/dashboard/summary' + q), API.get('/api/dashboard/activity')]);
      const card = (n, l, href) => `<a class="card metric" href="${href}"><div class="n">${n}</div><div class="l">${l}</div></a>`;
      $('#body').innerHTML = `<div class="grid g5">${card(m.totalApplications, 'Total applications', '/applications.html?group=submitted')}${card(m.interviews, 'Interviews (applications)', '/interviews.html')}
        ${card(m.rejected, 'Rejected', '/applications.html?status=REJECTED')}${card(m.pending, 'Pending', '/applications.html?group=pending')}${card(m.offers, 'Offers received', '/applications.html?group=offers')}</div>
        <p class="muted small">${m.interviewRounds} interview round(s) in total · ${m.pendingReviews} email detection(s) awaiting review</p>
        <div class="grid g3 mt"><div class="card"><h2>Applications by status</h2><canvas id="c1" height="200"></canvas></div>
        <div class="card"><h2>Applications over time</h2><canvas id="c2" height="200"></canvas></div>
        <div class="card"><h2>Interview progress</h2><canvas id="c3" height="200"></canvas></div></div>
        <div class="grid g3 mt"><div class="card"><h2>Upcoming interviews</h2>${m.upcomingInterviews.length ? m.upcomingInterviews.map(i => `<p><a href="/application-detail.html?id=${i.applicationId}"><b>${esc(i.company)}</b></a> · ${esc(i.roundName)}<br><span class="muted small">${fmtDT(i.startsAt, i.timezone)}</span></p>`).join('') : empty('Nothing scheduled', 'Interviews you add appear here.')}</div>
        <div class="card"><h2>Recent activity</h2>${act.length ? `<ul class="timeline">${act.slice(0, 6).map(a => `<li><b>${esc(a.title)}</b><br><span class="muted small">${esc(a.company || '')} · ${fmtDT(a.occurredAt)}</span></li>`).join('')}</ul>` : empty('No activity yet', 'Add your first application.')}</div>
        <div class="card"><h2>Recent email detections</h2>${m.recentDetections.length ? m.recentDetections.map(d => `<p><a href="/emails.html?open=${d.id}">${esc(d.subject || '(no subject)')}</a><br>${badge(d.eventType)} ${badge(d.status)}</p>`).join('') : empty('No detections', 'Connect Gmail in Settings → Integrations (optional).')}</div></div>
        <div class="card mt"><h2>Quick actions</h2><div class="row"><a class="btn secondary" href="/application-form.html">Add application</a><a class="btn secondary" href="/interviews.html">Add interview</a><a class="btn secondary" href="/emails.html">Review emails</a><a class="btn secondary" href="/calendar.html">Open calendar</a></div></div>`;
      Charts.draw('c1', 'doughnut', Object.keys(m.statusCounts).map(k => STATUS_LABEL[k] || k), Object.values(m.statusCounts));
      Charts.draw('c2', 'line', Object.keys(m.overTime), Object.values(m.overTime), 'Applications');
      Charts.draw('c3', 'bar', Object.keys(m.interviewProgress), Object.values(m.interviewProgress), 'Interviews');
    } catch (e) { fail(e); $('#body').innerHTML = empty('Could not load the dashboard'); }
  };
  $('#apply').onclick = load; $('#clear').onclick = () => { $('#from').value = $('#to').value = ''; load(); };
  load();
});
