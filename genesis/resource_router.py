"""Deterministic routing; no network calls, quota bypass or paid fallback."""
from dataclasses import dataclass
from math import isfinite

@dataclass(frozen=True)
class Resource:
    name: str
    local: bool
    capabilities: frozenset
    quality: float
    seconds: float
    ram_bytes: int
    quota_remaining: int
    cost_eur: float
    authorized: bool = False
    healthy: bool = False

def choose(resources, capability, *, min_quality, available_ram, units=1,
           external_allowed=False, sensitive=False, offline=False):
    if units < 1 or available_ram < 0 or not 0 <= min_quality <= 1:
        raise ValueError("Invalid job requirements")
    candidates=[]
    for r in resources:
        if not r.authorized or not r.healthy or capability not in r.capabilities:
            continue
        if not all(isfinite(x) for x in (r.quality,r.seconds,r.cost_eur)):
            continue
        if r.cost_eur != 0 or r.quality < min_quality or r.seconds < 0:
            continue
        if r.quota_remaining < units:
            continue
        if r.local:
            if r.ram_bytes > available_ram:
                continue
        elif offline or sensitive or not external_allowed:
            continue
        candidates.append(r)
    if not candidates:
        return None
    # Prefer local if its estimated runtime is within 25% of fastest.
    fastest=min(r.seconds for r in candidates)
    return min(candidates,key=lambda r:(not (r.local and r.seconds <= fastest*1.25),r.seconds,-r.quality,r.name))
