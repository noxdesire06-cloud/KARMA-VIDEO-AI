// Pure routing policy; adapters must supply verified capabilities and entitlements.
export function rankEngines(engines, request, device = {}) {
  return engines.filter(e =>
    e.available === true && e.zeroCostVerified === true &&
    e.capabilities?.includes(request.task) &&
    (e.local || (device.online === true && request.remoteConsent === true &&
      Number.isFinite(e.quotaRemaining) && e.quotaRemaining > 0)) &&
    (!e.local || (device.thermalSafe === true &&
      Number.isFinite(device.freeRamMB) && Number.isFinite(e.requiredRamMB) &&
      device.freeRamMB >= e.requiredRamMB)) &&
    Number.isFinite(e.quality) && e.quality >= (request.minQuality ?? 0) &&
    Number.isFinite(e.latencyMs) && e.latencyMs >= 0
  ).sort((a,b) => a.latencyMs-b.latencyMs ||
    b.quality-a.quality || Number(b.local)-Number(a.local) ||
    (a.energyEstimate ?? Infinity)-(b.energyEstimate ?? Infinity) ||
    a.id.localeCompare(b.id));
}
export function selectEngine(engines, request, device) {
  return rankEngines(engines, request, device)[0] ?? null;
}
