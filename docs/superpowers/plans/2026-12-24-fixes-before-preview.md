# Fixes before the first preview goes to a phone

**Linear:** ALI-6888
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6847
**Model:** opus/high
**Files:**
- android/**
- DESIGN.md

The plans of version 1 left follow-ups. These are the ones that touch privacy, the user's
data, what the app says, or trust in the checks. They are done before a preview build is
put on a real phone (`android/INSTALLING.md`, from ALI-6847).

Each issue named below is its own small spec: read it and every comment on it before
starting its task. Where a comment says "Decided by the planner" or "The maintainer said",
that is the decision; do not reopen it. `CLAUDE.md`: the web app is a prototype and a
reference. This plan adds no feature.

## Goal

Every issue below is closed with what was done, or, where it turns out wrong or already
done, closed with the reason. `mise run check` passes after every task.

## Rules for every task

- One commit or a few per issue, naming the issue.
- A fix has a test that fails without it. A wording change re-records its pictures, and
  every screenshot test goes through `captureGuarded`.
- New or changed sentences go in `strings.xml` with a note for translators
  (`android/TRANSLATING.md`), and the never-show list applies.
- A change to a decision goes into `DESIGN.md` in the same commit; a change to a rule
  into `android/CONSTRAINTS.md`. The bar is never lowered to get to green.
- No new library and no new permission. If an issue seems to need one, stop and tell the
  planner.
- If an issue is bigger than it reads (more than about a day), do the rest of the plan,
  leave that issue open with a comment saying what you found, and list it in `DONE`.
- **The preview build exists now** (ALI-6847): after the last task, build it
  (`mise run preview`) and check it starts, since several of these touch resources the
  shrinker reads.

## Build rules

Gradle through mise. **The emulator is one at a time:** ask the coordinator before the
emulator task.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass.

### Task 2: Tests that fail only on GitHub

- ALI-6859: A test that fails now and then on GitHub: LogViewModelTest, "the note splashes when the day is logged"

Both tests named there passed on this machine, so ordinary runs prove little. For each,
name the cause in the commit message. Prove the fix by running the `:app` unit tests ten
times with `--rerun` and with the CPU cores limited (for example `taskset -c 0,1`), which
is nearer to GitHub's runner. No retry, and no longer timeout as the fix. After the merge,
look at the GitHub run and say in `DONE` what it did.

### Task 3: The shipped libraries

- ALI-6860: Ship an OpenTelemetry API without a known vulnerability

`mise run deps` afterwards; the dependency list changes on purpose.

### Task 4: The lock

- ALI-6884: App lock: logs restored by the phone's own backup come back without the lock
- ALI-6885: App lock: small things left from the reviews

ALI-6884: the decision, the life of the mark and both sentences are in the planner's
comments. From ALI-6885 only its first two points (someone else setting a PIN of their
own, and a save place or folder picked before the lock being used after it); leave the
issue open for the rest, with a comment.

### Task 5: What the app says

- ALI-6855: "Nothing is uploaded" is no longer always true
- ALI-6856: Say it when a save fails
- ALI-6771: What the app says when a save or a read fails
- ALI-6857: Reads of the logs inside the queue of saves should fail, not wait
- ALI-6775: Wording guard: which further words go on the never-show list

ALI-6855: the corrected sentence is in the planner's last comment. ALI-6856, ALI-6771 and
ALI-6857 are one change; ALI-6771's last comment says where each sentence shows and that a
failed save and a failed read are told apart.

### Task 6: Logs, dates and backups

- ALI-6769: A very long note makes the whole log unreadable
- ALI-6738: Backup reader: report or document what it drops silently
- ALI-6772: Date fields show no year
- ALI-6782: A double tap on "Add" in the range sheet can save a second shark week
- ALI-6858: Automatic backups: two rare gaps

ALI-6769 and ALI-6738 share the backup reader and its notes; their decisions are in the
planner's comments. From ALI-6858 only its second point (a half-written backup file left
after "Delete everything"); leave the issue open for the rest, with a comment.

### Task 7: On an emulator

On `tidalwatch-pixel10-api37`, then `tidalwatch-pixel6-api36`, with made-up logs: try by
hand each change above that can be seen or felt, and say for each issue what was tried.
Screenshots of every changed screen on this plan's issue.

### Task 8: Review and merge

- Run the `swarm:converge` agent, the merge review in `CLAUDE.md`, and the screenshot
  review. Close each issue with a line on what was done.
- `DONE` message: each issue and its outcome; anything left open and why; "check by
  hand" for what needs a real phone.
