#!/usr/bin/env bash
# Controlla la versione dell'app prima della build.
#
# Su un tag mobile-vX.Y la versione deve essere coerente e maggiore della
# precedente: altrimenti due release diverse finirebbero con lo stesso
# versionCode, e il telefono rifiuterebbe la seconda.
set -euo pipefail

gradle_file="app/build.gradle.kts"
ref="${GITHUB_REF_NAME:-}"

code="$(grep -oP 'versionCode\s*=\s*\K[0-9]+' "$gradle_file" | head -1 || true)"
name="$(grep -oP 'versionName\s*=\s*"\K[^"]+' "$gradle_file" | head -1 || true)"
if [ -z "$code" ] || [ -z "$name" ]; then
  echo "errore: versionCode o versionName non trovati in $gradle_file" >&2
  exit 1
fi
echo "versione nel codice: $name (versionCode $code)"

previous_tag="$(git tag --list 'mobile-v*' --sort=-v:refname | grep -vx "$ref" | head -1 || true)"
previous_code=""
if [ -n "$previous_tag" ]; then
  previous_code="$(git show "$previous_tag:$gradle_file" | grep -oP 'versionCode\s*=\s*\K[0-9]+' | head -1 || true)"
  echo "versione precedente: $previous_tag (versionCode ${previous_code:-?})"
fi

if [[ "$ref" =~ ^mobile-v([0-9]+\.[0-9]+)$ ]]; then
  expected="${BASH_REMATCH[1]}"
  if [ "$name" != "$expected" ]; then
    echo "errore: il tag $ref non corrisponde a versionName $name" >&2
    exit 1
  fi
  if [ -n "$previous_code" ] && [ "$code" -le "$previous_code" ]; then
    echo "errore: versionCode $code non è maggiore di $previous_code ($previous_tag)." >&2
    echo "Alza versionCode e versionName prima di creare il tag." >&2
    exit 1
  fi
  echo "tag valido: $ref"
else
  if [ -n "$previous_code" ] && [ "$code" -le "$previous_code" ]; then
    echo "attenzione: versionCode $code non è ancora maggiore di $previous_code; alzalo prima del prossimo tag."
  fi
fi
