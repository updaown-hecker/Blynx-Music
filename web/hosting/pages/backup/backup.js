const endpoint = '/api/android-backup';
const status = document.querySelector('#status');
const signIn = document.querySelector('#sign-in');
const connect = document.querySelector('#connect');
const files = document.querySelector('#files');
const syncRefresh = document.querySelector('#sync-refresh');
const download = document.querySelector('#download');
const upload = document.querySelector('#upload');
const deleteBtn = document.querySelector('#delete-backup');
const signOut = document.querySelector('#sign-out');
const input = document.querySelector('#export-file');
const viewer = document.querySelector('#viewer');
const statsEl = document.querySelector('#stats');
const playlistsSummary = document.querySelector('#playlists-summary');
const newPlaylistForm = document.querySelector('#new-playlist-form');
const newPlaylistName = document.querySelector('#new-playlist-name');
const playlistsList = document.querySelector('#playlists-list');
const likedSummary = document.querySelector('#liked-summary');
const likedList = document.querySelector('#liked-list');
const savedSummary = document.querySelector('#saved-summary');
const savedList = document.querySelector('#saved-list');
const historySummary = document.querySelector('#history-summary');
const historyList = document.querySelector('#history-list');
const rawJson = document.querySelector('#raw-json');

const tokenHash = location.hash.slice(1);
const linking = /^[a-f0-9]{64}$/.test(tokenHash);
let revision = 0;
let currentDoc = null;
let ready = false;
let saving = false;

function randomId() {
  if (globalThis.crypto?.randomUUID) return crypto.randomUUID();
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}

function miniBtn(label, onClick, danger = false) {
  const btn = el('button', danger ? 'mini-btn danger' : 'mini-btn', label);
  btn.type = 'button';
  btn.addEventListener('click', onClick);
  return btn;
}

function makeTrackItem(title, sub, meta, action) {
  const li = el('li', 'backup-item');
  const main = el('div', 'backup-item-main');
  main.append(el('div', 'backup-item-title', title || 'Untitled'));
  if (sub) main.append(el('div', 'backup-item-sub', sub));
  li.append(main);
  if (meta || action) {
    const right = el('div', 'backup-item-right');
    if (meta) right.append(el('span', 'backup-item-meta', meta));
    if (Array.isArray(action)) right.append(...action.filter(Boolean));
    else if (action) right.append(action);
    li.append(right);
  }
  return li;
}

function downloadBlob(filename, content, mime) {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = Object.assign(document.createElement('a'), { href: url, download: filename });
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function playlistToM3u(pl) {
  const songs = Array.isArray(pl?.songs) ? pl.songs : [];
  const lines = ['#EXTM3U', `#PLAYLIST:${pl?.name || 'Blynx Music Playlist'}`];
  for (const s of songs) {
    if (!s?.videoId) continue;
    const label = [s.artist, s.title].filter(Boolean).join(' - ') || s.title || s.videoId;
    lines.push(`#EXTINF:-1,${label}`);
    lines.push(`https://music.youtube.com/watch?v=${encodeURIComponent(s.videoId)}`);
  }
  return lines.join('\n') + '\n';
}

function emptyDoc() {
  return {
    app: 'Blynx Music',
    version: 1,
    settings: {},
    library: { liked: [], playlists: [], disliked: [], savedLists: [], hiddenSongs: [], hiddenArtists: [], smartPlaylists: [] },
    history: [],
  };
}

async function saveEdit(mutator, doneMessage) {
  if (!ready || saving) return;
  saving = true;
  try {
    const next = structuredClone(currentDoc || emptyDoc());
    if (!next.library || typeof next.library !== 'object') next.library = {};
    if (!Array.isArray(next.library.playlists)) next.library.playlists = [];
    if (!Array.isArray(next.library.liked)) next.library.liked = [];
    if (!Array.isArray(next.library.savedLists)) next.library.savedLists = [];
    if (!Array.isArray(next.history)) next.history = [];
    if (!next.settings || typeof next.settings !== 'object') next.settings = {};
    mutator(next);
    const response = await fetch(endpoint, {
      method: 'PUT',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ revision, document: next }),
    });
    if (response.status === 409) {
      await refresh();
      status.textContent = 'Newer changes arrived from another device — refreshed. Please try that edit again.';
      return;
    }
    if (!response.ok) throw new Error('Could not save changes.');
    const saved = await response.json();
    revision = saved.revision;
    currentDoc = next;
    download.hidden = !revision;
    deleteBtn.hidden = !revision;
    renderBackup(currentDoc);
    status.textContent = `${doneMessage} (Synced at ${new Date(saved.savedAt).toLocaleTimeString()} — your phone will merge automatically.)`;
  } catch (error) {
    status.textContent = error.message;
  } finally {
    saving = false;
  }
}

