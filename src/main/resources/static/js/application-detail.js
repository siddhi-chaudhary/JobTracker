'use strict';
Shell.ready(async (me, root) => {
  const id = qparam('id'); if (!id) { location.href = '/applications.html'; return; }
  async function load() {
    let r; try { r = await API.get('/api/applications/' + id); } catch (e) { root.innerHTML = empty('Application not found', 'It may have been deleted.'); return; }
    const a = r.application;
    root.innerHTML = `<div class="pagehead"><div><h1>${esc(a.company)}</h1><p class="muted">${esc(a.role)} ${a.archived ? '· <b>Archived</b>' : ''}</p></div>
      <div class="row"><a class="btn secondary" href="/application-form.html?id=${a.id}">Edit</a><button class="secondary" id="addI">＋ Interview</button><button class="secondary" id="addN">＋ Note</button><button class="secondary" id="addF">Set follow-up</button><button class="danger" id="del">Delete</button></div></div>
      <div class="grid g2"><div class="card"><h2>Details</h2>
        <p><label for="st">Status</label><select id="st">${Object.entries(STATUS_LABEL).map(([k, v]) => `<option value="${k}" ${a.status === k ? 'selected' : ''}>${v}</option>`).join('')}</select></p>
        <p>Applied: <b>${fmtD(a.applicationDate)}</b> · Location: <b>${esc(a.location || '–')}</b> · Type: <b>${esc(a.jobType || '–')}</b> · Source: <b>${esc(a.source || '–')}</b></p>
        <p>Compensation: <b>${esc([a.salary, a.currency].filter(Boolean).join(' ') || '–')}</b> · Follow-up: <b>${fmtD(a.followUpDate)}</b></p><p>Job link: ${link(a.jobLink)}</p>
        ${a.offerDetails ? `<div class="alert ok"><b>Offer:</b> ${esc(a.offerDetails)}${a.offerDeadline ? '<br>Respond by ' + fmtD(a.offerDeadline) : ''}</div>` : ''}
        ${a.notes ? `<h3>Notes</h3><p style="white-space:pre-wrap">${esc(a.notes)}</p>` : ''}${a.jobDescription ? `<details><summary>Job description</summary><p style="white-space:pre-wrap">${esc(a.jobDescription)}</p></details>` : ''}</div>
      <div class="card"><h2>Timeline</h2>${r.events.length ? `<ul class="timeline">${r.events.map(e => `<li><b>${esc(e.title)}</b><br><span class="muted small">${fmtDT(e.occurredAt)}${e.description ? ' · ' + esc(e.description) : ''}</span></li>`).join('')}</ul>` : empty('No events yet')}</div></div>
      <div class="grid g2 mt"><div class="card"><h2>Interviews</h2>${r.interviews.length ? r.interviews.map(i => `<div class="row between" style="border-bottom:1px solid var(--line);padding:.5rem 0"><div><b>${esc(i.roundName)}</b> ${badge(i.status)} ${badge(i.outcome)}<br><span class="muted small">${fmtDT(i.startsAt, i.timezone)} · ${esc(i.mode || '')}</span></div>
        <div><button class="secondary small" data-ei="${i.id}">Edit</button> <button class="danger small" data-di="${i.id}">Delete</button></div></div>`).join('') : empty('No interviews', 'Use “＋ Interview” to add one.')}</div>
      <div class="card"><h2>Related emails</h2>${r.emails.length ? r.emails.map(m => `<p><a href="/emails.html?open=${m.id}">${esc(m.subject || '(no subject)')}</a><br>${badge(m.eventType)} ${badge(m.status)}</p>`).join('') : empty('No linked emails')}
      <h2 class="mt">Calendar</h2>${r.calendarEvents.filter(c => c.status === 'ACTIVE').length ? r.calendarEvents.filter(c => c.status === 'ACTIVE').map(c => `<p>${esc(c.title)}<br><span class="muted small">${c.allDay ? fmtD(c.eventDate) : fmtDT(c.startsAt, c.timezone)}</span></p>`).join('') : empty('Nothing scheduled')}</div></div>`;
    $('#st').onchange = async e => { try { await API.patch('/api/applications/' + id, { status: e.target.value }); toast('Status updated', 'ok'); load(); } catch (x) { fail(x); } };
    $('#addI').onclick = () => openInterviewForm({ applicationId: id, onSaved: load });
    $('#addN').onclick = () => { const m = modal('Add note', '<form><label for="nt">Note</label><textarea id="nt" required></textarea><div class="row mt" style="justify-content:flex-end"><button type="submit">Add note</button></div></form>');
      $('form', m.el).onsubmit = async e => { e.preventDefault(); try { await API.post(`/api/applications/${id}/notes`, { text: $('#nt').value }); m.close(); load(); } catch (x) { fail(x); } }; };
    $('#addF').onclick = () => { const m = modal('Follow-up reminder', `<form><label for="fd">Follow-up date</label><input type="date" id="fd" required value="${esc(a.followUpDate || '')}"><div class="row mt" style="justify-content:flex-end"><button type="submit">Save</button></div></form>`);
      $('form', m.el).onsubmit = async e => { e.preventDefault(); try { await API.patch('/api/applications/' + id, { followUpDate: $('#fd').value }); m.close(); toast('Follow-up added to calendar', 'ok'); load(); } catch (x) { fail(x); } }; };
    $('#del').onclick = async () => { if (await confirmDialog('Permanently delete this application with its interviews, timeline and calendar entries?', { okText: 'Delete' })) { try { await API.del('/api/applications/' + id); location.href = '/applications.html'; } catch (x) { fail(x); } } };
    $$('[data-ei]').forEach(b => b.onclick = () => openInterviewForm({ interview: r.interviews.find(i => i.id == b.dataset.ei), onSaved: load }));
    $$('[data-di]').forEach(b => b.onclick = async () => { if (await confirmDialog('Delete this interview and its calendar entry?', { okText: 'Delete' })) { try { await API.del('/api/interviews/' + b.dataset.di); load(); } catch (x) { fail(x); } } });
  }
  load();
});
