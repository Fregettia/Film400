#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

src=app/src/main/java/studio/film400
out=$(mktemp -d)
trap 'rm -rf -- "$out"' EXIT

javac -encoding UTF-8 -d "$out" \
  "$src"/{Bayer,Controls,Creative,StampDate,Superellipse,Planar420}.java \
  "$src"/{Emulsion,Grade,Lut,Negative,Optics,Tiff16}.java \
  checks/*.java

for source in checks/*Test.java; do
  test_name=$(basename "$source" .java)
  java -ea -cp "$out" "studio.film400.$test_name"
done
