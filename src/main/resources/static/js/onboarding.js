'use strict';
Shell.ready(async (me, root) => {
  document.querySelector('.side')?.classList.add('hidden');
  root.innerHTML = `<div style="max-width:640px;margin:2rem auto"><h1>Welcome, ${esc(me.fullName.split(' ')[0])} 👋</h1><p class="muted">Tell us a little about your search. You can change all of this later in Settings → Preferences.</p>
    <form class="card" id="f"><label for="timezone">Your timezone</label><input id="timezone" name="timezone" list="tzl" value="${esc(Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC')}"><datalist id="tzl">${(Intl.supportedValuesOf ? Intl.supportedValuesOf('timeZone') : []).map(z => `<option value="${esc(z)}">`).join('')}</datalist>
    <label for="preferredRoles">Preferred job roles</label><input id="preferredRoles" name="preferredRoles" placeholder="Java Developer, Backend Engineer">
    <label for="preferredLocations">Preferred locations</label><input id="preferredLocations" name="preferredLocations" placeholder="Bengaluru, Remote">
    <label for="preferredJobTypes">Job types</label><input id="preferredJobTypes" name="preferredJobTypes" placeholder="Full-time, Internship">
    <label for="experienceLevel">Experience level</label><select id="experienceLevel" name="experienceLevel"><option value="">–</option><option>Student / Intern</option><option>Entry level</option><option>Mid level</option><option>Senior</option><option>Lead / Manager</option></select>
    <div id="ferr"></div><div class="row mt between"><button type="button" class="secondary" id="skip">Skip for now</button><button type="submit">Continue to dashboard</button></div></form></div>`;
  const save = async d => { try { await API.patch('/api/settings/preferences', { ...d, onboardingCompleted: true }); location.href = '/dashboard.html'; } catch (e) { $('#ferr').innerHTML = `<div class="alert err">${esc(e.message)}</div>`; } };
  $('#f').onsubmit = e => { e.preventDefault(); save(formJson(e.target)); };
  $('#skip').onclick = () => save({});
});
