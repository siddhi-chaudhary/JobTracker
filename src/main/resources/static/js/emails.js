'use strict';
Shell.ready(async (me, root) => {
  const st = { category: '', status: '', page: 0 };
  const CATS = [['', 'All'], ['confirmations', 'Application confirmations'], ['assessments', 'Assessments'], ['interviews', 'Interviews'], ['rejections', 'Rejections'], ['offers', 'Offers'], ['other', 'Other job-related']];
  const STAT = [['', 'Any status'], ['NEEDS_REVIEW', 'Needs review'], ['CONFIRMED', 'Confirmed'], ['REJECTED', 'Rejected detections'], ['IGNORED', 'Ignored']];
  root.innerHTML = `<div class="pagehead"><div><h1>Email activity</h1><p class="muted">Job-related emails found in Gmail. AI suggests; you review and confirm.</p></div><div class="row"><button class="secondary" id="sync">Sync now</button></div></div>
    <div id="gstate"></div><div class="chips" id="cats">${CATS.map(c => `<button class="chip ${c[0] === '' ? 'on' : ''}" data-c="${c[0]}">${c[1]}</button>`).join('')}</div>
    <div class="card"><div class="filters"><div><label for="q">Search</label><input id="q" type="search" placeholder="Subject, sender, company"></div>
    <div><label for="status">Review status</label><select id="status">${STAT.map(s => `<option value="${s[0]}">${s[1]}</option>`).join('')}</select></div>
    <div><label for="from">From</label><input type="date" id="from"></div><div><label for="to">To</label><input type="date" id="to"></div></div>
    <div class="tablewrap" id="tbl">${spinner()}</div><div class="pager" id="pager"></div></div>`;
  const g = await API.get('/api/integrations/google/status').catch(() => null);
  if (g) $('#gstate').innerHTML = g.connected ? `<div class="alert info">Gmail connected as <b>${esc(g.googleEmail)}</b>. Last sync: ${fmtDT(g.lastSyncAt)}. AI provider: <b>${esc(g.aiProvider)}</b>${g.aiProvider === 'heuristic' ? ' (keyword matching only – configure an AI provider for better extraction)' : ''}.</div>`
    : `<div class="alert warn">${g.needsReconnect ? 'Gmail access expired or was revoked. ' : 'Gmail is not connected. '}<a href="/settings.html?section=integrations">${g.needsReconnect ? 'Reconnect' : 'Connect Gmail'}</a> to detect job emails automatically. Manual tracking works without it.</div>`;
  $('#sync').disabled = !(g && g.connected);
  $('#sync').onclick = async e => busy(e.target, async () => { try { const r = await API.post('/api/integrations/google/sync'); toast(`Sync finished: ${r.newDetections} new detection(s)`, 'ok'); load(); } catch (x) { fail(x); } });
  let timer;
  async function load() {
    try {
      const r = await API.get('/api/email-detections' + API.qs({ category: st.category, status: $('#status').value, q: $('#q').value, from: $('#from').value, to: $('#to').value, page: st.page }));
      $('#tbl').innerHTML = r.items.length ? `<table><thead><tr><th>Subject</th><th>Sender</th><th>Received</th><th>Company</th><th>Role</th><th>Type</th><th>Confidence</th><th>Review</th></tr></thead><tbody>
        ${r.items.map(d => `<tr data-id="${d.id}" tabindex="0" style="cursor:pointer"><td class="wrap" style="max-width:280px"><b>${esc(d.subject || '(no subject)')}</b></td><td>${esc((d.sender || '').replace(/<.*>/, '').trim() || d.sender || '')}</td><td>${fmtDT(d.receivedAt)}</td>
        <td>${esc(d.company || '–')}</td><td>${esc(d.role || '–')}</td><td>${badge(d.eventType)}</td><td>${Math.round(d.confidence * 100)}%</td><td>${badge(d.status)}</td></tr>`).join('')}</tbody></table>`
        : empty('No emails to show', g && g.connected ? 'Nothing matches these filters yet.' : 'Connect Gmail to start detecting job emails.');
      $('#pager').innerHTML = r.totalPages > 1 ? `<button class="secondary small" data-p="${r.page - 1}" ${r.page === 0 ? 'disabled' : ''}>Previous</button><span>Page ${r.page + 1} of ${r.totalPages}</span><button class="secondary small" data-p="${r.page + 1}" ${r.page + 1 >= r.totalPages ? 'disabled' : ''}>Next</button>` : '';
    } catch (e) { fail(e); }
  }
  async function open(id) {
    let d, apps;
    try { [d, apps] = await Promise.all([API.get('/api/email-detections/' + id), API.get('/api/applications?size=100&sort=company&dir=asc')]); } catch (e) { return fail(e); }
    const candIds = new Set(d.candidates.map(c => c.id));
    const opt = a => `<option value="${a.id}" ${d.linkedApplicationId == a.id ? 'selected' : ''}>${esc(a.company)} – ${esc(a.role)} (${esc(STATUS_LABEL[a.status] || a.status)})</option>`;
    const v = x => esc(x ?? '');
    const done = d.status === 'CONFIRMED';
    const m = modal('Review detection', `
      <div class="card" style="box-shadow:none;background:#f8fafc"><b>${esc(d.subject || '(no subject)')}</b><br><span class="muted small">From ${esc(d.sender || '')} · ${fmtDT(d.receivedAt)}</span>
        <pre style="white-space:pre-wrap;font:inherit;max-height:170px;overflow:auto;margin:.6rem 0 0">${esc(d.excerpt || '(no stored excerpt)')}</pre></div>
      <p>Classification: ${badge(d.eventType)} · Confidence <b>${Math.round(d.confidence * 100)}%</b> · Classifier: ${esc(d.classifier || '')} · Status: ${badge(d.status)}</p>
      ${d.classifier === 'heuristic' ? '<div class="alert warn">Detected by keyword matching, not AI. Please check every field.</div>' : ''}
      <h2>Review detection</h2><form id="rf"><div id="rerr"></div>
      <label class="check"><input type="checkbox" name="jobRelated" ${d.jobRelated ? 'checked' : ''}> This email is job-related</label>
      <div class="grid g2">
      <div><label for="eventType">Event type</label><select id="eventType" name="eventType">${Object.entries(EVENT_LABEL).map(([k, l]) => `<option value="${k}" ${d.eventType === k ? 'selected' : ''}>${l}</option>`).join('')}</select></div>
      <div><label for="linked">Linked application</label><select id="linked"><option value="">— choose —</option><option value="NEW">＋ Create a new application from this email</option>
        ${d.candidates.length ? `<optgroup label="Same company">${d.candidates.map(c => opt({ id: c.id, company: c.company, role: c.role, status: c.status })).join('')}</optgroup>` : ''}
        <optgroup label="All applications">${apps.items.filter(a => !candIds.has(a.id)).map(opt).join('')}</optgroup></select></div>
      <div><label for="company">Company</label><input id="company" name="company" value="${v(d.company)}"></div><div><label for="role">Job role</label><input id="role" name="role" value="${v(d.role)}"></div>
      <div><label for="applicationDate">Application date</label><input type="date" id="applicationDate" name="applicationDate" value="${v(d.applicationDate)}"></div>
      <div><label for="roundName">Interview round</label><input id="roundName" name="roundName" value="${v(d.roundName)}"></div>
      <div><label for="interviewDate">Interview date</label><input type="date" id="interviewDate" name="interviewDate" value="${v(d.interviewDate)}"></div>
      <div><label for="interviewTime">Interview time</label><input type="time" id="interviewTime" name="interviewTime" value="${v((d.interviewTime || '').slice(0, 5))}"></div>
      <div><label for="timezone">Timezone</label><input id="timezone" name="timezone" value="${v(d.timezone || TZ)}"></div>
      <div><label for="mode">Interview mode</label><select id="mode" name="mode"><option value="">–</option>${['ONLINE', 'ONSITE', 'PHONE'].map(x => `<option ${d.mode === x ? 'selected' : ''}>${x}</option>`).join('')}</select></div>
      <div><label for="meetingLink">Meeting link</label><input id="meetingLink" name="meetingLink" value="${v(d.meetingLink)}"></div><div><label for="location">Location</label><input id="location" name="location" value="${v(d.location)}"></div>
      <div><label for="responseDeadline">Offer response deadline</label><input type="date" id="responseDeadline" name="responseDeadline" value="${v(d.responseDeadline)}"></div>
      <div><label for="followUpDate">Follow-up date</label><input type="date" id="followUpDate" name="followUpDate" value="${v(d.followUpDate)}"></div>
      <div><label for="interviewOutcome">Interview outcome (results)</label><select id="interviewOutcome" name="interviewOutcome"><option value="">–</option>${['PASSED', 'FAILED'].map(x => `<option ${d.interviewOutcome === x ? 'selected' : ''}>${x}</option>`).join('')}</select></div></div>
      <label for="offerInfo">Offer information</label><textarea id="offerInfo" name="offerInfo">${v(d.offerInfo)}</textarea>
      ${done ? '<div class="alert ok">This detection is confirmed and has already updated your application.</div>' : ''}
      <div class="row mt" style="justify-content:flex-end">
        <button type="button" class="secondary" data-act="ignore" ${done ? 'disabled' : ''} title="Hide from the review queue">Ignore</button>
        <button type="button" class="secondary" data-act="reject" ${done ? 'disabled' : ''} title="Mark the AI detection as wrong. No changes are made.">Reject detection</button>
        <button type="button" class="secondary" data-act="link" ${done ? 'disabled' : ''} title="Remember the chosen application without changing anything yet">Link to existing application</button>
        <button type="button" class="secondary" data-act="save" ${done ? 'disabled' : ''} title="Save edits only; nothing else changes">Save corrections</button>
        <button type="button" data-act="confirm" ${done ? 'disabled' : ''} title="Apply this to your application, interviews and calendar">Confirm &amp; save</button></div></form>`, { wide: true });
    const body = () => { const o = formJson($('#rf', m.el)); const l = $('#linked', m.el).value; if (l === 'NEW') o.createNewApplication = true; else if (l) o.linkedApplicationId = +l; return o; };
    $('#rf', m.el).addEventListener('click', async e => {
      const b = e.target.closest('[data-act]'); if (!b) return; const act = b.dataset.act; const err = $('#rerr', m.el); err.innerHTML = '';
      await busy(b, async () => {
        try {
          if (act === 'confirm') await API.post(`/api/email-detections/${id}/confirm`, body());
          else if (act === 'save') await API.patch(`/api/email-detections/${id}/review`, body());
          else if (act === 'reject') { if (!await confirmDialog('Mark this detection as incorrect? No application will be changed.', { okText: 'Reject detection', danger: false })) return; await API.post(`/api/email-detections/${id}/reject`); }
          else if (act === 'ignore') await API.post(`/api/email-detections/${id}/ignore`);
          else if (act === 'link') { const l = $('#linked', m.el).value; if (!l || l === 'NEW') throw new Error('Choose an existing application first'); await API.post(`/api/email-detections/${id}/link`, { applicationId: +l }); }
          toast(act === 'confirm' ? 'Saved. Application, interviews, calendar and dashboard are updated.' : 'Done', 'ok'); m.close(); load();
        } catch (x) { err.innerHTML = `<div class="alert err">${esc(x.message)}</div>`; }
      });
    });
  }
  root.addEventListener('click', e => {
    const c = e.target.closest('#cats .chip'); if (c) { st.category = c.dataset.c; st.page = 0; $$('#cats .chip').forEach(x => x.classList.toggle('on', x === c)); load(); }
    const p = e.target.closest('[data-p]'); if (p) { st.page = +p.dataset.p; load(); }
    const r = e.target.closest('tr[data-id]'); if (r) open(r.dataset.id);
  });
  root.addEventListener('keydown', e => { const r = e.target.closest('tr[data-id]'); if (r && e.key === 'Enter') open(r.dataset.id); });
  $('#q').oninput = () => { clearTimeout(timer); timer = setTimeout(() => { st.page = 0; load(); }, 300); };
  ['status', 'from', 'to'].forEach(i => $('#' + i).onchange = () => { st.page = 0; load(); });
  await load();
  if (qparam('open')) open(qparam('open'));
});
