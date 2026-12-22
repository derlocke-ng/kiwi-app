#!/bin/sh
# tools/move-org.sh NEW: Kiwi's links and its documentation lead to github.com/NEW instead of the owner named in
# gradle.properties. The package name (io.github.derlocke_ng.kiwi) and the release key stay: docs/development.md.
set -eu
cd "$(dirname "$0")/.."
new=${1:?whose repositories, e.g. tools/move-org.sh kiwi-eco}
old=$(sed -n 's/^kiwi\.org=//p' gradle.properties)
sed -i "s/^kiwi\.org=.*/kiwi.org=$new/" gradle.properties
git grep -lz -e "github.com/$old/" -e "githubusercontent.com/$old/" -- ':!CLAUDE.md' ':!app/src/test' |
    xargs -0 sed -i "s#github\.com/$old/#github.com/$new/#g; s#githubusercontent\.com/$old/#githubusercontent.com/$new/#g"
git --no-pager diff --stat
echo "Left, on purpose (the package name, credits, made-up answers in the tests):"
git --no-pager grep -c "$old" || true
