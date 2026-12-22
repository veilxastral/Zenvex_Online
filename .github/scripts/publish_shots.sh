#!/usr/bin/env bash
# Ekran görüntülerini ayrı bir dala koyar (tek commit, geçmiş tutulmaz): telefondan GitHub'da açılıp bakılabilir.
# Kullanım: publish_shots.sh <klasör> <dal>
set -euo pipefail
src=$1 branch=$2
[ -d "$src" ] || { echo "görüntü yok: $src"; exit 0; }
tmp=$(mktemp -d)
(cd "$src" && find . -type f \( -name '*.png' -o -name 'summary.txt' -o -name 'rapor.txt' \) -print0 | xargs -0 -r cp --parents -t "$tmp")
cd "$tmp"
{ echo "# $branch"; echo; echo "Derleme: ${GITHUB_SHA:-}"; echo; find . -name '*.png' | sort | while read -r f; do echo "- [${f#./}](<${f#./}>)"; done; } > README.md
git init -q -b "$branch"
git -c user.name="zenvex-ci" -c user.email="zenvex-ci@users.noreply.github.com" add -A
git -c user.name="zenvex-ci" -c user.email="zenvex-ci@users.noreply.github.com" commit -qm "Ekran görüntüleri (${GITHUB_SHA:0:7})"
git push -q --force "https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}.git" "$branch"
