# Agents

Instructions for AI coding agents working in this repo.

## Agent skills

### Issue tracker

Issues are tracked as local markdown files under `.scratch/<feature-slug>/`. See `docs/agents/issue-tracker.md`.

### Triage labels

Default five-role triage vocabulary: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

single-context: one `GLOSSARY.md` at the repo root, ADRs in `docs/adr/`. See `docs/agents/domain.md`.

## Task completion workflow

Every time a task is finished, do both of the following:

1. **Update the handoff doc** `docs/handoff_YYYY-MM-DD.md`: progress overview, deliverables, verification evidence (test command + counts), deviations/red-line self-check, and next steps.
2. **Commit and push** the task changes to the tracked remote branch (`git add <task files>`; never stage historical untracked files such as `docs/gemini-mermaid.svg`), e.g. `feat(<scope>): <summary> [T<n>]`, then `git push`.
