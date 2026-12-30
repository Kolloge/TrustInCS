#!/bin/sh
set -eu
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1
unset GIT_AUTHOR_NAME GIT_AUTHOR_EMAIL GIT_COMMITTER_NAME GIT_COMMITTER_EMAIL
git init -q -b main "$work"
cd "$work"
git config --local user.name "Lab A"
git config --local user.email "a@example.invalid"
printf 'first\n' > note
git add note
printf 'second\n' > note
git commit -qm init
test "$(git show HEAD:note)" = first
test "$(cat note)" = second
git config --local user.name "Lab B"
git add note
git commit -qm update
test "$(git log -2 --format=%an)" = "$(printf 'Lab B\nLab A')"
git log -2 --format='%an %s'
