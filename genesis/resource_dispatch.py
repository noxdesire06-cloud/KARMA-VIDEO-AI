"""Portable dispatch core. Adapters are injected by the platform host."""
from resource_router import choose

class Unavailable(RuntimeError):
    """Adapter confirms it cannot accept the job."""

def dispatch(job, resources, adapters, ledger, validate, *, available_ram,
             external_allowed=False, offline=False):
    remaining=[r for r in resources if r.name in adapters]
    while remaining:
        r=choose(remaining,job["capability"],min_quality=job["min_quality"],
                 available_ram=available_ram,units=job["units"],
                 external_allowed=external_allowed,offline=offline,
                 sensitive=job.get("sensitive",False))
        if r is None:
            break
        remaining.remove(r)
        reservation=job["id"]+":"+r.name
        if not ledger.reserve(r.name,reservation,job["units"]):
            continue
        try:
            result=adapters[r.name](job)
            if validate(result,job):
                return {"provider":r.name,"result":result}
        except Unavailable:
            pass
        finally:
            ledger.settle(reservation)
    raise Unavailable("No authorized resource returned a validated result")
