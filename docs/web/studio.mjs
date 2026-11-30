import { buildPromptFromSteps } from './forge.mjs';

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
  return { ...values, id, duration: Number(values.duration), assets, scenes: structuredClone(scenes), updated: Date.now() };
}

function status(message) { $('status').textContent = message; }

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
    } catch (error) {
      $('storage-status').textContent = 'Sauvegarde impossible';
      status(error.message);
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
  id = project.id ?? crypto.randomUUID();
  assets = project.assets ?? [];
  scenes = project.scenes ?? [];
  for (const key of fields) $(key).value = project[key] ?? defaults[key];
  try { localStorage.setItem(draftKey, id); } catch { /* IndexedDB remains available. */ }
  clearPreparation();
  renderAssets();
  renderScenes();
}

function clearPreparation() {
  $('handoff').hidden = true;
  $('prepared').textContent = '';
  prepared = '';
}

function kind(file) {
  if (file.type.startsWith('image/')) return 'img';
  if (file.type.startsWith('video/')) return 'video';
  if (file.type.startsWith('audio/')) return 'audio';
  return null;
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
        const download = document.createElement('a');
        download.className = 'button';
        download.href = media.src;
        download.download = file.name;
        download.textContent = 'Enregistrer';
        const remove = document.createElement('button');
        remove.textContent = 'Retirer du projet';
        remove.onclick = () => {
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

$('plan').onclick = prepare;
$('copy').onclick = async () => {
  try {
    await navigator.clipboard.writeText(prepared);
    status('Description copiée.');
  } catch {
    status('Sélectionne le texte pour le copier manuellement.');
  }
};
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
  if (document.visibilityState === 'hidden' && timer !== undefined) saveNow();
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
