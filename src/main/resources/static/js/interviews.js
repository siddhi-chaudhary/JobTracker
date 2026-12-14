'use strict';
Shell.ready(async (me, root) => {
  let upcoming = true;
  root.innerHTML = `<div class="pagehead"><div><h1>Interviews</h1><p class="muted">Every round of every application.</p></div><button id="add">＋ Add interview</button></div>
    <div class="chips"><button class="chip on" data-t="1">Upcoming</button><button class="chip" data-t="0">All</button></div><div class="card"><div class="tablewrap" id="tbl">${spinner()}</div></div>`;
  async function load() {
    try {
      const list = await API.get('/api/interviews' + API.qs({ upcoming }));
      $('#tbl').innerHTML = list.length ? `<table><thead><tr><th>Company</th><th>Role</th><th>Round</th><th>When</th><th>Mode</th><th>Status</th><th>Outcome</th></tr></thead><tbody>
        ${list.map(i => `<tr data-id="${i.id}" tabindex="0" style="cursor:pointer"><td><b>${esc(i.company)}</b></td><td>${esc(i.role)}</td><td>${esc(i.roundName)}</td><td>${fmtDT(i.startsAt, i.timezone)}</td><td>${esc(i.mode || '–')}</td><td>${badge(i.status)}</td><td>${badge(i.outcome)}</td></tr>`).join('')}</tbody></table>`
        : empty(upcoming ? 'No upcoming interviews' : 'No interviews yet', 'Add one manually or confirm an interview email in Email Activity.');
    } catch (e) { fail(e); }
  }
  async function detail(id) {
    try {
      const r = await API.get('/api/interviews/' + id), i = r.interview;
      const m = modal('Interview details', `<h3>${esc(i.company)} – ${esc(i.role)}</h3><p><b>${esc(i.roundName)}</b> ${badge(i.status)} ${badge(i.outcome)}</p>
        <p>When: <b>${fmtDT(i.startsAt, i.timezone)}</b> (${esc(i.timezone)})<br>Mode: ${esc(i.mode || '–')} · Location: ${esc(i.location || '–')}<br>Meeting link: ${link(i.meetingLink)}</p>
        ${i.notes ? `<p style="white-space:pre-wrap"><b>Notes:</b> ${esc(i.notes)}</p>` : ''}<h3>Interview timeline</h3><ul class="timeline">${r.timeline.map(t => `<li><b>${esc(t.title)}</b><br><span class="muted small">${fmtDT(t.occurredAt)}</span></li>`).join('') || '<li class="muted">No events</li>'}</ul>
        <div class="row mt"><a class="btn secondary" href="/application-detail.html?id=${i.applicationId}">Open application</a><button id="e">Edit</button><button class="secondary" id="x">Mark cancelled</button><button class="danger" id="d">Delete</button></div>`);
      $('#e', m.el).onclick = () => { m.close(); openInterviewForm({ interview: i, onSaved: load }); };
      $('#x', m.el).onclick = async () => { try { await API.patch('/api/interviews/' + id, { status: 'CANCELLED' }); m.close(); load(); } catch (x) { fail(x); } };
      $('#d', m.el).onclick = async () => { if (await confirmDialog('Delete this interview?', { okText: 'Delete' })) { try { await API.del('/api/interviews/' + id); m.close(); load(); } catch (x) { fail(x); } } };
    } catch (e) { fail(e); }
  }
  root.addEventListener('click', e => {
    const c = e.target.closest('.chip'); if (c) { upcoming = c.dataset.t === '1'; $$('.chip').forEach(x => x.classList.toggle('on', x === c)); load(); }
    const r = e.target.closest('tr[data-id]'); if (r) detail(r.dataset.id);
  });
  root.addEventListener('keydown', e => { const r = e.target.closest('tr[data-id]'); if (r && e.key === 'Enter') detail(r.dataset.id); });
  $('#add').onclick = () => openInterviewForm({ onSaved: load });
  load();
});