function renderBackup(doc) {
  currentDoc = doc;
  const library = doc?.library && typeof doc.library === 'object' ? doc.library : {};
  const playlists = Array.isArray(library.playlists) ? library.playlists : [];
  const liked = Array.isArray(library.liked) ? library.liked : [];
  const savedLists = Array.isArray(library.savedLists) ? library.savedLists : [];
  const history = Array.isArray(doc?.history) ? doc.history : [];
  const settingsCount = doc?.settings && typeof doc.settings === 'object' ? Object.keys(doc.settings).length : 0;

  statsEl.replaceChildren();
  for (const [value, label] of [
    [playlists.length, 'Playlists'],
    [liked.length, 'Liked songs'],
    [savedLists.length, 'Saved lists'],
    [history.length, 'History plays'],
    [settingsCount, 'Settings'],
  ]) {
    const tile = el('div', 'stat-tile');
    tile.append(el('div', 'stat-value', value), el('div', 'stat-label', label));
    statsEl.append(tile);
  }

  playlistsSummary.textContent = `Playlists (${playlists.length})`;
  playlistsList.replaceChildren();
  if (!playlists.length) {
    playlistsList.append(el('p', 'backup-item-sub', 'No playlists yet. Create one above and it will sync to your phone.'));
  } else {
    for (const pl of playlists) {
      const songs = Array.isArray(pl?.songs) ? pl.songs : [];
      const details = document.createElement('details');
      details.append(el('summary', '', `${pl?.name || 'Untitled playlist'} (${songs.length} songs)`));
      const bar = el('div', 'playlist-bar');
      bar.append(
        miniBtn('Rename', () => {
          const nextName = prompt('Rename playlist:', pl?.name || '')?.trim();
          if (!nextName || nextName === pl?.name) return;
          void saveEdit(d => {
            const target = d.library.playlists.find(p => p.id === pl.id);
            if (target) target.name = nextName;
          }, `Renamed playlist to “${nextName}”.`);
        }),
        miniBtn('Export M3U', () => {
          const safe = (pl?.name || 'playlist').replace(/[^a-z0-9._-]+/gi, '_');
          downloadBlob(`${safe}.m3u8`, playlistToM3u(pl), 'audio/x-mpegurl');
        }),
        miniBtn('Export JSON', () => {
          const safe = (pl?.name || 'playlist').replace(/[^a-z0-9._-]+/gi, '_');
          downloadBlob(`${safe}.json`, JSON.stringify({ name: pl?.name || 'Playlist', songs }, null, 2), 'application/json');
        }),
        miniBtn('Share link', async () => {
          if (!songs.length) { status.textContent = 'Add at least one song before sharing a playlist.'; return; }
          status.textContent = 'Creating shareable link…';
          try {
            const resp = await fetch('/api/shared-playlists', {
              method: 'POST',
              headers: { 'content-type': 'application/json' },
              body: JSON.stringify({ name: pl?.name || 'Blynx Music Playlist', cover: pl?.customCover || null, songs }),
            });
            if (!resp.ok) throw new Error('Could not create share link.');
            const data = await resp.json();
            await navigator.clipboard?.writeText(data.url).catch(() => {});
            status.textContent = `Share link ready (copied): ${data.url}`;
          } catch (e) {
            status.textContent = e.message || 'Could not create share link.';
          }
        }),
        miniBtn('Delete playlist', () => {
          if (!confirm(`Delete playlist “${pl?.name || 'Untitled'}” from your synced library?`)) return;
          void saveEdit(d => {
            d.library.playlists = d.library.playlists.filter(p => p.id !== pl.id);
          }, `Deleted playlist “${pl?.name || 'Untitled'}”.`);
        }, true),
      );
      details.append(bar);
      const ul = el('ul', 'backup-list');
      if (!songs.length) {
        ul.append(makeTrackItem('Empty playlist', '', ''));
      } else {
        const shown = songs.slice(0, 200);
        shown.forEach((s, idx) => {
          const move = (delta) => {
            const targetIdx = idx + delta;
            if (targetIdx < 0 || targetIdx >= songs.length) return;
            void saveEdit(d => {
              const target = d.library.playlists.find(p => p.id === pl.id);
              if (target && Array.isArray(target.songs) && targetIdx >= 0 && targetIdx < target.songs.length) {
                const [moved] = target.songs.splice(idx, 1);
                target.songs.splice(targetIdx, 0, moved);
              }
            }, `Reordered “${s?.title || 'song'}” in ${pl?.name || 'playlist'}.`);
          };
          ul.append(makeTrackItem(
            s?.title,
            [s?.artist, s?.albumName].filter(Boolean).join(' · '),
            s?.durationText || '',
            [
              idx > 0 ? miniBtn('↑', () => move(-1)) : null,
              idx < songs.length - 1 ? miniBtn('↓', () => move(1)) : null,
              miniBtn('Remove', () => {
                void saveEdit(d => {
                  const target = d.library.playlists.find(p => p.id === pl.id);
                  if (target && Array.isArray(target.songs)) {
                    target.songs = target.songs.filter(t => t.videoId !== s.videoId);
                  }
                }, `Removed “${s?.title || 'song'}” from ${pl?.name || 'playlist'}.`);
              }, true),
            ],
          ));
        });
        if (songs.length > 200) {
          ul.append(makeTrackItem(`…and ${songs.length - 200} more songs`, 'Download the JSON to inspect all tracks.', ''));
        }
      }
      details.append(ul);
      playlistsList.append(details);
    }
  }

  likedSummary.textContent = `Liked songs (${liked.length})`;
  likedList.replaceChildren();
  if (!liked.length) {
    likedList.append(makeTrackItem('No liked songs in this backup.', '', ''));
  } else {
    for (const s of liked.slice(0, 200)) {
      likedList.append(makeTrackItem(
        s?.title,
        [s?.artist, s?.albumName].filter(Boolean).join(' · '),
        s?.durationText || '',
        miniBtn('Unlike', () => {
          void saveEdit(d => {
            d.library.liked = d.library.liked.filter(t => t.videoId !== s.videoId);
          }, `Unliked “${s?.title || 'song'}”.`);
        }, true),
      ));
    }
    if (liked.length > 200) {
      likedList.append(makeTrackItem(`…and ${liked.length - 200} more liked songs`, 'Download the JSON to inspect all tracks.', ''));
    }
  }

  savedSummary.textContent = `Saved albums & lists (${savedLists.length})`;
  savedList.replaceChildren();
  if (!savedLists.length) {
    savedList.append(makeTrackItem('No saved albums or lists in this backup.', '', ''));
  } else {
    for (const item of savedLists.slice(0, 200)) {
      savedList.append(makeTrackItem(
        item?.title,
        item?.subtitle || '',
        '',
        miniBtn('Remove', () => {
          void saveEdit(d => {
            d.library.savedLists = d.library.savedLists.filter(x => x.browseId !== item.browseId);
          }, `Removed “${item?.title || 'item'}”.`);
        }, true),
      ));
    }
  }

  historySummary.textContent = `Recent listening history (${history.length})`;
  historyList.replaceChildren();
  if (!history.length) {
    historyList.append(makeTrackItem('No listening history in this backup.', '', ''));
  } else {
    for (const entry of history.slice(0, 100)) {
      const when = entry?.playedAt ? new Date(entry.playedAt).toLocaleDateString() : '';
      historyList.append(makeTrackItem(entry?.title, entry?.artist || entry?.videoId || '', when));
    }
    if (history.length > 100) {
      historyList.append(makeTrackItem(`…and ${history.length - 100} older plays`, 'Download the JSON for full history.', ''));
    }
  }

  const formatted = JSON.stringify(doc, null, 2);
  rawJson.textContent = formatted.length > 60000
    ? formatted.slice(0, 60000) + '\n…(truncated preview — use Download backup for the full file)'
    : formatted;
  viewer.hidden = false;
}

