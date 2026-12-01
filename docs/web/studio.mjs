import { buildPromptFromSteps } from './forge.mjs';
import { exportMontage } from './montage.mjs';

const $ = id => document.getElementById(id);
const fields = ['name', 'mode', 'prompt', 'ratio', 'duration', 'style', 'identity'];
const defaults = Object.fromEntries(fields.map(id => [id, $(id).value]));
const pack = { blocks: { brief: '{{USER}}' } };
const styles = {
  cinema: { name: 'Cinéma', prompt: 'Cinematic lighting and natural motion' },
  cartoon: { name: 'Animation 2D', prompt: 'Hand-drawn 2D animation with consistent character design' }
};
const draftKey = 'karma-studio-active-project';
let id = crypto.randomUUID();
let assets = [];
let scenes = [];
let urls = new Map();
let ready = false;
let timer;
let writes = Promise.resolve();
let storage;
let prepared = '';
let montage = { clips: [], ratio: '9:16', sound: '', offset: 0 };
let montageJob;
let agnesEnabled = false;
let agnesRunning = false;

const openStorage = () => new Promise((resolve, reject) => {
  const request = indexedDB.open('karma-one-studio', 2);
  request.onupgradeneeded = ({ oldVersion }) => {
    const projects = oldVersion === 0
      ? request.result.createObjectStore('projects', { keyPath: 'id' })
      : request.transaction.objectStore('projects');
    projects.createIndex('updated', 'updated');
  };
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error);
  request.onblocked = () => reject(new Error('Ferme l’autre onglet du studio pour ouvrir les projets.'));
});

function store(mode, action) {
  return new Promise((resolve, reject) => {
    const tx = storage.transaction('projects', mode);
    const request = action(tx.objectStore('projects'));
    tx.oncomplete = () => resolve(request.result);
    tx.onabort = () => reject(tx.error ?? new Error('Enregistrement annulé.'));
  });
}

function draft() {
  const values = Object.fromEntries(fields.map(key => [key, $(key).value]));
  return { ...values, id, duration: Number(values.duration), assets, scenes: structuredClone(scenes),
    montage: structuredClone(montage), updated: Date.now() };
}

function status(message) { $('status').textContent = message; }

const agnesStorageKey = project => 'karma-agnes-job:' + project;

function renderAgnesButton() {
  const videoMode = $('mode').value === 'Photo vers vidéo';
  $('flow-fallback').hidden = !videoMode;
  let pending = false;
  try { pending = !!localStorage.getItem(agnesStorageKey(id)); } catch { /* Local planning remains available. */ }
  const online = videoMode && (agnesEnabled || pending);
  $('plan').textContent = !online ? 'Préparer la création' : pending ? 'Reprendre le rendu' : 'Générer';
  $('plan').disabled = online && agnesRunning;
}

async function agnesRequest(route, data) {
  const options = data === undefined ? {} : {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data)
  };
  const response = await fetch('./api/agnes/' + route, { ...options, cache: 'no-store', signal: AbortSignal.timeout(48_000) });
  const result = await response.json();
  if (!response.ok) {
    const error = new Error(result.error || 'Demande Agnès impossible.');
    error.status = response.status;
    throw error;
  }
  return result;
}

async function refreshAgnes() {
  try {
    const relay = await agnesRequest('status');
    agnesEnabled = relay.configured && relay.generationEnabled && (await agnesRequest('access')).available === true;
  } catch { agnesEnabled = false; }
  renderAgnesButton();
}

