'use strict';
Shell.ready(async (me, root) => {
  const st = { page: 0, sort: 'updatedAt', dir: 'desc', group: qparam('group') || '', status: qparam('status') || '', archived: false };
  root.innerHTML = `<div class="pagehead"><div><h1>My applications</h1><p class="muted" id="sub"></p></div><a class="btn" href="/application-form.html">＋ Add application</a></div>
    <div class="card"><div class="filters"><div><label for="q">Search</label><input id="q" type="search" placeholder="Company, role or tag"></div>
    <div><label for="status">Status</label><select id="status"><option value="">All statuses</option>${Object.entries(STATUS_LABEL).map(([k, v]) => `<option value="${k}">${v}</option>`).join('')}</select></div>
    <div><label for="from">Applied from</label><input type="date" id="from"></div><div><label for="to">Applied to</label><input type="date" id="to"></div>
    <div style="flex:0 0 auto"><label class="check" style="margin:0"><input type="checkbox" id="arch"> Archived</label></div></div>
    <div class="tablewrap" id="tbl">${spinner()}</div><div class="pager" id="pager"></div></div>`;
  $('#status').value = st.status;
  const cols = [['company', 'Company'], ['role', 'Role'], ['applicationDate', 'Applied'], ['status', 'Status'], ['location', 'Location'], ['jobType', 'Job type'], ['updatedAt', 'Last updated']];
  let timer;
  async function load() {
    try {
      const r = await API.get('/api/applications' + API.qs({ q: $('#q').value, status: $('#status').value, from: $('#from').value, to: $('#to').value, sort: st.sort, dir: st.dir, page: st.page, size: 10, archived: $('#arch').checked, group: $('#status').value ? '' : st.group }));
      $('#sub').textContent = r.total + ' application' + (r.total === 1 ? '' : 's') + (st.group && !$('#status').value ? ' · filtered: ' + st.group : '');
      $('#tbl').innerHTML = r.items.length ? `<table><thead><tr>${cols.map(c => `<th data-sort="${c[0]}" tabindex="0" aria-sort="${st.sort === c[0] ? (st.dir === 'asc' ? 'ascending' : 'descending') : 'none'}">${c[1]}${st.sort === c[0] ? (st.dir === 'asc' ? ' ▲' : ' ▼') : ''}</th>`).join('')}<th>Actions</th></tr></thead><tbody>
        ${r.items.map(a => `<tr><td><a href="/application-detail.html?id=${a.id}"><b>${esc(a.company)}</b></a></td><td>${esc(a.role)}</td><td>${fmtD(a.applicationDate)}</td><td>${badge(a.status)}</td><td>${esc(a.location || '–')}</td><td>${esc(a.jobType || '–')}</td><td>${fmtDT(a.updatedAt)}</td>
        <td><a class="btn secondary small" href="/application-form.html?id=${a.id}">Edit</a> <button class="secondary small" data-arch="${a.id}" data-to="${!a.archived}">${a.archived ? 'Restore' : 'Archive'}</button> <button class="danger small" data-del="${a.id}">Delete</button></td></tr>`).join('')}</tbody></table>`
        : empty('No applications found', 'Try different filters or add your first application.');
      $('#pager').innerHTML = r.totalPages > 1 ? `<button class="secondary small" data-p="${r.page - 1}" ${r.page === 0 ? 'disabled' : ''}>Previous</button><span>Page ${r.page + 1} of ${r.totalPages}</span><button class="secondary small" data-p="${r.page + 1}" ${r.page + 1 >= r.totalPages ? 'disabled' : ''}>Next</button>` : '';
    } catch (e) { fail(e); }
  }
  const reload = () => { st.page = 0; load(); };
  $('#q').oninput = () => { clearTimeout(timer); timer = setTimeout(reload, 300); };
  ['status', 'from', 'to', 'arch'].forEach(id => $('#' + id).onchange = reload);
  root.addEventListener('click', async e => {
    const th = e.target.closest('th[data-sort]'), p = e.target.closest('[data-p]'), d = e.target.closest('[data-del]'), a = e.target.closest('[data-arch]');
    if (th) { st.dir = st.sort === th.dataset.sort && st.dir === 'asc' ? 'desc' : 'asc'; st.sort = th.dataset.sort; load(); }
    if (p) { st.page = +p.dataset.p; load(); }
    if (a) { try { await API.patch('/api/applications/' + a.dataset.arch, { archived: a.dataset.to === 'true' }); toast('Updated', 'ok'); load(); } catch (x) { fail(x); } }
    if (d && await confirmDialog('Permanently delete this application with its interviews, timeline and calendar entries? This cannot be undone.', { okText: 'Delete' })) {
      try { await API.del('/api/applications/' + d.dataset.del); toast('Application deleted', 'ok'); load(); } catch (x) { fail(x); }
    }
  });
  root.addEventListener('keydown', e => { const th = e.target.closest('th[data-sort]'); if (th && e.key === 'Enter') th.click(); });
  load();
});
