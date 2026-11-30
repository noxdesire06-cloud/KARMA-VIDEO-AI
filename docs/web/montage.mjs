const FPS = 24;
const MAX_DURATION = 180;
const ratios = { '9:16': [720, 1280], '16:9': [1280, 720], '1:1': [720, 720] };

function mediaEvent(media, event, signal, milliseconds = 12_000) {
  return new Promise((resolve, reject) => {
    signal.throwIfAborted();
    const timeout = setTimeout(() => failure(new Error('Le navigateur ne répond plus pendant la lecture.')), milliseconds);
    function unsubscribe() {
      clearTimeout(timeout);
      signal.removeEventListener('abort', aborted);
      media.removeEventListener(event, complete);
      media.removeEventListener('error', failed);
    }
    function failure(error) { unsubscribe(); reject(error); }
    function complete() { unsubscribe(); resolve(); }
    function failed() { failure(new Error('Le navigateur ne peut pas lire ce média.')); }
    function aborted() { failure(signal.reason); }
    signal.addEventListener('abort', aborted, { once: true });
    media.addEventListener(event, complete, { once: true });
    media.addEventListener('error', failed, { once: true });
  });
}

function mediaElement(type, file, cleanup) {
  const element = document.createElement(type);
  const url = URL.createObjectURL(file);
  element.preload = 'metadata';
  if (type === 'video') element.playsInline = true;
  cleanup.push(() => {
    element.pause();
    element.removeAttribute('src');
    element.load();
    URL.revokeObjectURL(url);
  });
  return { element, url };
}

async function startLoading(item, signal) {
  const metadata = mediaEvent(item.element, 'loadedmetadata', signal);
  item.element.src = item.url;
  await metadata;
  if (!Number.isFinite(item.element.duration) || item.element.duration <= 0) {
    throw new Error('Impossible de lire la durée de ce média.');
  }
}

function contain(context, video, width, height) {
  const scale = Math.min(width / video.videoWidth, height / video.videoHeight);
  const w = Math.round(video.videoWidth * scale);
  const h = Math.round(video.videoHeight * scale);
  context.fillStyle = '#000';
  context.fillRect(0, 0, width, height);
  context.drawImage(video, (width - w) / 2, (height - h) / 2, w, h);
}

function recorderType(audio) {
  const avc = 'video/mp4;codecs=avc1.42001f';
  const formats = audio
    ? [[avc + ',mp4a.40.2', 'AAC'], [avc + ',opus', 'Opus']]
    : [[avc, 'sans son']];
  const supported = formats.find(([mime]) => MediaRecorder.isTypeSupported(mime));
  if (!supported) throw new Error('Cet appareil ne propose pas l’encodage MP4 demandé dans ce navigateur.');
  return supported;
}

function record(stream, mimeType) {
  const recorder = new MediaRecorder(stream, { mimeType, videoBitsPerSecond: 2_500_000, audioBitsPerSecond: 160_000 });
  const chunks = [];
  let failed = false;
  const finished = new Promise((resolve, reject) => {
    recorder.ondataavailable = ({ data }) => { if (data.size) chunks.push(data); };
    recorder.onstop = () => resolve(new Blob(chunks, { type: 'video/mp4' }));
    recorder.onerror = ({ error }) => { failed = true; reject(error); };
  });
  // Recording may fail while the playback loop still awaits its current clip.
  finished.catch(() => {});
  return { recorder, finished, failed: () => failed };
}

export async function exportMontage({ clips, soundtrack, musicOffset, ratio, signal, progress }) {
  if (!globalThis.MediaRecorder || !HTMLCanvasElement.prototype.captureStream) {
    throw new Error('Le montage MP4 nécessite un navigateur compatible avec l’enregistrement vidéo.');
  }
  if (!clips.length) throw new Error('Ajoute au moins une vidéo au montage.');
  const cleanup = [];
  let recorder;
  let animation = 0;
  try {
    const sound = soundtrack !== 'mute';
    const [mimeType, audioCodec] = recorderType(sound);
    const audio = sound ? new AudioContext() : null;
    if (audio) cleanup.push(() => { audio.close().catch(() => {}); });
    const destination = audio?.createMediaStreamDestination();
    if (audio) await audio.resume();
    signal.throwIfAborted();

    const sources = clips.map(file => mediaElement('video', file, cleanup));
    let total = 0;
    for (const source of sources) {
      await startLoading(source, signal);
      total += source.element.duration;
      // Leave only the metadata resident until this clip is needed.
      source.element.removeAttribute('src');
      source.element.load();
    }
    if (total > MAX_DURATION) throw new Error('Limite d’export local de 3 minutes par fichier.');

    let music;
    if (soundtrack && soundtrack !== 'mute') {
      const source = mediaElement('audio', soundtrack, cleanup);
      await startLoading(source, signal);
      music = source.element;
      if (musicOffset >= music.duration) throw new Error('Le départ musical se trouve après la fin du morceau.');
      if (musicOffset > 0) {
        const seeked = mediaEvent(music, 'seeked', signal);
        music.currentTime = musicOffset;
        await seeked;
      }
      audio.createMediaElementSource(music).connect(destination);
    }

    const canvas = document.createElement('canvas');
    [canvas.width, canvas.height] = ratios[ratio];
    const context = canvas.getContext('2d', { alpha: false });
    if (!context) throw new Error('Le rendu vidéo est indisponible sur cet appareil.');
    const stream = canvas.captureStream(FPS);
    cleanup.push(() => stream.getTracks().forEach(track => track.stop()));
    if (destination) {
      for (const track of destination.stream.getAudioTracks()) stream.addTrack(track);
    }

    let elapsed = 0;
    let recording;
    for (const source of sources) {
      signal.throwIfAborted();
      const video = source.element;
      video.muted = !sound || !!music;
      const frameReady = mediaEvent(video, 'loadeddata', signal);
      video.preload = 'auto';
      video.src = source.url;
      await frameReady;
      if (destination && !music) {
        const node = audio.createMediaElementSource(video);
        node.connect(destination);
        cleanup.push(() => node.disconnect());
      }
      contain(context, video, canvas.width, canvas.height);
      if (!recording) {
        recording = record(stream, mimeType);
        recorder = recording.recorder;
        recorder.start(300);
        if (music) await music.play();
      }
      const ended = mediaEvent(video, 'ended', signal, (video.duration + 12) * 1000);
      ended.catch(() => {});
      await video.play();
      const interval = 1000 / FPS;
      let nextPaint = 0;
      function paint(now) {
        if (now >= nextPaint) {
          contain(context, video, canvas.width, canvas.height);
          progress(Math.min(99, Math.round(100 * (elapsed + video.currentTime) / total)));
          nextPaint += interval * (Math.floor((now - nextPaint) / interval) + 1);
        }
        animation = requestAnimationFrame(paint);
      }
      animation = requestAnimationFrame(paint);
      await ended;
      cancelAnimationFrame(animation);
      if (recording.failed()) await recording.finished;
      elapsed += video.duration;
      video.removeAttribute('src');
      video.load();
    }
    music?.pause();
    recorder.stop();
    const file = await recording.finished;
    signal.throwIfAborted();
    if (!file.size) throw new Error('Le navigateur a produit un fichier vidéo vide.');
    return { file, audioCodec };
  } finally {
    cancelAnimationFrame(animation);
    if (recorder && recorder.state !== 'inactive') recorder.stop();
    for (const dispose of cleanup.reverse()) dispose();
  }
}
