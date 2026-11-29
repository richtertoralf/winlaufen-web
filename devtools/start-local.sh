#!/usr/bin/env bash
set -eu
script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)
"$script_dir/component.sh" start live-server
if ! "$script_dir/component.sh" start bridge; then
  "$script_dir/component.sh" stop live-server
  exit 1
fi

# Wie der Installer bei All-in-One: Die lokale Bridge hat beim Start ihren eigenen
# Schlüssel angelegt; ihn hier am lokalen Live Server freigeben (#14). Danach
# verbindet sie sich beim nächsten Versuch, nach höchstens etwa zehn Sekunden.
# shellcheck source=local-common.sh
source "$script_dir/local-common.sh"
config="$HOME/.winlaufen-web/config.properties"
approvals="$runtime_root/live-server-bridges"
for _ in $(seq 1 50); do [[ -f "$config" ]] && break; sleep .1; done
touch "$approvals"
for index in $(sed -n 's/^outputs\.\([0-9][0-9]*\)\.type=LOCAL$/\1/p' "$config" 2>/dev/null); do
  key=$(sed -n "s/^outputs\.$index\.secret=//p" "$config" | head -n 1)
  [[ -n "$key" ]] || continue
  hash=$(printf '%s' "$key" | sha256sum | cut -d' ' -f1)
  grep -q "^$hash " "$approvals" || printf '%s %s lokale Bridge (Entwicklung)\n' "$hash" \
    "$(printf '%s' "${hash:0:8}" | tr 'a-f' 'A-F' | sed 's/^\(....\)/\1-/')" >> "$approvals"
done

# Erstes Konto für Bridge Control (#56), wie der Installer; vorhandene Konten bleiben.
java -jar "$(component_jar bridge)" --create-initial-account || true
