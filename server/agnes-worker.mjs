const PROVIDER = 'https://apihub.agnes-ai.com';
const MODEL = 'agnes-video-2.5-flash';
const API = '/api/agnes/';
const encoder = new TextEncoder();
const jobId = /^[a-zA-Z0-9_-]{1,160}$/;
const jpegPrefix = 'data:image/jpeg;base64,';

function firstFrame(value) {
  if (typeof value !== 'string') return;
  if (value.startsWith(jpegPrefix) && value.length <= 2_000_000) {
    const encoded = value.slice(jpegPrefix.length);
    if (encoded.startsWith('/9j/') && encoded.length % 4 === 0 && /^[A-Za-z0-9+/]+={0,2}$/.test(encoded)) {
      return value;
    }
  }
  if (value.length <= 4000) return httpsUrl(value);
}

class HttpError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

function json(data, status = 200) {
  return Response.json(data, { status, headers: { 'cache-control': 'no-store', 'x-content-type-options': 'nosniff' } });
}

function authorization(env) {
  const credential = typeof env.AGNES_API_KEY === 'string' ? env.AGNES_API_KEY.trim() : '';
  const until = Date.parse(env.AGNES_ZERO_COST_UNTIL ?? '');
  // An operator may set this only after Agnès confirms a provider-enforced zero-charge restriction.
  const billingConfirmed = env.AGNES_BILLING_GUARD === 'provider-enforced-zero' && until > Date.now();
  return { credential, billingConfirmed };
}

function httpsUrl(value) {
  try {
    const url = new URL(value);
    if (url.protocol === 'https:' && !url.username && !url.password) return url.href;
  } catch { /* The caller reports the invalid URL. */ }
}

async function agnes(path, credential, payload) {
  if (!/^[\x21-\x7e]+$/.test(credential)) {
    throw new HttpError(503, 'Le secret Agnès doit contenir seulement la clé, sans espace ni préfixe.');
  }
  const headers = { Authorization: 'Bearer ' + credential, Accept: 'application/json' };
  const options = { headers, redirect: 'manual', signal: AbortSignal.timeout(20_000) };
  if (payload) {
    headers['Content-Type'] = 'application/json';
    options.method = 'POST';
    options.body = JSON.stringify(payload);
  }
  let response;
  try {
    response = await fetch(PROVIDER + path, options);
  } catch (error) {
    // Use fixed categories only: native errors can contain private details.
    const message = String(error?.message ?? '');
    const reason = error?.name === 'TimeoutError' || error?.name === 'AbortError' ? 'délai dépassé'
      : /not allowed|blocked|denied|allowlist|outbound|egress/i.test(message) ? 'accès sortant refusé'
      : /dns|resolve|ENOTFOUND/i.test(message) ? 'résolution DNS impossible'
      : /certificate|TLS|SSL/i.test(message) ? 'échec TLS'
      : 'connexion sortante interrompue';
    const detail = payload ? ' Vérifie les tâches dans Agnès avant tout autre envoi.' : '';
    throw new HttpError(502, 'Agnès n’a pas répondu (' + reason + ').' + detail);
  }
  if (response.status >= 300 && response.status < 400) {
    throw new HttpError(502, 'Agnès a renvoyé une redirection HTTP ' + response.status + '.');
  }
  if (!response.ok) {
    const status = response.status;
    if (path === '/v1/videos' && status === 503) {
      const failure = await response.json().catch(() => null);
      if ((failure?.error?.code ?? failure?.code) === 'video_queue_full') {
        throw new HttpError(503, 'La file vidéo Flash d’Agnès est pleine. Réessaie dans quelques minutes.');
      }
    }
    throw new HttpError(status >= 400 && status < 500 ? status : 502, `Agnès a répondu HTTP ${status}.`);
  }
  try {
    const value = await response.json();
    if (value && !Array.isArray(value) && typeof value === 'object' && !value.error) return value;
  } catch { /* Avoid returning upstream content, which can include private details. */ }
  throw new HttpError(502, 'Réponse Agnès illisible.');
}

async function body(request, requestUrl) {
  if (request.headers.get('Origin') !== requestUrl.origin) {
    throw new HttpError(403, 'Utilise le relais depuis le studio.');
  }
  if (request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase() !== 'application/json') {
    throw new HttpError(415, 'Requête JSON attendue.');
  }
  // Enforce the limit on the stream, including when Content-Length is absent.
  const reader = request.body?.getReader();
  if (!reader) throw new HttpError(400, 'Requête JSON manquante.');
  const limit = requestUrl.pathname === API + 'videos' ? 2_050_000 : 16_384;
  const bytes = new Uint8Array(limit);
  let length = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (length + value.byteLength > bytes.byteLength) {
        await reader.cancel();
        throw new HttpError(413, 'Photo ou description trop volumineuse.');
      }
      bytes.set(value, length);
      length += value.byteLength;
    }
  } finally {
    reader.releaseLock();
  }
  try {
    const value = JSON.parse(new TextDecoder().decode(bytes.subarray(0, length)));
    if (value && !Array.isArray(value) && typeof value === 'object') return value;
  } catch { /* Report a consistent client error. */ }
  throw new HttpError(400, 'Requête JSON invalide.');
}

