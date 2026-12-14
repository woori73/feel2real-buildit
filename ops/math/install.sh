#!/usr/bin/env bash
# Install the matching KaTeX browser renderer, stylesheet and web fonts together.
set -euo pipefail
version=0.16.22
sha256=e9e0d167db3175481cbadaff38e8d90b130f6a3ddb451a47e43c577fd511f365
dest=${1:-"${XDG_DATA_HOME:-$HOME/.local/share}/f2r/katex-$version"}
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
curl --fail --location --retry 3 --silent --show-error \
  "https://registry.npmjs.org/katex/-/katex-$version.tgz" -o "$tmp/katex.tgz"
(cd "$tmp" && echo "$sha256  katex.tgz" | sha256sum --check --status)
tar -xzf "$tmp/katex.tgz" -C "$tmp" package/dist package/LICENSE
mkdir -p -- "$dest"
cp -R -- "$tmp/package/dist/." "$dest/"
cp -- "$tmp/package/LICENSE" "$dest/LICENSE"
printf '%s\n' "$dest"