async function loadBackupPreview() {
  if (!revision) {
    renderBackup(emptyDoc());
    return;
  }
  try {
    const res = await fetch(endpoint, { cache: 'no-store' });
    if (!res.ok) { viewer.hidden = true; return; }
    const doc = await res.json();
    renderBackup(doc);
  } catch {
    viewer.hidden = true;
  }
}

async function refresh() {
  const response = await fetch(endpoint + '/meta', { cache: 'no-store' });
  if (response.status === 401) {
    status.textContent = 'Sign in with Google to access your backups or connect your Android app.';
    signIn.href = '/api/auth/google/start?return_to=' + encodeURIComponent('/backup/' + (linking ? '#' + tokenHash : ''));
    signIn.hidden = false;
    connect.hidden = true;
    files.hidden = true;
    viewer.hidden = true;
    return;
  }
  if (!response.ok) throw new Error('Backups are temporarily unavailable.');
  const meta = await response.json();
  revision = meta.revision;
  ready = true;
  signIn.hidden = true;
  const accountText = meta.accountLabel ? ` (${meta.accountLabel})` : '';
  status.textContent = linking
    ? 'Connect to ' + (meta.accountLabel || 'your signed-in account') + ' only if you opened this page from Blynx Music settings.'
    : meta.savedAt
      ? 'Last backup' + accountText + ': ' + new Date(meta.savedAt).toLocaleString()
      : 'This account' + accountText + ' has no Android backup yet.';
  connect.hidden = !linking;
  files.hidden = linking;
  download.hidden = !revision;
  deleteBtn.hidden = !revision;
  if (!linking) await loadBackupPreview();
}

