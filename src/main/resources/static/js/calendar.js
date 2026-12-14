'use strict';
Shell.ready(async (me, root) => {
  let view = 'month', cur = new Date();
  root.innerHTML = `<div class="pagehead"><div><h1>Calendar</h1><p class="muted">Times shown in ${esc(TZ)}.</p></div><button id="addR">＋ Personal reminder</button></div>
    <div class="row between mb"><div class="row"><button class="secondary" id="prev" aria-label="Previous">‹</button><button class="secondary" id="today">Today</button><button class="secondary" id="next" aria-label="Next">›</button><b id="label"></b></div>
    <div class="chips" style="margin:0"><button class="chip on" data-v="month">Month</button><button class="chip" data-v="week">Week</button><button class="chip" data-v="upcoming">Upcoming</button></div></div><div id="cal">${spinner()}</div>`;
  const pad = n => String(n).padStart(2, '0'), key = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  const evDay = e => e.allDay && e.eventDate ? e.eventDate : ymd(e.startsAt);
  async function load() {
    let days = [], from, to;
    if (view === 'upcoming') { from = new Date(); to = new Date(Date.now() + 90 * 864e5); }
    else if (view === 'week') { const s = new Date(cur); s.setDate(s.getDate() - ((s.getDay() + 6) % 7)); days = [...Array(7)].map((_, i) => { const d = new Date(s); d.setDate(s.getDate() + i); return d; }); from = days[0]; to = new Date(days[6].getTime() + 864e5 * 2); }
    else { const f = new Date(cur.getFullYear(), cur.getMonth(), 1); const s = new Date(f); s.setDate(1 - ((f.getDay() + 6) % 7)); days = [...Array(42)].map((_, i) => { const d = new Date(s); d.setDate(s.getDate() + i); return d; }); from = days[0]; to = new Date(days[41].getTime() + 864e5 * 2); }
    from = new Date(from.getTime() - 864e5);
    try {
      const evs = await API.get('/api/calendar/events' + API.qs({ from: from.toISOString(), to: to.toISOString() }));
      $('#label').textContent = view === 'upcoming' ? 'Next 90 days' : view === 'week' ? `${days[0].toLocaleDateString('en-GB', { day: 'numeric', month: 'short' })} – ${days[6].toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })}` : cur.toLocaleDateString('en-GB', { month: 'long', year: 'numeric' });
      const by = {}; evs.forEach(e => (by[evDay(e)] ||= []).push(e));
      const chip = e => `<button class="ev ${esc(e.type)}" data-ev="${e.id}" title="${esc(e.title)}">${e.allDay ? '' : new Date(e.startsAt).toLocaleTimeString('en-GB', { timeZone: TZ, hour: '2-digit', minute: '2-digit' }) + ' '}${esc(e.title)}</button>`;
      if (view === 'upcoming') {
        $('#cal').innerHTML = evs.length ? `<div class="card">${evs.map(e => `<div class="row between" style="border-bottom:1px solid var(--line);padding:.6rem 0"><div><b>${esc(e.title)}</b><br><span class="muted small">${e.allDay ? fmtD(e.eventDate) : fmtDT(e.startsAt, e.timezone)}</span></div><button class="secondary small" data-ev="${e.id}">Open</button></div>`).join('')}</div>` : empty('Nothing coming up', 'Interviews, follow-ups and deadlines appear here.');
      } else {
        const today = key(new Date());
        $('#cal').innerHTML = `<div class="cal" role="grid">${['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].map(d => `<div class="dow">${d}</div>`).join('')}${days.map(d => `<div class="day ${view === 'month' && d.getMonth() !== cur.getMonth() ? 'dim' : ''} ${key(d) === today ? 'today' : ''}" style="${view === 'week' ? 'min-height:220px' : ''}"><span class="dn">${d.getDate()}</span>${(by[key(d)] || []).map(chip).join('')}</div>`).join('')}</div>`;
      }
      window._evs = evs;
    } catch (e) { fail(e); }
  }
  const step = n => { if (view === 'week') cur.setDate(cur.getDate() + 7 * n); else cur.setMonth(cur.getMonth() + n); load(); };
  $('#prev').onclick = () => step(-1); $('#next').onclick = () => step(1); $('#today').onclick = () => { cur = new Date(); load(); };
  function reminderForm(ev) {
    const e = ev || {}, dt = e.startsAt ? new Date(e.startsAt).toLocaleString('sv-SE', { timeZone: TZ }).slice(0, 16).replace(' ', 'T') : '';
    const m = modal(ev ? 'Edit reminder' : 'New reminder', `<form><label for="t">Title</label><input id="t" required maxlength="255" value="${esc(e.title || '')}"><label for="w">Date &amp; time</label><input type="datetime-local" id="w" required value="${esc(dt)}">
      <label for="ds">Notes</label><textarea id="ds">${esc(e.description || '')}</textarea><div class="row mt between"><div>${ev ? '<button type="button" class="danger" id="rd">Delete</button>' : ''}</div><button type="submit">Save</button></div></form>`);
    $('form', m.el).onsubmit = async x => { x.preventDefault();
      // datetime-local is wall-clock time in the user's saved timezone; convert to an instant
      const [d, t] = $('#w').value.split('T'); const guess = new Date(`${d}T${t}:00Z`); const off = new Date(guess.toLocaleString('en-US', { timeZone: TZ })) - new Date(guess.toLocaleString('en-US', { timeZone: 'UTC' }));
      const body = { title: $('#t').value, description: $('#ds').value, allDay: false, startsAt: new Date(guess.getTime() - off).toISOString() };
      try { ev ? await API.patch('/api/calendar/events/' + ev.id, body) : await API.post('/api/calendar/events', body); m.close(); load(); } catch (er) { fail(er); } };
    if (ev) $('#rd', m.el).onclick = async () => { if (await confirmDialog('Delete this reminder?', { okText: 'Delete' })) { try { await API.del('/api/calendar/events/' + ev.id); m.close(); load(); } catch (er) { fail(er); } } };
  }
  root.addEventListener('click', e => {
    const c = e.target.closest('.chip[data-v]'); if (c) { view = c.dataset.v; $$('.chip[data-v]').forEach(x => x.classList.toggle('on', x === c)); load(); }
    const ev = e.target.closest('[data-ev]'); if (ev) { const o = window._evs.find(x => x.id == ev.dataset.ev); if (!o) return;
      if (o.type === 'REMINDER') reminderForm(o); else location.href = '/application-detail.html?id=' + o.applicationId; }
  });
  $('#addR').onclick = () => reminderForm(null);
  load();
});
