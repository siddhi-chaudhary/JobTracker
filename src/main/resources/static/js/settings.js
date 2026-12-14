'use strict';
Shell.ready(async (me, root) => {
  const SECTIONS = [['account', 'Account', '👤'], ['preferences', 'Preferences', '🎛'], ['security', 'Privacy & Security', '🔒'], ['integrations', 'Integrations', '🔌']];
  let section = SECTIONS.some(s => s[0] === qparam('section')) ? qparam('section') : 'account', data;
  root.innerHTML = `<div class="pagehead"><div><p class="muted" style="margin:0">Welcome, ${esc(me.fullName)}</p><h1>Settings</h1></div></div>
    <div class="settings"><nav class="snav" aria-label="Settings">${SECTIONS.map(s => `<button data-s="${s[0]}"><span aria-hidden="true">${s[2]}</span> ${s[1]}</button>`).join('')}<button class="logout" id="lo">⎋ Log out</button></nav><section id="panel" class="card" aria-live="polite"></section></div>`;
  /* Keeps browsers from auto-filling sensitive fields: they start read-only (browsers skip those) and are cleared
     unless the user has typed. The user fills them manually whenever needed. */
  const noFill = scope => $$('[data-nofill]', scope).forEach(el => {
    let touched = false;
    el.readOnly = document.activeElement !== el;
    const unlock = () => { el.readOnly = false; };
    el.addEventListener('focus', unlock); el.addEventListener('mousedown', unlock);
    el.addEventListener('input', () => { touched = true; });
    [100, 400, 1000, 2000].forEach(ms => setTimeout(() => { if (!touched) el.value = ''; }, ms));
  });
  const alertBox = (id, t, k = 'err') => { const e = $('#' + id); if (e) e.innerHTML = t ? `<div class="alert ${k}" role="alert">${esc(t)}</div>` : ''; };
  const recoveryHtml = codes => `<div class="alert warn">Save these recovery codes now. Each works once and they will not be shown again.</div><div class="codes">${codes.map(c => `<div>${esc(c)}</div>`).join('')}</div>`;
  const reauthForm = (id, label, danger) => `<form id="${id}" autocomplete="off"><label for="${id}p">Current password</label><input type="password" id="${id}p" name="jt-reauth-pw" required autocomplete="new-password" data-nofill><label for="${id}c">Authenticator or recovery code</label><input id="${id}c" autocomplete="one-time-code" placeholder="Required when two-factor is on"><div id="${id}e"></div><button class="mt ${danger ? 'danger' : ''}" type="submit">${label}</button></form>`;

  const views = {
    account() {
      const a = data.account;
      return `<h2>Account</h2><div class="grid g2"><p><span class="muted small">Full name</span><br><b>${esc(a.fullName)}</b></p><p><span class="muted small">Registered email</span><br><b>${esc(a.email)}</b></p>
        <p><span class="muted small">Member since</span><br><b>${fmtD(a.createdAt)}</b></p><p><span class="muted small">Account status</span><br>${badge(a.status === 'ACTIVE' ? 'CONNECTED' : a.status, a.status === 'ACTIVE' ? 'Active' : pretty(a.status))}</p></div>
        <h3 class="mt">Profile information</h3><form id="pf"><div class="grid g2"><div><label for="fullName">Full name</label><input id="fullName" name="fullName" value="${esc(a.fullName)}" required></div><div><label for="phone">Phone</label><input id="phone" name="phone" value="${esc(a.phone || '')}"></div>
        <div><label for="headline">Headline</label><input id="headline" name="headline" value="${esc(a.headline || '')}" placeholder="Java developer, 2 yrs"></div><div><label for="location">Location</label><input id="location" name="location" value="${esc(a.location || '')}"></div></div><div id="pfe"></div><button class="mt" type="submit">Save profile</button></form>
        <h3 class="mt">Change email</h3><p class="muted small">We send a code to the new address; it replaces your login email only after verification.</p>
        <form id="ef" autocomplete="off"><div class="grid g2"><div><label for="newEmail">New email</label><input type="email" id="newEmail" name="jt-new-email" autocomplete="off" data-nofill required></div><div><label for="epw">Current password</label><input type="password" id="epw" name="jt-confirm-pw" autocomplete="new-password" data-nofill required></div></div><div id="efe"></div><button class="mt secondary" type="submit">Send verification code</button></form>
        <form id="ec" class="hidden"><label for="ecode">Verification code</label><input id="ecode" inputmode="numeric" maxlength="6" required><div id="ece"></div><button class="mt" type="submit">Confirm new email</button></form>`;
    },
    preferences() {
      const p = data.preferences;
      return `<h2>Preferences</h2><form id="prf"><label for="timezone">Timezone <span class="muted small">(used for interviews, calendar and reminders)</span></label><input id="timezone" name="timezone" list="tzl" value="${esc(p.timezone)}"><datalist id="tzl">${(Intl.supportedValuesOf ? Intl.supportedValuesOf('timeZone') : []).map(z => `<option value="${esc(z)}">`).join('')}</datalist>
        <label for="preferredRoles">Preferred job roles</label><input id="preferredRoles" name="preferredRoles" value="${esc(p.preferredRoles || '')}"><label for="preferredLocations">Preferred job locations</label><input id="preferredLocations" name="preferredLocations" value="${esc(p.preferredLocations || '')}">
        <label for="preferredJobTypes">Preferred job types</label><input id="preferredJobTypes" name="preferredJobTypes" value="${esc(p.preferredJobTypes || '')}">
        <label for="experienceLevel">Experience level</label><select id="experienceLevel" name="experienceLevel"><option value="">–</option>${['Student / Intern', 'Entry level', 'Mid level', 'Senior', 'Lead / Manager'].map(x => `<option ${p.experienceLevel === x ? 'selected' : ''}>${x}</option>`).join('')}</select>
        <label for="defaultRangeDays">Dashboard default range (days, 0 = all time)</label><input type="number" min="0" max="3650" id="defaultRangeDays" name="defaultRangeDays" value="${p.defaultRangeDays}">
        <h3 class="mt">Notifications</h3><label class="check"><input type="checkbox" name="notifyInterviewReminders" ${p.notifyInterviewReminders ? 'checked' : ''}> Email me ~24 hours before a scheduled interview</label>
        <label class="check"><input type="checkbox" name="notifyEmailDetections" ${p.notifyEmailDetections ? 'checked' : ''}> Highlight new email detections that need review</label><div id="prfe"></div><button class="mt" type="submit">Save preferences</button></form>`;
    },
    security() {
      const on = data.security.mfaEnabled;
      return `<h2>Privacy &amp; Security</h2><h3>Password management</h3><form id="pw" autocomplete="off"><div class="grid g3"><div><label for="cur">Current password</label><input type="password" id="cur" name="jt-cur-pw" required autocomplete="new-password" data-nofill></div>
        <div><label for="new1">New password</label><input type="password" id="new1" name="jt-new-pw" required autocomplete="new-password" data-nofill></div><div><label for="new2">Confirm new password</label><input type="password" id="new2" name="jt-new-pw2" required autocomplete="new-password" data-nofill></div></div><div id="pwe"></div><button class="mt" type="submit">Change password</button></form>
        <h3 class="mt">Two-factor authentication (authenticator app)</h3>
        <p>Status: ${on ? badge('CONNECTED', 'Enabled') : badge('DISCONNECTED', 'Disabled')} ${on ? `<span class="muted small">· ${data.security.recoveryCodesRemaining} recovery code(s) left</span>` : ''}</p>
        <div id="mfa">${on ? `<div class="row"><button class="secondary" id="regen">Regenerate recovery codes</button><button class="danger" id="dis">Disable two-factor</button></div><p class="muted small">Recovery codes are stored hashed, so existing codes cannot be displayed again. Regenerate to get a fresh set.</p>`
          : `<button id="setup">Enable two-factor authentication</button>`}</div>
        <h3 class="mt">Privacy management</h3><div class="row"><button class="secondary" id="exp">Export my data (JSON)</button><button class="danger" id="delacc">Delete account</button></div>
        <p class="muted small">Active sessions: this app uses one server-side session per browser; sessions end at logout or after 30 minutes of inactivity. A per-device session list is not available yet.</p>`;
    },
    integrations() { return `<h2>Integrations</h2><div id="gm">${spinner()}</div>`; }
  };

  async function render() {
    $$('.snav [data-s]').forEach(b => { b.classList.toggle('active', b.dataset.s === section); b.setAttribute('aria-current', b.dataset.s === section ? 'page' : 'false'); });
    data = await API.get('/api/settings');
    $('#panel').innerHTML = views[section]();
    noFill($('#panel'));
    wire[section] && wire[section]();
  }
  const wire = {
    account() {
      $('#pf').onsubmit = async e => { e.preventDefault(); try { await API.patch('/api/me', formJson(e.target)); toast('Profile saved', 'ok'); render(); } catch (x) { alertBox('pfe', x.message); } };
      $('#ef').onsubmit = async e => { e.preventDefault(); try { await API.post('/api/settings/email-change', { newEmail: $('#newEmail').value, password: $('#epw').value }); alertBox('efe', 'Code sent. Check the new inbox.', 'ok'); $('#ec').classList.remove('hidden'); } catch (x) { alertBox('efe', x.message); } };
      $('#ec').onsubmit = async e => { e.preventDefault(); try { await API.post('/api/settings/email-change/confirm', { code: $('#ecode').value }); toast('Email updated', 'ok'); setTimeout(() => location.reload(), 600); } catch (x) { alertBox('ece', x.message); } };
    },
    preferences() {
      $('#prf').onsubmit = async e => { e.preventDefault(); const d = formJson(e.target); d.defaultRangeDays = +d.defaultRangeDays || 0; try { await API.patch('/api/settings/preferences', d); setTZ(d.timezone); toast('Preferences saved', 'ok'); } catch (x) { alertBox('prfe', x.message); } };
    },
    security() {
      $('#pw').onsubmit = async e => { e.preventDefault(); try { await API.post('/api/settings/change-password', { currentPassword: $('#cur').value, newPassword: $('#new1').value, confirmPassword: $('#new2').value }); e.target.reset(); alertBox('pwe', 'Password changed.', 'ok'); } catch (x) { alertBox('pwe', x.message); } };
      const setup = $('#setup'); if (setup) setup.onclick = async () => {
        try {
          const r = await API.post('/api/settings/mfa/setup');
          $('#mfa').innerHTML = `<ol><li>Scan this QR code with Google Authenticator, Microsoft Authenticator or a compatible app.</li></ol><img class="qr" alt="Authenticator QR code" src="${esc(r.qrCode)}"><p class="small">Can't scan? Enter this key manually: <code>${esc(r.secret)}</code></p>
            <form id="en"><label for="ecode2">Enter the 6-digit code to finish</label><input id="ecode2" inputmode="numeric" maxlength="6" required autocomplete="one-time-code"><div id="ene"></div><button class="mt" type="submit">Verify &amp; enable</button></form>`;
          $('#en').onsubmit = async e => { e.preventDefault(); try { const k = await API.post('/api/settings/mfa/enable', { code: $('#ecode2').value }); $('#mfa').innerHTML = `<div class="alert ok">Two-factor authentication is on.</div>${recoveryHtml(k.recoveryCodes)}<button class="mt secondary" id="done">Done</button>`; $('#done').onclick = render; } catch (x) { alertBox('ene', x.message); } };
        } catch (x) { fail(x); }
      };
      const reauth = (title, label, url, danger, after) => { const m = modal(title, reauthForm('rf', label, danger)); noFill(m.el); $('#rf', m.el).onsubmit = async e => { e.preventDefault();
        try { const r = await API.post(url, { password: $('#rfp').value, code: $('#rfc').value }); after(r, m); } catch (x) { alertBox('rfe', x.message); } }; };
      const dis = $('#dis'); if (dis) dis.onclick = () => reauth('Disable two-factor', 'Disable two-factor', '/api/settings/mfa/disable', true, (r, m) => { m.close(); toast('Two-factor disabled', 'ok'); render(); });
      const regen = $('#regen'); if (regen) regen.onclick = () => reauth('Regenerate recovery codes', 'Generate new codes', '/api/settings/mfa/recovery-codes', false, (r, m) => { $('.mbody', m.el).innerHTML = recoveryHtml(r.recoveryCodes) + '<button class="mt" data-close>Close</button>'; });
      $('#exp').onclick = async e => busy(e.target, async () => { try { const j = await API.post('/api/settings/export'); const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([JSON.stringify(j, null, 2)], { type: 'application/json' })); a.download = 'jobtracker-export.json'; a.click(); URL.revokeObjectURL(a.href); } catch (x) { fail(x); } });
      $('#delacc').onclick = () => {
        const m = modal('Delete account', `<div class="alert err"><b>This is permanent.</b> It deletes your profile, all applications, interviews, timeline, calendar entries and reminders, imported emails and detections, Gmail connection (access is revoked at Google), and security settings. Export your data first if you want a copy.</div>
          <form id="df" autocomplete="off"><label for="dp">Password</label><input type="password" id="dp" name="jt-del-pw" required autocomplete="new-password" data-nofill><label for="dc">Authenticator or recovery code (if two-factor is on)</label><input id="dc"><label for="dt">Type DELETE to confirm</label><input id="dt" required autocomplete="off"><div id="dfe"></div><button class="danger mt" type="submit">Permanently delete my account</button></form>`);
        noFill(m.el);
        $('#df', m.el).onsubmit = async e => { e.preventDefault(); try { await API.del('/api/settings/account', { password: $('#dp').value, code: $('#dc').value, confirm: $('#dt').value }); location.href = '/index.html'; } catch (x) { alertBox('dfe', x.message); } };
      };
    },
    async integrations() {
      const box = $('#gm');
      try {
        const g = await API.get('/api/integrations/google/status');
        const flash = qparam('gmail'); const fm = { connected: ['Gmail connected. Initial sync is running in the background.', 'ok'], denied: ['Gmail access was not granted.', 'warn'], error: ['Could not complete the Gmail connection. Please try again.', 'err'] }[flash];
        box.innerHTML = `${fm ? `<div class="alert ${fm[1]}">${fm[0]}</div>` : ''}<div class="card" style="box-shadow:none;border:1px solid var(--line)"><div class="row between"><div class="row"><svg width="40" height="40" viewBox="0 0 48 48" aria-hidden="true"><path fill="#ea4335" d="M6 12v24h8V22l10 8 10-8v14h8V12l-6-2-12 9-12-9z"/><path fill="#c5221f" d="M6 12l18 14L42 12l-4-4-14 10L10 8z" opacity=".35"/></svg><div><h3 style="margin:0">Gmail</h3><span class="muted small">Detect application, interview, rejection and offer emails.</span></div></div>${badge(g.status, g.connected ? 'Connected' : g.needsReconnect ? 'Reconnect needed' : 'Not connected')}</div>
          <p class="small muted mt">Access is <b>read-only</b> (gmail.readonly). JobTracker never sends, modifies or deletes email. Only job-related messages are stored (short excerpt); everything stays optional – manual tracking works without Gmail.</p>
          ${g.connected ? `<p>Connected account: <b>${esc(g.googleEmail)}</b><br>Last synchronization: <b>${fmtDT(g.lastSyncAt)}</b> ${g.lastSyncMessage ? '· ' + esc(g.lastSyncMessage) : ''}</p>` : ''}
          ${!g.configured ? '<div class="alert warn">Google OAuth is not configured on this server yet (see SETUP_GUIDE.md).</div>' : ''}
          <div class="row">${g.connected ? '<button class="secondary" id="sync">Sync now</button><button class="danger" id="disc">Disconnect Gmail</button>' : `<button id="conn" ${g.configured ? '' : 'disabled'}>${g.needsReconnect ? 'Reconnect Gmail' : 'Connect Gmail'}</button>`}<button class="secondary" id="deldata">Delete imported email data</button></div>
          ${g.history.length ? `<h3 class="mt">Sync history</h3><div class="tablewrap"><table><thead><tr><th>Started</th><th>Result</th><th>Checked</th><th>New detections</th></tr></thead><tbody>${g.history.map(h => `<tr><td>${fmtDT(h.startedAt)}</td><td>${badge(h.status === 'OK' ? 'CONNECTED' : 'REJECTED', h.status)}</td><td>${h.fetched}</td><td>${h.newDetections}</td></tr>`).join('')}</tbody></table></div>` : ''}</div>`;
        const conn = $('#conn'); if (conn) conn.onclick = () => {
          const m = modal('Connect Gmail', `<p>JobTracker will ask Google for <b>read-only</b> access to your Gmail so it can find job-related emails.</p><ul><li>It can read messages; it cannot send, change or delete anything.</li><li>Only emails that look job-related are stored (subject, sender, short excerpt).</li><li>Email text is sent to the configured AI provider (${esc(g.aiProvider)}) for classification, with long numbers and other email addresses masked.</li><li>You can disconnect at any time; Google access is then revoked.</li></ul><div class="row mt" style="justify-content:flex-end"><button class="secondary" data-close>Cancel</button><button id="go">Continue to Google</button></div>`);
          $('#go', m.el).onclick = async () => { try { const r = await API.get('/api/integrations/google/connect'); location.href = r.url; } catch (x) { fail(x); } };
        };
        const sync = $('#sync'); if (sync) sync.onclick = e => busy(e.target, async () => { try { const r = await API.post('/api/integrations/google/sync'); toast(`Sync finished: ${r.newDetections} new detection(s)`, 'ok'); wire.integrations(); } catch (x) { fail(x); } });
        const disc = $('#disc'); if (disc) disc.onclick = async () => { if (await confirmDialog('Disconnect Gmail? Synchronization stops immediately and Google access is revoked. Your applications, interviews and reminders are not affected.', { okText: 'Disconnect' })) {
          try { const r = await API.del('/api/integrations/google'); toast(r.revoked ? 'Gmail disconnected and access revoked at Google' : 'Gmail disconnected. Revocation at Google could not be confirmed – you can remove JobTracker in your Google Account permissions.', r.revoked ? 'ok' : ''); wire.integrations(); } catch (x) { fail(x); } } };
        $('#deldata').onclick = async () => { if (await confirmDialog('Delete all imported email data (stored email excerpts and AI detections)? Applications and interviews you already saved are kept.', { okText: 'Delete imported data' })) { try { await API.del('/api/integrations/google/imported-data'); toast('Imported email data deleted', 'ok'); } catch (x) { fail(x); } } };
      } catch (x) { box.innerHTML = empty('Could not load integration status'); fail(x); }
    }
  };
  root.addEventListener('click', e => { const b = e.target.closest('.snav [data-s]'); if (b) { section = b.dataset.s; history.replaceState(null, '', '?section=' + section); render(); } });
  $('#lo').onclick = Shell.logout;
  render();
});