connect.addEventListener('click', async () => {
  connect.disabled = true;
  try {
    const response = await fetch(endpoint + '/connect', {
      method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ tokenHash }),
    });
    if (!response.ok) throw new Error('Could not connect. Open a new connection link in the Android app.');
    history.replaceState(null, '', '/backup/');
    connect.hidden = true;
    status.textContent = 'Connected. Return to Blynx Music on your Android device.';
  } catch (error) { status.textContent = error.message; }
  finally { connect.disabled = false; }
});

upload.addEventListener('click', () => input.click());
input.addEventListener('change', async () => {
  const file = input.files[0];
  input.value = '';
  if (!ready || !file) return;
  if (file.size > 6 * 1024 * 1024) { status.textContent = 'This file exceeds the backup size limit.'; return; }
  let document;
  try { document = JSON.parse(await file.text()); }
  catch { status.textContent = 'Choose a valid JSON file exported by Blynx Music.'; return; }
  const plCount = Array.isArray(document?.library?.playlists) ? document.library.playlists.length : 0;
  const likedCount = Array.isArray(document?.library?.liked) ? document.library.liked.length : 0;
  const histCount = Array.isArray(document?.history) ? document.history.length : 0;
  const summary = `${plCount} playlists, ${likedCount} liked songs, and ${histCount} history plays`;
  if (revision && !confirm(`Replace the backup on the server with this file (${summary})?`)) return;
  upload.disabled = true;
  try {
    const response = await fetch(endpoint, {
      method: 'PUT', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ revision, document }),
    });
    if (response.status === 409) { await refresh(); throw new Error('A newer backup arrived. Confirm again to replace it.'); }
    if (!response.ok) throw new Error('Could not save this Android export.');
    await refresh();
  } catch (error) { status.textContent = error.message; }
  finally { upload.disabled = false; }
});

deleteBtn.addEventListener('click', async () => {
  if (!ready || !revision) return;
  if (!confirm('Delete the Android backup stored on this server? Data on your phone will not be removed.')) return;
  deleteBtn.disabled = true;
  try {
    const response = await fetch(endpoint, { method: 'DELETE' });
    if (!response.ok) throw new Error('Could not delete the backup.');
    revision = 0;
    await refresh();
  } catch (error) { status.textContent = error.message; }
  finally { deleteBtn.disabled = false; }
});

if (signOut) {
  signOut.addEventListener('click', async () => {
    signOut.disabled = true;
    try {
      await fetch('/api/auth/logout', { method: 'POST' });
      ready = false;
      revision = 0;
      viewer.hidden = true;
      await refresh();
    } catch (error) { status.textContent = error.message; }
    finally { signOut.disabled = false; }
  });
}

if (newPlaylistForm) {
  newPlaylistForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    const name = newPlaylistName.value.trim();
    if (!name) return;
    newPlaylistName.value = '';
    await saveEdit(d => {
      d.library.playlists.unshift({
        id: randomId(),
        name,
        songs: [],
        createdAt: Date.now(),
      });
    }, `Created playlist “${name}”.`);
  });
}

if (syncRefresh) {
  syncRefresh.addEventListener('click', () => {
    syncRefresh.disabled = true;
    refresh().catch(error => { status.textContent = error.message; }).finally(() => { syncRefresh.disabled = false; });
  });
}

document.addEventListener('visibilitychange', () => {
  if (!document.hidden && ready && !linking && !saving) {
    refresh().catch(() => {});
  }
});

refresh().catch(error => { status.textContent = error.message; });