async function receiptKey(credential) {
  return crypto.subtle.importKey('raw', encoder.encode(credential), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign', 'verify']);
}

function hex(bytes) {
  return Array.from(new Uint8Array(bytes), byte => byte.toString(16).padStart(2, '0')).join('');
}

async function signReceipt(id, credential) {
  const claims = id + '.' + (Math.floor(Date.now() / 1000) + 86_400);
  const mac = await crypto.subtle.sign('HMAC', await receiptKey(credential), encoder.encode(claims));
  return claims + '.' + hex(mac);
}

async function readReceipt(token, credential) {
  if (typeof token !== 'string' || token.length > 240) throw new HttpError(400, 'Reçu de tâche invalide.');
  const [id, expires, signature, extra] = token.split('.');
  if (extra !== undefined || !jobId.test(id) || !/^\d{10}$/.test(expires) ||
      Number(expires) <= Date.now() / 1000 || !/^[a-f0-9]{64}$/.test(signature)) {
    throw new HttpError(400, 'Reçu de tâche invalide ou expiré.');
  }
  const bytes = Uint8Array.from(signature.match(/../g), byte => Number.parseInt(byte, 16));
  if (!await crypto.subtle.verify('HMAC', await receiptKey(credential), bytes, encoder.encode(id + '.' + expires))) {
    throw new HttpError(400, 'Reçu de tâche invalide.');
  }
  return id;
}

async function relay(request, env, url) {
  const endpoint = url.pathname.slice(API.length);
  const { credential, billingConfirmed } = authorization(env);
  if (endpoint === 'status' && request.method === 'GET') {
    return json({ model: MODEL, configured: !!credential, generationEnabled: !!credential && billingConfirmed });
  }
  if (!['access:GET', 'videos:POST', 'result:POST'].includes(endpoint + ':' + request.method)) {
    throw new HttpError(404, 'Route du relais inconnue.');
  }
  if (!credential) throw new HttpError(503, 'Clé Agnès absente du serveur.');

  if (endpoint === 'access') {
    const result = await agnes('/v1/models', credential);
    if (!Array.isArray(result.data)) throw new HttpError(502, 'Catalogue Agnès illisible.');
    return json({ model: MODEL, available: result.data.some(item => item?.id === MODEL), generationEnabled: billingConfirmed });
  }
  if (endpoint === 'videos' && !billingConfirmed) {
    throw new HttpError(403, 'Génération verrouillée. Le tarif à 0 € avec blocage des débits doit être confirmé.');
  }
  const input = await body(request, url);
  if (endpoint === 'videos') {
    const prompt = typeof input.prompt === 'string' ? input.prompt.trim() : '';
    const photo = firstFrame(input.first_frame);
    const seconds = input.seconds === undefined ? '5' : String(input.seconds);
    const ratio = input.aspect_ratio ?? '9:16';
    if (!/^(?:[4-9]|1[0-2])$/.test(seconds) || !['9:16', '16:9', '1:1'].includes(ratio)) {
      throw new HttpError(400, 'Durée de 4 à 12 secondes et format 9:16, 16:9 ou 1:1 attendus.');
    }
    if (!prompt || prompt.length > 4000 || !photo) {
      throw new HttpError(400, 'Ajoute une description et une photo JPEG valide.');
    }
    const accepted = await agnes('/v1/videos', credential, {
      model: MODEL, mode: 'keyframe', seconds, size: '720P', aspect_ratio: ratio, n: 1, prompt, first_frame: photo,
    });
    if (typeof accepted.video_id !== 'string' || !jobId.test(accepted.video_id)) {
      throw new HttpError(502, 'Agnès n’a pas communiqué video_id. Vérifie ses tâches avant tout nouvel envoi.');
    }
    return json({ receipt: await signReceipt(accepted.video_id, credential) }, 202);
  }

  const id = await readReceipt(input.receipt, credential);
  const query = new URLSearchParams({ video_id: id, model_name: MODEL });
  const result = await agnes('/agnesapi?' + query, credential);
  if (result.status === 'completed') {
    const media = typeof result.url === 'string' && httpsUrl(result.url);
    if (!media) throw new HttpError(502, 'Le rendu Agnès est terminé sans URL HTTPS lisible.');
    return json({ state: 'completed', url: media });
  }
  if (['failed', 'canceled', 'cancelled', 'expired'].includes(result.status)) {
    return json({ state: 'failed' });
  }
  if (!['queued', 'pending', 'processing', 'in_progress', 'running'].includes(result.status)) {
    throw new HttpError(502, 'État de tâche Agnès inattendu.');
  }
  return json({ state: 'pending', progress: Number.isFinite(result.progress) ? result.progress : null });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname.startsWith(API)) {
      try {
        return await relay(request, env, url);
      } catch (error) {
        if (error instanceof HttpError) return json({ error: error.message }, error.status);
        return json({ error: 'Le relais Agnès n’a pas pu traiter la demande.' }, 500);
      }
    }
    if (!['GET', 'HEAD'].includes(request.method)) return new Response(null, { status: 405 });
    const asset = ASSETS[url.pathname === '/' ? '/index.html' : url.pathname];
    if (!Array.isArray(asset)) return new Response('Page introuvable.', { status: 404 });
    const [type, binary, data] = asset;
    const value = binary ? Uint8Array.from(atob(data), character => character.charCodeAt(0)) : data;
    return new Response(request.method === 'HEAD' ? null : value,
      { headers: { 'content-type': type, 'cache-control': 'no-cache', 'x-content-type-options': 'nosniff' } });
  },
};
