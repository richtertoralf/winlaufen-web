# shellcheck shell=bash disable=SC2034
# Eigene Dateien von WinLaufen Web unter Linux und ihr Entfernen (#33, #15).
# Wird von uninstall.sh und winlaufen-web eingebunden; erwartet staged() und
# WINLAUFEN_PRODUCT_NAME.

# Was die Anwendung in ihren Verzeichnissen anlegt (#33): Installer, Bridge, Live
# Server und winlaufen-web. Die *.tmp-Muster sind die Zwischendateien der
# atomaren Schreibvorgänge (Files.createTempFile mit Präfix und Zufallszahl).
OWN_CONFIG_FILES=(bridge.properties live-server.env live-server-bridges bridge-control-users
    'bridge-control-users.defekt-*' startlist.properties
    'config[0-9]*.tmp' 'startlist[0-9]*.tmp' '.accounts[0-9]*.tmp' '.bridges[0-9]*.tmp')
OWN_STATE_FILES=(live-server-pending '.pending[0-9]*.tmp')
# Rohdatenaufzeichnung der Bridge (#26) im Unterverzeichnis recordings des Zustands.
# Die Dateien enthalten Teilnehmerdaten aus WinLaufen; --purge entfernt sie mit.
OWN_RECORDING_FILES=('winlaufen-*.bin' 'winlaufen-*.times')

# Entfernt nur nachweislich eigene Dateien. Fremde Dateien, symbolische Links und
# Unterverzeichnisse bleiben und werden genannt; das Verzeichnis selbst fällt nur,
# wenn danach nichts mehr darin liegt.
purge_dir() {
    local dir=$1 path pattern file kept=()
    shift
    path=$(staged "$dir")
    if [[ -L "$path" ]]; then
        echo "  BEIBEHALTEN: $dir ist ein symbolischer Link; nichts darin entfernt"
        return 0
    fi
    [[ -d "$path" ]] || return 0
    for pattern in "$@"; do
        for file in "$path"/$pattern; do
            [[ -e "$file" || -L "$file" ]] || continue
            if [[ -f "$file" && ! -L "$file" ]]; then
                rm -f -- "$file"
                echo "  entfernt: $dir/$(basename -- "$file")"
            fi
        done
    done
    if rmdir -- "$path" 2>/dev/null; then
        echo "  entfernt: $dir"
        return 0
    fi
    while IFS= read -r -d '' file; do kept+=("$(basename -- "$file")"); done \
        < <(find "$path" -mindepth 1 -maxdepth 1 -print0 | sort -z)
    echo "  BEIBEHALTEN: $dir enthält Dateien, die nicht von $WINLAUFEN_PRODUCT_NAME stammen:"
    printf '    %s\n' "${kept[@]}"
}

# Instanzen des Live Servers (#15): je Wettkampf ein Dienst aus der Vorlage
# winlaufen-live-server@.service; der Name ist zugleich die Channel-ID und ein
# gültiger systemd-Instanzname und DNS-Name.
INSTANCE_TEMPLATE="winlaufen-live-server@.service"
INSTANCE_NAME_PATTERN='^[a-z0-9][a-z0-9-]{0,62}$'

instance_unit() { printf 'winlaufen-live-server@%s.service' "$1"; }

# Namen der eingerichteten Instanzen, alphabetisch. Eine Instanz ist ein
# Verzeichnis unter $CONFIG_DIR/instances mit gültigem Namen.
instance_names() {
    local dir name
    for dir in "$(staged "$CONFIG_DIR/instances")"/*/; do
        [[ -d "$dir" && ! -L "${dir%/}" ]] || continue
        name=$(basename -- "$dir")
        [[ "$name" =~ $INSTANCE_NAME_PATTERN ]] && printf '%s\n' "$name"
    done
    return 0
}
