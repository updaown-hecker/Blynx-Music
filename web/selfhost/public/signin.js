const params = new URLSearchParams(location.search);
const rawReturn = params.get('return_to') || '';
const returnTo = rawReturn.startsWith('/') && !rawReturn.startsWith('//') && !/[\r\n\\]/.test(rawReturn)
  ? rawReturn
  : '/backup/';

const authPanel = document.querySelector('#auth-panel');
const signedInPanel = document.querySelector('#signed-in-panel');
const signedInLabel = document.querySelector('#signed-in-label');
const continueLink = document.querySelector('#continue-link');
const googleSignIn = document.querySelector('#google-signin');
const signOutBtn = document.querySelector('#sign-out');
const setupHint = document.querySelector('#setup-hint');
const message = document.querySelector('#message');

continueLink.href = returnTo;
googleSignIn.href = '/api/auth/google/start?return_to=' + encodeURIComponent(returnTo);

const errors = {
  not_configured: 'Google sign-in is not configured on this server yet.',
  cancelled: 'Google sign-in was cancelled.',
  invalid_state: 'Sign-in could not be verified. Please try again.',
  expired: 'Your sign-in link expired. Please try again.',
  google_failed: 'Could not sign in with Google. Please try again.',
};
const errCode = params.get('error');
if (errCode && errors[errCode]) {
  message.textContent = errors[errCode];
}

signOutBtn.addEventListener('click', async () => {
  signOutBtn.disabled = true;
  try {
    await fetch('/api/auth/logout', { method: 'POST' });
    signedInPanel.hidden = true;
    authPanel.hidden = false;
  } finally {
    signOutBtn.disabled = false;
  }
});

fetch('/api/auth/me', { cache: 'no-store' })
  .then(res => (res.ok ? res.json() : null))
  .then(data => {
    if (!data) return;
    if (data.signedIn) {
      signedInLabel.textContent = `Signed in as ${data.email}.`;
      authPanel.hidden = true;
      signedInPanel.hidden = false;
      return;
    }
    if (data.googleConfigured === false) {
      setupHint.hidden = false;
      googleSignIn.hidden = true;
    }
  })
  .catch(() => {});
