#!/usr/bin/env bash
# Tests of release-pr.sh. Run from anywhere: bash android/tools/release/release-pr-test.sh
#
# Only `gh` is faked: a script first on PATH that logs its arguments and answers from files that
# each case sets up. Git is the real one, against a local bare repository standing in for GitHub's
# git: that is closer to the real thing than a fake git would be. No network is used.
set -uo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
script="$here/release-pr.sh"
root="$(mktemp -d)"
trap 'rm -rf "$root"' EXIT

passed=0
failed=0
case_dir=""
out=""
status=0

# A fresh setup: $case_dir/origin.git (bare), $case_dir/work (clone), $case_dir/bin/gh (fake).
setup() { # <version on main>
  case_dir="$(mktemp -d "$root/case.XXXXXX")"
  local seed="$case_dir/seed"
  git init -q --bare -b main "$case_dir/origin.git"
  git init -q -b main "$seed"
  git -C "$seed" config user.email t@example.invalid
  git -C "$seed" config user.name test
  git -C "$seed" config commit.gpgsign false
  mkdir -p "$seed/android/app"
  printf 'val appVersion = "%s"\n' "$1" >"$seed/android/app/build.gradle.kts"
  git -C "$seed" add .
  git -C "$seed" commit -q -m "start"
  git -C "$seed" branch release
  git -C "$seed" remote add origin "$case_dir/origin.git"
  git -C "$seed" push -q origin main release
  mkdir "$case_dir/bin"
  cat >"$case_dir/bin/gh" <<'FAKE'
#!/usr/bin/env bash
echo "gh $*" >>"$CASE_DIR/gh.log"
case "$1 $2" in
  "repo view") echo "Owner/repo" ;;
  "pr list") cat "$CASE_DIR/open-prs" 2>/dev/null || true ;;
  "api --method") : ;;
  "pr create")
    while [ "$#" -gt 0 ]; do
      [ "$1" = "--body-file" ] && cp "$2" "$CASE_DIR/body.md"
      shift
    done
    if [ -f "$CASE_DIR/create-fails" ]; then echo "boom" >&2; exit 1; fi
    echo "https://example.invalid/Owner/repo/pull/7"
    ;;
  *) echo "fake gh: unexpected: $*" >&2; exit 2 ;;
esac
FAKE
  chmod +x "$case_dir/bin/gh"
  : >"$case_dir/gh.log"
  git clone -q "$case_dir/origin.git" "$case_dir/work" 2>/dev/null
  git -C "$case_dir/work" config user.email t@example.invalid
  git -C "$case_dir/work" config user.name test
  git -C "$case_dir/work" config commit.gpgsign false
}

# A tag on the remote, on the commit that is main now.
remote_tag() {
  git -C "$case_dir/work" push -q origin "HEAD:refs/tags/$1"
}

# A merge commit on main with the given subject, pushed.
merge_commit() {
  local w="$case_dir/work" b="side-$RANDOM"
  git -C "$w" checkout -q -b "$b"
  echo "$b" >"$w/$b.txt"
  git -C "$w" add .
  git -C "$w" commit -q -m "work $b"
  git -C "$w" checkout -q main
  git -C "$w" merge -q --no-ff -m "$1" "$b"
  git -C "$w" push -q origin main
}

run() { # <args...>; runs in the work clone with the fake gh first on PATH
  out="$(cd "$case_dir/work" && CASE_DIR="$case_dir" PATH="$case_dir/bin:$PATH" bash "$script" "$@" 2>&1)"
  status=$?
}

created() { grep -Eq 'git/refs|pr create' "$case_dir/gh.log"; }


check_refusal() {
  local name="$1" text="$2" ok=1
  [ "$status" -ne 0 ] || ok=0
  grep -qF -- "$text" <<<"$out" || ok=0
  ! created || ok=0
  report "$name" "$ok"
}

report() {
  if [ "$2" = 1 ]; then
    passed=$((passed + 1))
    echo "ok    $1"
  else
    failed=$((failed + 1))
    echo "FAIL  $1"
    echo "      status=$status output: $out"
    sed 's/^/      gh: /' "$case_dir/gh.log"
  fi
}

# --- Refusals ---

setup 0.2.0
run
check_refusal "no argument" "usage"

for bad in 1.0 01.0.0 v1.0.0 0.0.0 1.100.0 100000.0.0; do
  setup 0.2.0
  run "$bad"
  check_refusal "malformed version $bad" "usage"
done

setup 0.1.0
run 0.2.0
check_refusal "origin/main has another version" "origin/main has 0.1.0, not 0.2.0"

setup 0.2.0
remote_tag v0.2.0
run 0.2.0
check_refusal "tag of this version exists" "v0.2.0 exists already"

setup 0.2.0
remote_tag v0.3.0
run 0.2.0
check_refusal "a higher tag exists" "v0.3.0 is not below"

