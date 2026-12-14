'use strict';
const msg = (t, k = 'err') => { const m = $('#msg'); if (m) m.innerHTML = t ? `<div class="alert ${k}" role="alert">${esc(t)}</div>` : ''; };
const page = document.body.dataset.page;
const form = n => document.getElementById(n);

if (page === 'login') {
  form('login').addEventListener('submit', async e => {
    e.preventDefault(); msg('');
    const b = e.submitter; await busy(b, async () => {
      try {
        const r = await API.post('/api/auth/login', formJson(e.target), { noRedirect: true });
        if (r.mfaRequired) { form('login').classList.add('hidden'); form('mfa').classList.remove('hidden'); form('code').focus(); } else location.href = '/dashboard.html';
      } catch (err) {
        if (err.data && err.data.needsVerification) location.href = '/verify.html?email=' + encodeURIComponent(form('email').value);
        else msg(err.message);
      }
    });
  });
  form('mfa').addEventListener('submit', async e => {
    e.preventDefault(); msg('');
    await busy(e.submitter, async () => { try { await API.post('/api/auth/mfa/verify', { code: form('code').value }, { noRedirect: true }); location.href = '/dashboard.html'; } catch (err) { msg(err.message); } });
  });
  if (qparam('registered')) msg('Account created. You can sign in now.', 'ok');
  if (qparam('reset')) msg('Password updated. Please sign in.', 'ok');
}
if (page === 'register') {
  form('register').addEventListener('submit', async e => {
    e.preventDefault(); msg('');
    const d = formJson(e.target);
    if (d.password !== d.confirmPassword) return msg('Passwords do not match');
    await busy(e.submitter, async () => {
      try {
        const r = await API.post('/api/auth/register', d, { noRedirect: true });
        location.href = r.verified ? '/login.html?registered=1' : '/verify.html?email=' + encodeURIComponent(d.email);
      } catch (err) { msg(err.fields ? Object.values(err.fields).join(' ') : err.message); }
    });
  });
}
if (page === 'verify') {
  const email = qparam('email') || ''; form('who').textContent = email;
  form('verify').addEventListener('submit', async e => {
    e.preventDefault(); msg('');
    await busy(e.submitter, async () => { try { await API.post('/api/auth/verify-email', { email, code: form('code').value.trim() }, { noRedirect: true }); location.href = '/onboarding.html'; } catch (err) { msg(err.message); } });
  });
  const rs = form('resend'); let t = 0;
  const tick = () => { if (t > 0) { rs.disabled = true; rs.textContent = `Resend in ${t--}s`; setTimeout(tick, 1000); } else { rs.disabled = false; rs.textContent = 'Resend code'; } };
  rs.addEventListener('click', async () => { try { await API.post('/api/auth/resend-otp', { email }, { noRedirect: true }); msg('A new code was sent if the account is awaiting verification.', 'ok'); t = 60; tick(); } catch (err) { msg(err.message); } });
}
if (page === 'forgot') {
  form('forgot').addEventListener('submit', async e => {
    e.preventDefault();
    await busy(e.submitter, async () => { try { await API.post('/api/auth/forgot-password', formJson(e.target), { noRedirect: true }); msg('If an account exists for that email, a reset link has been sent.', 'ok'); } catch (err) { msg(err.message); } });
  });
}
if (page === 'reset') {
  const token = qparam('token');
  if (!token) msg('This reset link is invalid.');
  form('reset').addEventListener('submit', async e => {
    e.preventDefault(); msg('');
    await busy(e.submitter, async () => { try { await API.post('/api/auth/reset-password', { token, ...formJson(e.target) }, { noRedirect: true }); location.href = '/login.html?reset=1'; } catch (err) { msg(err.message); } });
  });
}
