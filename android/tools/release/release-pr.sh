#!/usr/bin/env bash
# Ask for a release: open the pull request that publishes <version>.
#
#   mise run release-pr <version>
#
# A release is a pull request into the protected branch `release`, from a branch
# `release-candidate/<version>` cut from origin/main. Merging it is the release; a workflow then
# builds, signs, tags v<version> and publishes. Every refusal below happens before anything is
# created on GitHub.
set -euo pipefail

usage="usage: mise run release-pr <version>   (MAJOR.MINOR.PATCH, for example 0.2.0)"
gradle_file="android/app/build.gradle.kts"

fail() {
  echo "release-pr: $*" >&2
  exit 1
}

# MAJOR.MINOR.PATCH, no leading zeros, major up to 99999 (as in Versions.codeOf), minor and patch
# up to 99, above 0.0.0.
valid_version() {
  [[ "$1" =~ ^(0|[1-9][0-9]{0,4})\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)$ ]] || return 1
  [[ "$1" != "0.0.0" ]]
}

# The comparable number of a valid version, as in Versions in android/app/build.gradle.kts.
number_of() {
  local major minor patch
  IFS=. read -r major minor patch <<<"$1"
  echo $((major * 10000 + minor * 100 + patch))
}

# 1. One argument, a valid version.
[ "$#" -eq 1 ] || fail "$usage"
version="$1"
valid_version "$version" || fail "'$version' is not a version. $usage"
number="$(number_of "$version")"
branch="release-candidate/$version"

# 2. Bring in main and release. The tags are not fetched: step 4 reads them with ls-remote.
git fetch --quiet origin main release || fail "could not fetch main and release from origin."

# 3. The version on origin/main must be the one asked for.
on_main="$(git show "origin/main:$gradle_file" 2>/dev/null |
  sed -n 's/^val appVersion = "\([^"]*\)".*/\1/p' | head -n 1)"
[ -n "$on_main" ] || fail "found no appVersion in $gradle_file on origin/main."
[ "$on_main" = "$version" ] ||
  fail "origin/main has $on_main, not $version: raise appVersion on main first."

# 4. The version must be above every tag on the remote.
tags="$(git ls-remote --tags origin 'refs/tags/v*' | awk '{print $2}' | grep -v '\^{}$' || true)"
while IFS= read -r ref; do
  [ -n "$ref" ] || continue
  tag="${ref#refs/tags/}"
  valid_version "${tag#v}" && [[ "$tag" == v* ]] ||
    fail "the tag '$tag' on origin is not vMAJOR.MINOR.PATCH; remove or rename it first."
  [ "$tag" != "v$version" ] || fail "the tag v$version exists already."
  [ "$(number_of "${tag#v}")" -lt "$number" ] ||
    fail "the tag $tag is not below $version: a release must be above the last one."
done <<<"$tags"

# 5. The candidate branch must not exist.
[ -z "$(git ls-remote --heads origin "refs/heads/$branch")" ] ||
  fail "the branch $branch exists on origin already; remove it or open its pull request by hand."

# 6. The repository, as GitHub names it.
repo="$(gh repo view --json nameWithOwner --jq .nameWithOwner)"
[ -n "$repo" ] || fail "could not find the name of the repository."

# 7. No other pull request into release may be open.
open_prs="$(gh pr list --repo "$repo" --base release --state open --json number,url \
  --jq '.[] | "#\(.number) \(.url)"')"
[ -z "$open_prs" ] ||
  fail "a pull request into release is open already: $(head -n 1 <<<"$open_prs")"

# 8. Create the branch through GitHub's API, at the commit of origin/main.
sha="$(git rev-parse origin/main)"
gh api --method POST "repos/$repo/git/refs" \
  -f ref="refs/heads/$branch" -f sha="$sha" >/dev/null ||
  fail "could not create the branch $branch."

# 9. The pull request text. Its visible part is what the release notes become: the workflow
# removes the HTML comment, which holds what is only for the reviewer.
body="$(mktemp)"
trap 'rm -f "$body"' EXIT
if [[ "$version" == 0.* ]]; then
  summary="Tidal Watch $version, an alpha for trying out."
else
  summary="Tidal Watch $version."
fi
# Three dots: what merging origin/main into release would change, not what release has besides.
workflows="$(git diff --name-only origin/release...origin/main -- .github)"
{
  echo "$summary"
  echo
  echo "## What is in it"
  echo
  git log --first-parent --reverse --format=%s origin/release..origin/main |
    sed -n 's/^Merge \(ALI-[0-9][0-9]*\): /- \1: /p'
  echo
  echo "<!--"
  echo "For the reviewer. This comment is removed from the release notes."
  echo
  echo "Merging this pull request publishes Tidal Watch $version."
  echo "The text above becomes the release notes users read: edit it into plain words for users,"
  echo "and keep to the product's wording rules (HANDOFF.md section 2) before merging."
  echo
  echo "Files under .github/ changed since the last release:"
  if [ -n "$workflows" ]; then
    sed 's/^/- /' <<<"$workflows"
  else
    echo "none"
  fi
  echo "Read any workflow change first: it runs with the release, on the branch release."
  echo "-->"
} >"$body"

# 10. Open the pull request.
if ! url="$(gh pr create --repo "$repo" --base release --head "$branch" \
  --title "Release $version" --body-file "$body")"; then
  echo "release-pr: the branch $branch was created on origin, but the pull request was not." >&2
  echo "Open the pull request by hand (base release, head $branch), or remove the branch:" >&2
  echo "  gh api --method DELETE repos/$repo/git/refs/heads/$branch" >&2
  exit 1
fi
echo "$url"
echo "The maintainer reviews and merges this pull request. Nothing is published until then."