setup 0.2.0
remote_tag v0.1.0
remote_tag "v0.2"
run 0.2.0
check_refusal "unparseable tag" "'v0.2' on origin is not vMAJOR.MINOR.PATCH"

setup 0.2.0
git -C "$case_dir/work" push -q origin HEAD:refs/heads/release-candidate/0.2.0
run 0.2.0
check_refusal "candidate branch exists" "release-candidate/0.2.0 exists on origin"

setup 0.2.0
echo "#4 https://example.invalid/Owner/repo/pull/4" >"$case_dir/open-prs"
run 0.2.0
check_refusal "another pull request into release is open" "pull/4"
# The fake answers whatever the arguments are, so the log must show what was asked.
ok=1
grep -q 'pr list .*--base release --state open' "$case_dir/gh.log" || ok=0
report "the open pull requests asked for are those into release" "$ok"

# --- Success ---

setup 0.2.0
remote_tag v0.1.0
merge_commit "Merge ALI-101: first plan"
merge_commit "Merge main into ALI-102"
merge_commit "Merge remote-tracking branch 'origin/main' into x"
merge_commit "Merge ALI-102: second plan, with: a colon"
mkdir -p "$case_dir/work/.github/workflows"
echo "name: x" >"$case_dir/work/.github/workflows/x.yml"
git -C "$case_dir/work" add .
git -C "$case_dir/work" commit -q -m "a workflow change"
git -C "$case_dir/work" push -q origin main
sha="$(git -C "$case_dir/work" rev-parse origin/main)"
run 0.2.0
ok=1
[ "$status" -eq 0 ] || ok=0
grep -qF "https://example.invalid/Owner/repo/pull/7" <<<"$out" || ok=0
[ "$(grep -c 'git/refs' "$case_dir/gh.log")" -eq 1 ] || ok=0
grep -q "api --method POST repos/Owner/repo/git/refs -f ref=refs/heads/release-candidate/0.2.0 -f sha=$sha" "$case_dir/gh.log" || ok=0
[ "$(grep -c 'pr create' "$case_dir/gh.log")" -eq 1 ] || ok=0
grep -q 'pr create --repo Owner/repo --base release --head release-candidate/0.2.0 --title Release 0.2.0' "$case_dir/gh.log" || ok=0
body="$case_dir/body.md"
[ "$(grep -c '^- ALI-' "$body")" -eq 2 ] || ok=0
[ "$(grep '^- ALI-' "$body" | head -n 1)" = "- ALI-101: first plan" ] || ok=0
[ "$(grep '^- ALI-' "$body" | tail -n 1)" = "- ALI-102: second plan, with: a colon" ] || ok=0
grep -q "Merge main\|remote-tracking" "$body" && ok=0
[ "$(head -n 1 "$body")" = "Tidal Watch 0.2.0, an alpha for trying out." ] || ok=0
# What is only for the reviewer is inside the one comment, which is the end of the text.
[ "$(grep -c '^<!--' "$body")" -eq 1 ] || ok=0
[ "$(tail -n 1 "$body")" = "-->" ] || ok=0
visible="$(perl -0pe 's/<!--.*?-->//gs' "$body")"
grep -q "publishes\|release notes\|workflow" <<<"$visible" && ok=0
sed -n '/^<!--/,$p' "$body" | grep -q "publishes Tidal Watch 0.2.0" || ok=0
sed -n '/^<!--/,$p' "$body" | grep -q "release notes users read" || ok=0
sed -n '/^<!--/,$p' "$body" | grep -qx -- "- .github/workflows/x.yml" || ok=0
report "success for 0.2.0 (branch, pull request, notes, alpha, workflow list)" "$ok"

setup 1.0.0
merge_commit "Merge ALI-9: a plan"
run 1.0.0
ok=1
[ "$status" -eq 0 ] || ok=0
[ "$(head -n 1 "$case_dir/body.md")" = "Tidal Watch 1.0.0." ] || ok=0
grep -q "alpha\|pre-release" "$case_dir/body.md" && ok=0
sed -n '/^<!--/,$p' "$case_dir/body.md" | grep -qx "none" || ok=0
report "success for 1.0.0 (not an alpha, no workflow change)" "$ok"

# --- The pull request fails after the branch was made ---

setup 0.2.0
touch "$case_dir/create-fails"
run 0.2.0
ok=1
[ "$status" -ne 0 ] || ok=0
grep -qF "the branch release-candidate/0.2.0 was created" <<<"$out" || ok=0
[ "$(grep -c 'git/refs' "$case_dir/gh.log")" -eq 1 ] || ok=0
report "pull request fails after the branch exists" "$ok"

echo
echo "release-pr tests: $passed passed, $failed failed"
[ "$failed" -eq 0 ]
