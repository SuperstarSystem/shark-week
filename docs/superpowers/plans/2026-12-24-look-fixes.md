# Fixes to how it looks

**Linear:** ALI-6897
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6847, ALI-6888, ALI-6937
**Model:** opus/high
**Files:**
- android/**
- DESIGN.md

The plans of version 1 left follow-ups about how screens look. None of them holds up a
preview build.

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

## Build rules

Gradle through mise. **The emulator is one at a time:** ask the coordinator before the
emulator task.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass.

### Task 2: Colours

- ALI-6807: Classic light: bring the four low-contrast pairs up to 4.5 to 1
- ALI-6784: With a red wallpaper, the shark-week fill looks like a flow shade

ALI-6807 removes the four contrast exceptions from the test; none may remain. Many
pictures change: re-record them and look at each.

### Task 3: Layout

- ALI-6773: First frame of a cold start: the header overlaps the status card
- ALI-6785: The keyboard covers the bottom edge of "Add your own" in Settings
- ALI-6861: The open model menu hides the sentence under it, and floats off its field after turning the phone

ALI-6773 does not show in unit tests: a recording of a cold start on the emulator before
and after is its proof, and the emulator may be used in this task (ask the coordinator).

### Task 4: On an emulator

On `tidalwatch-pixel10-api37`, then `tidalwatch-pixel6-api36`, with made-up logs: try by
hand each change above that can be seen or felt, and say for each issue what was tried.
Screenshots of every changed screen on this plan's issue.

### Task 5: Review and merge

- Run the `swarm:converge` agent, the merge review in `CLAUDE.md`, and the screenshot
  review. Close each issue with a line on what was done.
- `DONE` message: each issue and its outcome; anything left open and why; "check by
  hand" for what needs a real phone.
