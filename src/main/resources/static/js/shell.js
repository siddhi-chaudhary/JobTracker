'use strict';
/* Authenticated page shell: verifies the session, renders the sidebar, exposes Shell.ready(cb). */
const NAV = [['dashboard', 'Dashboard', '▦', '/dashboard.html'], ['applications', 'My Applications', '☰', '/applications.html'], ['add', 'Add Application', '＋', '/application-form.html'],
  ['interviews', 'Interviews', '☎', '/interviews.html'], ['calendar', 'Calendar', '▤', '/calendar.html'], ['emails', 'Email Activity', '✉', '/emails.html'],
  ['analytics', 'Analytics', '◔', '/analytics.html'], ['settings', 'Settings', '⚙', '/settings.html']];
const Shell = {
  me: null,
  async ready(cb) {
    try { this.me = await API.get('/api/me'); } catch (e) { return; }
    setTZ(this.me.timezone);
    if (!this.me.onboardingCompleted && !['onboarding', 'settings'].includes(document.body.dataset.page)) { location.href = '/onboarding.html'; return; }
    const page = document.body.dataset.page;
    document.body.insertAdjacentHTML('afterbegin', `<div class="shell"><aside class="side" id="side"><div class="brand">Job<span>Tracker</span></div>
      <nav aria-label="Main">${NAV.map(n => `<a href="${n[3]}" class="${n[0] === page ? 'active' : ''}" ${n[0] === page ? 'aria-current="page"' : ''}><span aria-hidden="true">${n[2]}</span>${n[1]}</a>`).join('')}</nav>
      <div class="profile"><b>${esc(this.me.fullName)}</b><span class="muted">${esc(this.me.email)}</span><button id="logout">Log out</button></div></aside>
      <main class="main" id="main"><button class="secondary menu-btn" id="menu" aria-label="Open menu">☰ Menu</button><div id="content"></div></main></div>`);
    $('#menu').onclick = () => $('#side').classList.toggle('open');
    $('#logout').onclick = Shell.logout;
    await cb(this.me, $('#content'));
  },
  async logout() { try { await API.post('/api/auth/logout', {}, { noRedirect: true }); } catch (e) {} location.href = '/login.html'; }
};

/** Shared add/edit interview dialog (used by Interviews and Application Details). */
async function openInterviewForm({ applicationId, interview, onSaved }) {
  let appSelect = '';
  if (!applicationId && !interview) {
    const r = await API.get('/api/applications?size=100&sort=company&dir=asc');
    if (!r.items.length) { toast('Add an application first', 'err'); return; }
    appSelect = `<label for="appId">Application</label><select id="appId" required>${r.items.map(a => `<option value="${a.id}">${esc(a.company)} – ${esc(a.role)}</option>`).join('')}</select>`;
  }
  const i = interview || {};
  const m = modal(interview ? 'Edit interview' : 'Add interview', `<form id="ifm">${appSelect}
    <div class="grid g2"><div><label for="roundName">Round name</label><input id="roundName" name="roundName" maxlength="100" value="${esc(i.roundName || '')}" placeholder="Technical Round 1"></div>
    <div><label for="mode">Mode</label><select id="mode" name="mode"><option value="">–</option>${['ONLINE', 'ONSITE', 'PHONE'].map(x => `<option ${i.mode === x ? 'selected' : ''}>${x}</option>`).join('')}</select></div>
    <div><label for="interviewDate">Date</label><input type="date" id="interviewDate" name="interviewDate" required value="${esc(i.interviewDate || '')}"></div>
    <div><label for="interviewTime">Time</label><input type="time" id="interviewTime" name="interviewTime" required value="${esc((i.interviewTime || '').slice(0, 5))}"></div>
    <div><label for="timezone">Timezone</label><input id="timezone" name="timezone" value="${esc(i.timezone || TZ)}" list="tzl"><datalist id="tzl">${(Intl.supportedValuesOf ? Intl.supportedValuesOf('timeZone') : []).map(z => `<option value="${esc(z)}">`).join('')}</datalist></div>
    <div><label for="location">Location</label><input id="location" name="location" value="${esc(i.location || '')}"></div></div>
    <label for="meetingLink">Meeting link</label><input id="meetingLink" name="meetingLink" type="url" placeholder="https://" value="${esc(i.meetingLink || '')}">
    ${interview ? `<div class="grid g2"><div><label for="status">Status</label><select id="status" name="status">${['SCHEDULED', 'COMPLETED', 'RESCHEDULED', 'CANCELLED'].map(x => `<option ${i.status === x ? 'selected' : ''}>${x}</option>`).join('')}</select></div>
    <div><label for="outcome">Outcome</label><select id="outcome" name="outcome">${['AWAITING_RESULT', 'PASSED', 'FAILED'].map(x => `<option ${i.outcome === x ? 'selected' : ''}>${x}</option>`).join('')}</select></div></div>` : ''}
    <label for="notes">Preparation notes</label><textarea id="notes" name="notes">${esc(i.notes || '')}</textarea><div id="ferr"></div>
    <div class="row mt" style="justify-content:flex-end"><button type="button" class="secondary" data-close>Cancel</button><button type="submit">Save</button></div></form>`);
  $('#ifm', m.el).addEventListener('submit', async e => {
    e.preventDefault();
    await busy(e.submitter, async () => {
      try {
        const d = formJson(e.target); const id = d.appId || applicationId; delete d.appId;
        if (interview) await API.patch('/api/interviews/' + interview.id, d); else await API.post(`/api/applications/${id}/interviews`, d);
        m.close(); toast('Interview saved', 'ok'); onSaved && onSaved();
      } catch (err) { $('#ferr', m.el).innerHTML = `<div class="alert err">${esc(err.message)}</div>`; }
    });
  });
}
