'use strict';

(async () => {
  const packageName = 'vip.blynx.music';
  if (!/Android/i.test(navigator.userAgent)) return;
  const dismissed = 'blynx-open-app-dismissed';
  function savedDismissal() {
    try { return sessionStorage.getItem(dismissed) === 'true'; } catch { return false; }
  }
  if (savedDismissal()) return;

  let detected = false;
  if (typeof navigator.getInstalledRelatedApps === 'function') {
    try {
      const apps = await navigator.getInstalledRelatedApps();
      detected = apps.some(app => app.platform === 'play' && app.id === packageName);
    } catch {
      // The manual choice remains available when the browser can't confirm installation.
    }
  }
  const prompt = document.createElement('aside');
  prompt.className = 'blynx-open-app';
  prompt.setAttribute('aria-label', 'Open Blynx Music for Android');

  const label = document.createElement('span');
  label.textContent = detected ? 'Continue in Blynx Music?' : 'Already have Blynx Music?';
  const open = document.createElement('a');
  open.textContent = 'Open app';
  const fallback = encodeURIComponent(location.href);
  const target = detected ? 'open/' : 'together/';
  open.href = 'intent://' + target + '#Intent;scheme=blynxmusic;package=' + packageName +
    ';S.browser_fallback_url=' + fallback + ';end';

  const stay = document.createElement('button');
  stay.type = 'button';
  stay.textContent = 'Stay on web';
  stay.addEventListener('click', () => {
    try { sessionStorage.setItem(dismissed, 'true'); } catch {}
    prompt.remove();
  });
  prompt.append(label, open, stay);
  document.body.append(prompt);
})();
