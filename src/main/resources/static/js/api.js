'use strict';
/* Shared helpers: CSRF-aware fetch wrapper, escaping, formatting, toasts, modals. No tokens are ever stored in JS. */
const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const cookie = n => (document.cookie.split('; ').find(c => c.startsWith(n + '=')) || '').split('=')[1] || '';

const API = {
  async req(method, url, body, opts = {}) {
    const headers = { 'Accept': 'application/json' };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (method !== 'GET') headers['X-XSRF-TOKEN'] = decodeURIComponent(cookie('XSRF-TOKEN'));
    const res = await fetch(url, { method, headers, credentials: 'same-origin', body: body === undefined ? undefined : JSON.stringify(body) });
    if (res.status === 401 && !opts.noRedirect && !document.body.dataset.public) { location.href = '/login.html'; throw new Error('Not signed in'); }
    let data = null; const text = await res.text();
    try { data = text ? JSON.parse(text) : null; } catch (e) { data = null; }
    if (!res.ok) { const err = new Error((data && data.error) || 'Request failed (' + res.status + ')'); err.status = res.status; err.data = data && data.data; err.fields = data && data.fields; throw err; }
    return data;
  },
  get: (u, o) => API.req('GET', u, undefined, o), post: (u, b, o) => API.req('POST', u, b ?? {}, o),
  put: (u, b) => API.req('PUT', u, b), patch: (u, b) => API.req('PATCH', u, b), del: (u, b) => API.req('DELETE', u, b),
  qs: o => { const p = new URLSearchParams(); Object.entries(o).forEach(([k, v]) => { if (v !== '' && v != null) p.set(k, v); }); const s = p.toString(); return s ? '?' + s : ''; }
};

const STATUS_LABEL = { SAVED: 'Saved', APPLIED: 'Applied', ASSESSMENT: 'Assessment / Online Test', INTERVIEW: 'Interview', AWAITING_RESPONSE: 'Awaiting Response', REJECTED: 'Rejected', OFFER_RECEIVED: 'Offer Received', OFFER_ACCEPTED: 'Offer Accepted', OFFER_DECLINED: 'Offer Declined', WITHDRAWN: 'Withdrawn' };
const EVENT_LABEL = { APPLICATION_CONFIRMATION: 'Application confirmation', ASSESSMENT_INVITATION: 'Assessment invitation', INTERVIEW_INVITATION: 'Interview invitation', INTERVIEW_RESCHEDULE: 'Interview reschedule', INTERVIEW_CANCELLATION: 'Interview cancellation', INTERVIEW_RESULT: 'Interview result', REJECTION: 'Rejection', OFFER: 'Offer', OFFER_ACCEPTANCE: 'Offer acceptance', OFFER_DECLINE: 'Offer decline', ADDITIONAL_INFO_REQUEST: 'Additional info request', OTHER_JOB_RELATED: 'Other job-related', NOT_JOB_RELATED: 'Not job-related' };
const pretty = s => s ? String(s).replace(/_/g, ' ').toLowerCase().replace(/^\w|\s\w/g, c => c.toUpperCase()) : '';
const badge = (s, label) => `<span class="badge b-${esc(s)}">${esc(label || STATUS_LABEL[s] || EVENT_LABEL[s] || pretty(s))}</span>`;
let TZ = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
const setTZ = tz => { if (tz) TZ = tz; };
const fmtDT = (iso, tz) => iso ? new Date(iso).toLocaleString('en-GB', { timeZone: tz || TZ, dateStyle: 'medium', timeStyle: 'short' }) : '–';
const fmtD = d => d ? new Date(d + (String(d).length === 10 ? 'T00:00:00' : '')).toLocaleDateString('en-GB', { dateStyle: 'medium' }) : '–';
const ymd = (iso, tz) => new Date(iso).toLocaleDateString('en-CA', { timeZone: tz || TZ });
const link = u => /^https?:\/\//i.test(u || '') ? `<a href="${esc(u)}" target="_blank" rel="noopener noreferrer">${esc(u.length > 50 ? u.slice(0, 47) + '…' : u)}</a>` : esc(u || '–');

function toast(msg, kind = '') {
  let c = $('#toasts'); if (!c) { c = document.createElement('div'); c.id = '#toasts'.slice(1); c.setAttribute('role', 'status'); c.setAttribute('aria-live', 'polite'); document.body.appendChild(c); }
  const t = document.createElement('div'); t.className = 'toast ' + kind; t.textContent = msg; c.appendChild(t); setTimeout(() => t.remove(), 4500);
}
const fail = e => { console.warn(e); toast(e.message || 'Something went wrong', 'err'); };

function modal(title, html, { wide = false } = {}) {
  const b = document.createElement('div'); b.className = 'backdrop';
  b.innerHTML = `<div class="modal ${wide ? 'wide' : ''}" role="dialog" aria-modal="true" aria-label="${esc(title)}"><div class="row between"><h2>${esc(title)}</h2><button class="secondary small" data-close aria-label="Close">✕</button></div><div class="mbody">${html}</div></div>`;
  const close = () => { b.remove(); document.removeEventListener('keydown', onKey); };
  const onKey = e => { if (e.key === 'Escape') close(); };
  document.addEventListener('keydown', onKey);
  b.addEventListener('click', e => { if (e.target === b || e.target.closest('[data-close]')) close(); });
  document.body.appendChild(b); const f = $('input,select,textarea,button:not([data-close])', b); if (f) f.focus();
  return { el: b, body: $('.mbody', b), close };
}
function confirmDialog(message, { okText = 'Confirm', danger = true } = {}) {
  return new Promise(res => {
    const m = modal('Please confirm', `<p>${esc(message)}</p><div class="row right mt" style="justify-content:flex-end"><button class="secondary" data-no>Cancel</button><button class="${danger ? 'danger' : ''}" data-yes>${esc(okText)}</button></div>`);
    m.el.addEventListener('click', e => { if (e.target.closest('[data-yes]')) { m.close(); res(true); } else if (e.target.closest('[data-no],[data-close]') || e.target === m.el) res(false); });
  });
}
/** form -> JSON. Empty date/time/select values are omitted; empty text is sent as '' so it can clear a field. */
function formJson(form) {
  const o = {};
  $$('input,select,textarea', form).forEach(el => {
    if (!el.name) return;
    if (el.type === 'checkbox') { o[el.name] = el.checked; return; }
    if (el.value === '' && (['date', 'time', 'datetime-local'].includes(el.type) || el.tagName === 'SELECT')) return;
    o[el.name] = el.value;
  });
  return o;
}
const spinner = () => '<div class="spinner" role="status" aria-label="Loading"></div>';
const empty = (t, s) => `<div class="empty"><b>${esc(t)}</b>${esc(s || '')}</div>`;
async function busy(btn, fn) { btn.disabled = true; try { return await fn(); } finally { btn.disabled = false; } }
const qparam = n => new URLSearchParams(location.search).get(n);
