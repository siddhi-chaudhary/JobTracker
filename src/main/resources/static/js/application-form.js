'use strict';
Shell.ready(async (me, root) => {
  const id = qparam('id'); let a = {};
  if (id) { try { a = (await API.get('/api/applications/' + id)).application; } catch (e) { fail(e); return; } }
  const f = (n, l, t = 'text', extra = '') => `<div><label for="${n}">${l}</label><input id="${n}" name="${n}" type="${t}" value="${esc(a[n] || '')}" ${extra}></div>`;
  const sel = (n, l, opts, cur) => `<div><label for="${n}">${l}</label><select id="${n}" name="${n}"><option value="">–</option>${opts.map(o => `<option value="${esc(o[0])}" ${cur === o[0] ? 'selected' : ''}>${esc(o[1])}</option>`).join('')}</select></div>`;
  root.innerHTML = `<div class="pagehead"><div><h1>${id ? 'Edit application' : 'Add application'}</h1><p class="muted">Works without Gmail. Dates and statuses feed the calendar, dashboard and analytics.</p></div></div>
  <form class="card" id="f" novalidate><div id="ferr"></div><div class="grid g2">
    ${f('company', 'Company name *', 'text', 'required maxlength="200"')}${f('role', 'Job role *', 'text', 'required maxlength="200"')}
    ${f('applicationDate', 'Application date', 'date')}
    <div><label for="status">Status</label><select id="status" name="status">${Object.entries(STATUS_LABEL).map(([k, v]) => `<option value="${k}" ${(a.status || 'APPLIED') === k ? 'selected' : ''}>${v}${k === 'SAVED' ? ' (not counted as applied)' : ''}</option>`).join('')}</select></div>
    ${f('jobLink', 'Job link', 'url', 'placeholder="https://"')}${f('location', 'Location')}
    ${sel('jobType', 'Job type', ['Full-time', 'Part-time', 'Internship', 'Contract', 'Freelance'].map(x => [x, x]), a.jobType)}${f('source', 'Application source', 'text', 'placeholder="LinkedIn, referral, company site…"')}
    ${f('salary', 'Salary')}${f('currency', 'Currency', 'text', 'maxlength="10" placeholder="INR, USD…"')}${f('followUpDate', 'Follow-up date (adds a calendar entry)', 'date')}${f('tags', 'Tags (comma separated)')}</div>
    <label for="jobDescription">Job description</label><textarea id="jobDescription" name="jobDescription">${esc(a.jobDescription || '')}</textarea>
    <label for="notes">Personal notes</label><textarea id="notes" name="notes">${esc(a.notes || '')}</textarea>
    <div class="row mt"><button type="submit">${id ? 'Save changes' : 'Add application'}</button><a class="btn secondary" href="/applications.html">Cancel</a></div></form>`;
  $('#f').addEventListener('submit', async e => {
    e.preventDefault();
    const d = formJson(e.target);
    if (!d.company.trim() || !d.role.trim()) { $('#ferr').innerHTML = '<div class="alert err">Company and role are required.</div>'; return; }
    await busy(e.submitter, async () => {
      try { const r = id ? await API.put('/api/applications/' + id, d) : await API.post('/api/applications', d); toast('Saved', 'ok'); location.href = '/application-detail.html?id=' + r.id; }
      catch (err) { $('#ferr').innerHTML = `<div class="alert err">${esc(err.message)}</div>`; }
    });
  });
});
