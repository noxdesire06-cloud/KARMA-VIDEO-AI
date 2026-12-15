"""Bounded orchestration; execution and verification are injected by the host."""
from time import monotonic
from project_lock import project_lock, ProjectBusy


def run_mission(supervisor, project, execute, verify, max_steps=12, seconds=60):
    try:
        with project_lock(supervisor.path, project):
            return _run_locked(supervisor, project, execute, verify, max_steps, seconds)
    except ProjectBusy:
        return {'status': 'busy', 'completed': []}


def _run_locked(supervisor, project, execute, verify, max_steps=12, seconds=60):
    if max_steps < 1 or seconds <= 0:
        raise ValueError('positive limits required')
    deadline = monotonic() + seconds
    completed = []
    while len(completed) < max_steps and monotonic() < deadline:
        task = supervisor.next_instruction(project)
        if task is None:
            return {'status': 'complete', 'completed': completed}
        try:
            evidence = execute(task)
            if not evidence or not supervisor.advance(project, task['stage'], evidence, verify):
                return {'status': 'blocked', 'completed': completed, 'next': task}
        except Exception as exc:
            return {'status': 'blocked', 'completed': completed, 'next': task, 'error_type': type(exc).__name__}
        completed.append(task['stage'])
    task = supervisor.next_instruction(project)
    return {'status': 'complete' if task is None else 'checkpoint', 'completed': completed, 'next': task}
