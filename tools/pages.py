#!/usr/bin/env python3
"""Generates the static HTML pages (shared <head>, scripts, security-friendly: no inline JS)."""
import os
OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'src/main/resources/static')
def page(fname, title, body, scripts, data='', public=False, extra_head=''):
    s = ''.join(f'<script src="{x}"></script>\n' for x in scripts)
    attrs = f'data-page="{data}"' + (' data-public="1"' if public else '')
    html = f'''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>{title} · JobTracker</title><link rel="stylesheet" href="/css/style.css">{extra_head}</head>
<body {attrs}>
{body}
<script src="/js/api.js"></script>
{s}</body></html>
'''
    open(os.path.join(OUT, fname), 'w').write(html)

def auth(fname, title, form, data):
    page(fname, title, f'<div class="authwrap"><main class="authcard"><div class="brand" style="color:#0f2547;padding:0 0 1rem">Job<span>Tracker</span></div>{form}</main></div>', ['/js/auth.js'], data, True)

auth('login.html', 'Sign in', '''<h1>Welcome back</h1><p class="muted">Sign in to your job search workspace.</p>
<div id="msg"></div>
<form id="login" novalidate><label for="email">Email</label><input id="email" name="email" type="email" autocomplete="email" required>
<label for="password">Password</label><input id="password" name="password" type="password" autocomplete="current-password" required>
<div class="row between mt"><button type="submit">Sign in</button><a href="/forgot.html">Forgot password?</a></div></form>
<form id="mfa" class="hidden" novalidate><div class="alert info">Enter the 6-digit code from your authenticator app, or a recovery code.</div>
<label for="code">Authentication code</label><input id="code" name="code" autocomplete="one-time-code" required><button class="mt" type="submit">Verify</button></form>
<p class="muted small mt">No account? <a href="/register.html">Create one</a></p>''', 'login')
auth('register.html', 'Create account', '''<h1>Create your account</h1><p class="muted">Track every application in one place.</p><div id="msg"></div>
<form id="register" novalidate><label for="fullName">Full name</label><input id="fullName" name="fullName" autocomplete="name" required maxlength="120">
<label for="email">Email</label><input id="email" name="email" type="email" autocomplete="email" required>
<label for="password">Password</label><input id="password" name="password" type="password" autocomplete="new-password" required minlength="10"><div class="muted small">At least 10 characters with a letter and a number.</div>
<label for="confirmPassword">Confirm password</label><input id="confirmPassword" name="confirmPassword" type="password" autocomplete="new-password" required>
<button class="mt" type="submit">Create account</button></form><p class="muted small mt">Already registered? <a href="/login.html">Sign in</a></p>''', 'register')
auth('verify.html', 'Verify email', '''<h1>Verify your email</h1><p class="muted">We sent a 6-digit code to <b id="who"></b>. It expires in 5 minutes.</p><div id="msg"></div>
<form id="verify" novalidate><label for="code">Verification code</label><input id="code" name="code" inputmode="numeric" maxlength="6" autocomplete="one-time-code" required>
<div class="row between mt"><button type="submit">Verify</button><button type="button" class="secondary" id="resend">Resend code</button></div></form>''', 'verify')
auth('forgot.html', 'Forgot password', '''<h1>Reset your password</h1><p class="muted">Enter your email and we will send a reset link if an account exists.</p><div id="msg"></div>
<form id="forgot" novalidate><label for="email">Email</label><input id="email" name="email" type="email" required><button class="mt" type="submit">Send reset link</button></form>
<p class="small mt"><a href="/login.html">Back to sign in</a></p>''', 'forgot')
auth('reset.html', 'Choose new password', '''<h1>Choose a new password</h1><div id="msg"></div>
<form id="reset" novalidate><label for="newPassword">New password</label><input id="newPassword" name="newPassword" type="password" autocomplete="new-password" required>
<label for="confirmPassword">Confirm password</label><input id="confirmPassword" name="confirmPassword" type="password" autocomplete="new-password" required><button class="mt" type="submit">Reset password</button></form>''', 'reset')

page('index.html', 'Track every job application', '''<header class="hero"><div class="topbar"><b style="font-size:1.3rem">Job<span style="color:#60a5fa">Tracker</span></b><span><a class="btn secondary small" href="/login.html">Sign in</a></span></div>
<h1>Your whole job search, in one place</h1><p>Track applications, interviews and offers. Optionally connect Gmail (read-only) and let AI spot interview invitations and rejections for you to review.</p>
<a class="btn" href="/register.html">Get started free</a></header>
<section class="features"><div class="grid g3">
<div class="card"><h3>Everything connected</h3><p class="muted">Applications, interviews, calendar, dashboard and analytics all share one source of truth.</p></div>
<div class="card"><h3>You stay in control</h3><p class="muted">AI only suggests. Nothing changes until you review and confirm each detection.</p></div>
<div class="card"><h3>Private by design</h3><p class="muted">Read-only Gmail access, encrypted tokens, optional two-factor authentication, export and delete anytime.</p></div></div></section>''', [], 'landing', True)

app = [('dashboard', 'Dashboard', ['/js/charts.js']), ('applications', 'My Applications', []), ('application-form', 'Application', []), ('application-detail', 'Application details', []),
       ('interviews', 'Interviews', []), ('calendar', 'Calendar', []), ('emails', 'Email Activity', []), ('analytics', 'Analytics', ['/js/charts.js']),
       ('settings', 'Settings', []), ('onboarding', 'Welcome', [])]
pagekey = {'application-form': 'add', 'application-detail': 'applications'}
for f, t, extra in app:
    sc = ['https://cdnjs.cloudflare.com/ajax/libs/Chart.js/4.4.1/chart.umd.min.js'] if f in ('dashboard', 'analytics') else []
    page(f + '.html', t, '', sc + ['/js/shell.js'] + extra + [f'/js/{f}.js'], pagekey.get(f, f))
print('pages generated')