async function prepareAgnesPhoto(file) {
  const image = await createImageBitmap(file);
  try {
    const scale = Math.min(1, 1280 / Math.max(image.width, image.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.max(1, Math.round(image.width * scale));
    canvas.height = Math.max(1, Math.round(image.height * scale));
    const context = canvas.getContext('2d', { alpha: false });
    context.fillStyle = '#fff';
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.drawImage(image, 0, 0, canvas.width, canvas.height);
    const photo = canvas.toDataURL('image/jpeg', 0.86);
    if (!photo.startsWith('data:image/jpeg;base64,') || photo.length > 2_000_000) {
      throw new Error('Photo trop lourde ou illisible.');
    }
    return photo;
  } finally {
    image.close();
  }
}

async function runAgnes(project, key) {
  const report = message => { if (id === project) status(message); };
  let task = JSON.parse(localStorage.getItem(key));
  if (!task) {
    if (!agnesEnabled) return report('La génération Agnès est verrouillée.');
    const description = $('prompt').value.trim();
    const seconds = $('duration').value;
    const aspect_ratio = $('ratio').value;
    if (!/^(?:[4-9]|1[0-2])$/.test(seconds)) return report('Agnès Flash accepte de 4 à 12 secondes.');
    if (!['9:16', '16:9', '1:1'].includes(aspect_ratio)) return report('Format vidéo non pris en charge.');
    if (!description) return report('Écris une description.');
    const photo = assets.findLast(file => kind(file) === 'img');
    if (!photo) return report('Importe une photo depuis ton téléphone.');
    report('Préparation de « ' + photo.name + ' » pour l’envoi à Agnès…');
    let first_frame;
    try { first_frame = await prepareAgnesPhoto(photo); }
    catch { return report('Impossible de préparer cette photo. Essaie une photo JPEG ou PNG.'); }
    if (id !== project) return;
    localStorage.setItem(key, JSON.stringify({ state: 'submitting' }));
    report('Envoi du rendu à Agnès…');
    let accepted;
    try {
      accepted = await agnesRequest('videos', {
        first_frame, seconds, aspect_ratio, prompt: description + ' Conserve le visage, la coiffure et les vêtements.'
      });
    } catch (error) {
      if (![400, 413, 429, 503].includes(error.status)) throw error;
      localStorage.removeItem(key);
      return report(error.status === 429
        ? 'Limite Agnès atteinte. Tu peux utiliser Google Flow.'
        : error.status === 503 ? 'La file vidéo Agnès est pleine. Tu peux utiliser Google Flow.' : error.message);
    }
    if (typeof accepted.receipt !== 'string' || !accepted.receipt) throw new Error('Reçu manquant. Vérifie les tâches dans Agnès.');
    task = { receipt: accepted.receipt, filename: 'KARMA-Agnès-' + Date.now() + '.mp4' };
    localStorage.setItem(key, JSON.stringify(task));
  }
  if (!task.receipt) return report('Envoi précédent incertain. Vérifie les tâches dans Agnès avant tout autre envoi.');
  for (let attempt = 0; attempt < 60 && id === project; attempt++) {
    const result = await agnesRequest('result', { receipt: task.receipt });
    if (result.state === 'failed') {
      localStorage.removeItem(key);
      return report('Agnès indique que le rendu a échoué.');
    }
    if (result.state === 'completed') {
      const url = new URL(result.url);
      if (url.protocol !== 'https:') throw new Error('Adresse du MP4 invalide.');
      if (id !== project) return;
      const link = $('handoff').querySelector('a');
      link.href = url.href;
      link.textContent = 'Ouvrir ou télécharger le MP4';
      $('prepared').textContent = 'Vidéo Agnès terminée.';
      $('copy').hidden = true;
      $('handoff').hidden = false;
      try {
        if (!ready) throw new Error();
        if (!task.filename) {
          task.filename = 'KARMA-Agnès-' + Date.now() + '.mp4';
          localStorage.setItem(key, JSON.stringify(task));
        }
        const reply = await fetch(url, { credentials: 'omit', signal: AbortSignal.timeout(30_000) });
        if (!reply.ok || !reply.body) throw new Error();
        const reader = reply.body.getReader();
        const chunks = [];
        let length = 0;
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          length += value.byteLength;
          if (length > 100 * 1024 * 1024 || id !== project) {
            await reader.cancel();
            throw new Error();
          }
          chunks.push(value);
        }
        reader.releaseLock();
        const video = new File(chunks, task.filename, { type: 'video/mp4' });
        if (await video.slice(4, 8).text() !== 'ftyp' || id !== project) throw new Error();
        if (!assets.some(file => file.name === task.filename)) assets = [...assets, video];
        renderAssets();
        scheduleSave();
        if (!await saveNow()) throw new Error();
        localStorage.removeItem(key);
        return report('MP4 disponible dans la bibliothèque.');
      } catch {
        return report('MP4 disponible via le lien. Tu peux reprendre le téléchargement sans relancer le rendu.');
      }
    }
    report('Rendu Agnès en cours…');
    await new Promise(resolve => setTimeout(resolve, 5000));
  }
  report('Suivi en pause. Utilise Reprendre le rendu.');
}

async function onPlan() {
  const project = id;
  const key = agnesStorageKey(project);
  let pending = false;
  try { pending = !!localStorage.getItem(key); } catch { /* Local planning works without access to localStorage. */ }
  if ($('mode').value !== 'Photo vers vidéo' || (!agnesEnabled && !pending)) return prepare();
  if (agnesRunning) return;
  if (!navigator.locks) return status('Utilise Chrome pour protéger le rendu des envois en double.');
  agnesRunning = true;
  renderAgnesButton();
  try {
    await navigator.locks.request(key, { ifAvailable: true }, lock => lock
      ? runAgnes(project, key) : status('Ce projet est déjà traité dans un autre onglet.'));
  } catch (error) {
    if (id === project) status(error.message || 'Échec de la demande Agnès.');
  } finally {
    agnesRunning = false;
    renderAgnesButton();
  }
}

function saveNow() {
  if (timer === undefined) return writes;
  clearTimeout(timer);
  timer = undefined;
  if (!ready) return writes;
  const snapshot = draft();
  writes = writes.then(async () => {
    try {
      await store('readwrite', projects => projects.put(snapshot));
      if (id === snapshot.id) {
        try { localStorage.setItem(draftKey, id); } catch { /* IndexedDB is the source of truth. */ }
        $('storage-status').textContent = 'Sauvegardé sur cet appareil';
      }
      return true;
    } catch (error) {
      $('storage-status').textContent = 'Sauvegarde impossible';
      status(error.message);
      return false;
    }
  });
  return writes;
}

function scheduleSave() {
  if (!ready) return;
  $('storage-status').textContent = 'Sauvegarde en attente';
  clearTimeout(timer);
  timer = setTimeout(saveNow, 350);
}

function show(page) {
  for (const button of document.querySelectorAll('nav button')) {
    const active = button.dataset.page === page;
    if (active) button.setAttribute('aria-current', 'page');
    else button.removeAttribute('aria-current');
    $(button.dataset.page).hidden = !active;
  }
  if (page === 'projects') listProjects();
}

async function listProjects() {
  const target = $('saved');
  try {
    await saveNow();
    const projects = await store('readonly', records => records.getAll());
    const buttons = [];
    for (const project of projects.sort((a, b) => b.updated - a.updated)) {
      const button = document.createElement('button');
      button.textContent = (project.name.trim() || 'Projet sans titre') + ' · ' + new Date(project.updated).toLocaleDateString('fr-FR');
      button.onclick = async () => {
        await saveNow();
        restore(await store('readonly', records => records.get(project.id)));
        show('create');
        status('Projet restauré.');
      };
      buttons.push(button);
    }
    target.replaceChildren(...(buttons.length ? buttons : ['Aucun projet enregistré.']));
  } catch {
    target.textContent = 'Le stockage local est indisponible.';
  }
}

function restore(project = {}) {
  montageJob?.abort();
  id = project.id ?? crypto.randomUUID();
  assets = project.assets ?? [];
  scenes = project.scenes ?? [];
  montage = project.montage ?? { clips: [], ratio: '9:16', sound: '', offset: 0 };
  for (const key of fields) $(key).value = project[key] ?? defaults[key];
  try { localStorage.setItem(draftKey, id); } catch { /* IndexedDB remains available. */ }
  clearPreparation();
  renderAssets();
  renderScenes();
  renderAgnesButton();
}

function clearPreparation() {
  $('handoff').hidden = true;
  $('prepared').textContent = '';
  prepared = '';
  $('copy').hidden = false;
  const link = $('handoff').querySelector('a');
  link.href = 'https://www.agnes-ai.com/';
  link.textContent = 'Ouvrir Agnès AI';
}

function kind(file) {
  if (file.type.startsWith('image/')) return 'img';
  if (file.type.startsWith('video/')) return 'video';
  if (file.type.startsWith('audio/')) return 'audio';
  return null;
}

const assetKey = file => JSON.stringify([file.name, file.size, file.lastModified]);

function renderMontage() {
  const fileByKey = new Map(assets.map(file => [assetKey(file), file]));
  const list = $('montage-clips');
  list.replaceChildren();
  montage.clips = montage.clips.filter(key => fileByKey.has(key));
  montage.clips.forEach((key, index) => {
    const item = document.createElement('li');
    const label = document.createElement('span');
    label.textContent = `${index + 1}. ${fileByKey.get(key).name}`;
    item.append(label);
    for (const [direction, caption] of [[-1, 'Monter'], [1, 'Descendre'], [0, 'Retirer']]) {
      const target = index + direction;
      const button = document.createElement('button');
      button.textContent = caption;
      button.setAttribute('aria-label', `${caption} le plan ${index + 1}`);
      button.disabled = !!montageJob || target < 0 || target >= montage.clips.length;
      button.onclick = () => {
        montage.clips.splice(index, 1);
        if (direction) montage.clips.splice(target, 0, key);
        renderMontage();
        scheduleSave();
      };
      item.append(button);
    }
    list.append(item);
  });
  const sounds = assets.filter(file => kind(file) === 'audio');
  if (montage.sound && montage.sound !== 'mute' && !sounds.some(file => assetKey(file) === montage.sound)) montage.sound = '';
  $('montage-sound').replaceChildren(new Option('Son des vidéos', ''), new Option('Sans son', 'mute'),
    ...sounds.map(file => new Option(file.name, assetKey(file))));
  $('montage-sound').value = montage.sound;
  $('montage-ratio').value = montage.ratio;
  $('montage-offset').value = montage.offset;
  $('offset-field').hidden = !montage.sound || montage.sound === 'mute';
  for (const control of ['montage-ratio', 'montage-sound', 'montage-offset']) $(control).disabled = !!montageJob;
  $('montage-export').disabled = !!montageJob || !montage.clips.length;
}

function renderAssets() {
  for (const [file, url] of urls) {
    if (!assets.includes(file)) {
      URL.revokeObjectURL(url);
      urls.delete(file);
    }
  }
  for (const target of ['preview', 'gallery']) {
    $(target).replaceChildren();
    if (!assets.length) $(target).textContent = 'Aucun média importé.';
    for (const file of assets) {
      const type = kind(file);
      if (!type) continue;
      if (!urls.has(file)) urls.set(file, URL.createObjectURL(file));
      const card = document.createElement('article');
      const media = document.createElement(type);
      const name = document.createElement('p');
      media.src = urls.get(file);
      if (type === 'img') {
        media.alt = file.name;
        media.loading = 'lazy';
        media.decoding = 'async';
      } else {
        media.controls = true;
        media.preload = 'metadata';
        if (type === 'video') media.playsInline = true;
      }
      name.className = 'quiet';
      name.textContent = file.name;
      card.append(media, name);
      if (target === 'gallery') {
        if (type === 'video') {
          const add = document.createElement('button');
          add.textContent = 'Ajouter au montage';
          add.onclick = () => {
            if (montageJob) return;
            if (montage.clips.includes(assetKey(file))) {
              $('montage-status').textContent = 'Cette vidéo est déjà dans le montage.';
              return;
            }
            montage.clips.push(assetKey(file));
            renderMontage();
            scheduleSave();
          };
          card.append(add, ' ');
        }
        const download = document.createElement('a');
        download.className = 'button';
        download.href = media.src;
        download.download = file.name;
        download.textContent = 'Enregistrer';
        const remove = document.createElement('button');
        remove.textContent = 'Retirer du projet';
        remove.onclick = () => {
          if (montageJob) return;
          assets = assets.filter(item => item !== file);
          clearPreparation();
          renderAssets();
          scheduleSave();
        };
        card.append(download, ' ', remove);
      }
      $(target).append(card);
    }
  }
  renderMontage();
}

function renderScenes() {
  $('storyboard').hidden = !scenes.length;
  $('scenes').replaceChildren();
  scenes.forEach((scene, index) => {
    const card = document.createElement('article');
    const label = document.createElement('label');
    const text = document.createElement('textarea');
    label.htmlFor = text.id = 'scene-' + index;
    label.textContent = `Plan ${index + 1} · ${scene.start}–${scene.end} s`;
    text.value = scene.prompt;
    text.oninput = () => {
      scene.prompt = text.value;
      scheduleSave();
    };
    card.append(label, text);
    $('scenes').append(card);
  });
}

function prepare() {
  const project = draft();
  const brief = project.prompt.trim();
  if (!brief) return status('Écris une description.');
  const images = assets.filter(file => kind(file) === 'img');
  const mode = project.mode;
  const minimum = { 'Photo vers vidéo': 1, 'Transition entre images': 2, 'Références multiples': 2 }[mode];
  if (minimum && images.length < minimum) return status(`Ajoute ${minimum} photo${minimum === 1 ? '' : 's'} pour ce mode.`);
  if (mode === 'Transition entre images' && images.length !== 2) return status('Sélectionne exactement deux images, dans l’ordre départ puis arrivée.');
  if (mode === 'Références multiples' && images.length > 5) return status('Garde entre deux et cinq images de référence.');
  if (mode === 'Clip musical' && !assets.some(file => kind(file) === 'audio')) return status('Importe la musique du clip.');
  if (mode === 'Storyboard' || mode === 'Clip musical') {
    if (!Number.isInteger(project.duration) || project.duration < 1 || project.duration > 15) return status('Choisis une durée de 1 à 15 secondes par plan.');
    scenes = brief.split(/\n+/).map(line => line.trim()).filter(Boolean).map((prompt, i) => ({
      prompt, start: i * project.duration, end: (i + 1) * project.duration
    }));
    renderScenes();
    clearPreparation();
    scheduleSave();
    return status(`${scenes.length} plans prêts à modifier.`);
  }
  const action = {
    'Photo vers vidéo': 'Anime cette photo pendant 5 secondes avec des mouvements réels du personnage.',
    'Transition entre images': 'Crée une transition de 5 secondes de la première image à la seconde.',
    'Références multiples': 'Crée une vidéo de 5 secondes en t’appuyant sur les références fournies.',
    'Texte vers image': 'Crée une image.'
  }[mode];
  const identity = project.identity.trim();
  const userText = [action, brief, `Format souhaité ${project.ratio}.`,
    identity ? `Repères à conserver : ${identity}` : minimum ? 'Conserve le visage, la coiffure et les vêtements du personnage.' : ''
  ].filter(Boolean).join(' ');
  prepared = buildPromptFromSteps(pack, [{ use: 'brief' }, { style: true }], { userText, style: styles[project.style] });
  $('prepared').textContent = prepared;
  $('handoff').hidden = false;
  status('Description prête à copier.');
}

$('media').onchange = event => {
  const accepted = Array.from(event.target.files).filter(kind);
  for (const file of accepted) {
    if (!assets.some(item => item.name === file.name && item.size === file.size && item.lastModified === file.lastModified)) {
      assets = [...assets, file];
    }
  }
  event.target.value = '';
  clearPreparation();
  renderAssets();
  scheduleSave();
  status(accepted.length ? `${assets.length} médias dans le projet.` : 'Choisis une image, une vidéo ou un fichier audio.');
};

$('plan').onclick = onPlan;
$('mode').addEventListener('change', renderAgnesButton);
for (const [control, key] of [['montage-sound', 'sound'], ['montage-ratio', 'ratio'], ['montage-offset', 'offset']]) {
  $(control).onchange = () => {
    const value = $(control).value;
    montage[key] = key === 'offset' ? Math.max(0, Number(value) || 0) : value;
    renderMontage();
    scheduleSave();
  };
}
$('montage-export').onclick = async () => {
  if (montageJob) return;
  const projectId = id;
  const files = new Map(assets.map(file => [assetKey(file), file]));
  const job = new AbortController();
  montageJob = job;
  renderMontage();
  const meter = $('montage-progress');
  const message = $('montage-status');
  meter.value = 0;
  meter.hidden = $('montage-cancel').hidden = false;
  message.textContent = 'Export en cours. Garde cet onglet ouvert.';
  try {
    const result = await exportMontage({
      clips: montage.clips.map(key => files.get(key)),
      soundtrack: montage.sound === 'mute' ? 'mute' : files.get(montage.sound),
      musicOffset: montage.offset, ratio: montage.ratio, signal: job.signal,
      progress: value => { meter.value = value; }
    });
    if (id !== projectId) return;
    const name = $('name').value.trim().replace(/[^\p{L}\p{N}-]+/gu, '-').slice(0, 60) || 'KARMA';
    assets = [...assets, new File([result.file], `${name}-montage.mp4`, { type: result.file.type })];
    renderAssets();
    scheduleSave();
    message.textContent = `MP4 prêt dans la bibliothèque · ${result.audioCodec}.`;
  } catch (error) {
    message.textContent = job.signal.aborted ? 'Export interrompu.' : (error?.message || 'Échec de l’export MP4.');
  } finally {
    montageJob = undefined;
    meter.hidden = $('montage-cancel').hidden = true;
    renderMontage();
  }
};
$('montage-cancel').onclick = () => montageJob?.abort();
$('flow-copy').onclick = () => {
  const description = $('prompt').value.trim();
  if (!description) return status('Écris une description.');
  return copyDescription(description);
};
$('copy').onclick = async () => {
  await copyDescription(prepared);
};
async function copyDescription(description) {
  try {
    await navigator.clipboard.writeText(description);
    status('Description copiée.');
  } catch {
    status('Sélectionne le texte pour le copier manuellement.');
  }
}
$('export').onclick = () => {
  const project = draft();
  project.assets = assets.map(({ name, type, size }) => ({ name, type, size }));
  const url = URL.createObjectURL(new Blob([JSON.stringify(project, null, 2)], { type: 'application/json' }));
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = 'karma-storyboard.json';
  anchor.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
};
$('new-project').onclick = async () => {
  await saveNow();
  restore();
  show('create');
  status('Nouveau projet.');
};
for (const key of fields) $(key).addEventListener('input', () => {
  clearPreparation();
  scheduleSave();
});
for (const button of document.querySelectorAll('nav button')) button.onclick = () => show(button.dataset.page);
document.addEventListener('visibilitychange', () => {
  if (document.visibilityState === 'hidden') {
    if (timer !== undefined) saveNow();
    montageJob?.abort();
  }
});

renderAssets();
try {
  storage = await openStorage();
  let active;
  try { active = localStorage.getItem(draftKey); } catch { /* Restore the most recent record below. */ }
  const existing = (active && await store('readonly', records => records.get(active))) ??
    (await store('readonly', records => records.index('updated').openCursor(null, 'prev')))?.value;
  if (existing) restore(existing);
  ready = true;
  $('storage-status').textContent = 'Sauvegarde locale active';
} catch {
  $('storage-status').textContent = 'Stockage indisponible';
  status('Garde cette page ouverte et exporte ton storyboard avant de quitter.');
}
if ('serviceWorker' in navigator) {
  navigator.serviceWorker.register('./sw.js').catch(() => { /* Online use remains available. */ });
}
refreshAgnes();
