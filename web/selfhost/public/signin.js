const params = new URLSearchParams(location.search);
const rawReturn = params.get('return_to') || '';
const returnTo = rawReturn.startsWith('/') && !rawReturn.startsWith('//') && !/[\r\n\\]/.test(rawReturn)
  ? rawReturn
  : '/backup/';

const heading = document.querySelector('#auth-heading');
const authPanel = document.querySelector('#auth-panel');
const signedInPanel = document.querySelector('#signed-in-panel');
const signedInLabel = document.querySelector('#signed-in-label');
const continueLink = document.querySelector('#continue-link');
const signOutBtn = document.querySelector('#sign-out');
const tabSignin = document.querySelector('#tab-signin');
const tabSignup = document.querySelector('#tab-signup');
const signinForm = document.querySelector('#signin-form');
const signupForm = document.querySelector('#signup-form');
const message = document.querySelector('#message');

continueLink.href = returnTo;

function setMode(mode) {
  const isSignup = mode === 'signup';
  tabSignin.setAttribute('aria-selected', String(!isSignup));
  tabSignup.setAttribute('aria-selected', String(isSignup));
  signinForm.hidden = isSignup;
  signupForm.hidden = !isSignup;
  heading.textContent = isSignup ? 'Create a Blynx account' : 'Sign in to Blynx Music';
  message.textContent = '';
  message.classList.remove('ok');
}

tabSignin.addEventListener('click', () => setMode('signin'));
tabSignup.addEventListener('click', () => setMode('signup'));

for (const btn of document.querySelectorAll('.toggle-pw')) {
  btn.addEventListener('click', () => {
    const input = document.getElementById(btn.dataset.toggleFor);
    if (!input) return;
    const showing = input.type === 'text';
    input.type = showing ? 'password' : 'text';
    btn.textContent = showing ? 'Show' : 'Hide';
    btn.setAttribute('aria-label', showing ? 'Show password' : 'Hide password');
    btn.setAttribute('aria-pressed', String(!showing));
  });
}

async function submitAuth(form, endpoint) {
  const submitBtn = form.querySelector('button[type="submit"]');
  const email = form.elements.email.value.trim();
  const password = form.elements.password.value;
  submitBtn.disabled = true;
  message.textContent = '';
  message.classList.remove('ok');
  try {
    const res = await fetch(endpoint, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ email, password }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      message.textContent = data.error || 'Could not complete sign-in. Please try again.';
      return;
    }
    message.classList.add('ok');
    message.textContent = 'Signed in. Redirecting…';
    location.replace(returnTo);
  } catch {
    message.textContent = 'Network error. Please try again.';
  } finally {
    submitBtn.disabled = false;
  }
}

signinForm.addEventListener('submit', event => {
  event.preventDefault();
  void submitAuth(signinForm, '/api/auth/login');
});

signupForm.addEventListener('submit', event => {
  event.preventDefault();
  void submitAuth(signupForm, '/api/auth/signup');
});

signOutBtn.addEventListener('click', async () => {
  signOutBtn.disabled = true;
  try {
    await fetch('/api/auth/logout', { method: 'POST' });
    signedInPanel.hidden = true;
    authPanel.hidden = false;
    setMode('signin');
  } finally {
    signOutBtn.disabled = false;
  }
});

if (params.get('mode') === 'signup') setMode('signup');

fetch('/api/auth/me', { cache: 'no-store' })
  .then(res => (res.ok ? res.json() : null))
  .then(data => {
    if (data?.signedIn) {
      signedInLabel.textContent = `Signed in as ${data.email}.`;
      authPanel.hidden = true;
      signedInPanel.hidden = false;
    }
  })
  .catch(() => {});
