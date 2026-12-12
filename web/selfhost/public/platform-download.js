'use strict';

(() => {
  const button = document.getElementById('primary-download');
  const requirements = document.getElementById('download-requirements');
  const agent = navigator.userAgent;
  const platform = navigator.userAgentData?.platform || navigator.platform || '';

  // iPadOS can report a Mac user agent when requesting desktop sites.
  const iPad = /iPad/i.test(agent) ||
    ((/^Mac/i.test(platform) || /Macintosh/i.test(agent)) && navigator.maxTouchPoints > 1);

  function show(label, href, note) {
    button.firstElementChild.textContent = label;
    button.setAttribute('href', href);
    requirements.textContent = note;
    requirements.parentElement.hidden = false;
  }

  if (iPad || /iPhone|iPod/i.test(agent) || /^iOS$/i.test(platform)) {
    const href = document.getElementById('ios-ipa').getAttribute('href');
    show(iPad ? 'Download for iPad' : 'Download for iPhone', href, 'iOS and iPadOS 16+ · Signing required');
  } else if (/Android TV|Google TV|\bAFT[A-Z0-9]+\b/i.test(agent) || /Android.*Smart-TV/i.test(agent)) {
    show('Get the Android TV app', document.getElementById('tv-download').getAttribute('href'), 'Android TV');
  } else if (/Android/i.test(agent + ' ' + platform)) {
    show('Download for Android', document.getElementById('android-apk').getAttribute('href'), 'Android 8.0+');
  } else if (!/CrOS|Chrome OS|Chromium OS/i.test(agent + ' ' + platform) && /Linux/i.test(platform + ' ' + agent)) {
    show('Download for Linux', '#linux', 'Linux desktop');
  }
})();
