#!/usr/bin/env bash
# WinLaufen Web Setup für Linux (Debian, Ubuntu 24.04/26.04, Raspberry Pi OS).
#
# Der Installer fragt ausschließlich die Rolle (Installationsprofil) ab. Es werden zu
# keinem Zeitpunkt WinLaufen-Adressen, Target-Adressen, Hostnamen, URLs oder
# WSS-Ziele abgefragt: diese Werte gehören in die spätere Runtime-Konfiguration
# über Bridge Control.
#
#   sudo ./install.sh                       interaktive Auswahl der Rolle
#   sudo ./install.sh --profile all-in-one
#   sudo ./install.sh --profile bridge-only
#   sudo ./install.sh --profile presentation-node
#
# Testmodus ohne root und ohne systemd:
#   ./install.sh --profile all-in-one --staging-root /tmp/x --no-systemd
#
# In diesem Testmodus wird die Portpruefung des Rechners uebersprungen, weil nichts
# gestartet wird, das einen Port binden koennte. --check-ports erzwingt sie trotzdem;
# das braucht nur der Test, der die Preflight-Meldung selbst prueft.
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)
# shellcheck source=../common/dist-manifest.env
source "$script_dir/../common/dist-manifest.env"

PROFILE=""
STAGING_ROOT=""
USE_SYSTEMD=1
DIST_DIR=""
FORCE_PORT_CHECK=0
ASSUME_YES=0

INSTALL_PREFIX="/opt/winlaufen-web"
CONFIG_DIR="/etc/winlaufen-web"
STATE_DIR="/var/lib/winlaufen-web"
SERVICE_USER="winlaufen"
SERVICE_GROUP="winlaufen"
BRIDGE_UNIT="winlaufen-bridge.service"
LIVE_UNIT="winlaufen-live-server.service"
SYSTEMD_DIR="/etc/systemd/system"
CLI_LINK="/usr/local/bin/winlaufen-web"

usage() {
    sed -n '2,18p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
    exit "${1:-0}"
}

# Ungültige Aufrufe enden wie im Kommando winlaufen-web mit Exitcode 2.
option_value() {
    [[ $# -ge 2 && -n "$2" ]] || { echo "Option $1 braucht einen Wert." >&2; usage 2; }
}

while (($#)); do
    case "$1" in
        --profile) option_value "$@"; PROFILE=$2; shift 2 ;;
        --staging-root) option_value "$@"; STAGING_ROOT=$2; shift 2 ;;
        --no-systemd) USE_SYSTEMD=0; shift ;;
        --dist) option_value "$@"; DIST_DIR=$2; shift 2 ;;
        --check-ports) FORCE_PORT_CHECK=1; shift ;;
        --yes|-y) ASSUME_YES=1; shift ;;
        -h|--help) usage 0 ;;
        *) echo "Unbekannte Option: $1" >&2; usage 2 ;;
    esac
done

# ---------------------------------------------------------------- Hilfsmittel

fail() { echo "FEHLER: $*" >&2; exit 1; }
note() { printf '  %s\n' "$*"; }

# Alle Pfade laufen über staged(), damit der Installer ohne root in ein
# Testverzeichnis installieren kann. Ohne --staging-root ist es die Identität.
staged() { printf '%s' "${STAGING_ROOT}$1"; }

# shellcheck source=own-files.sh
source "$script_dir/own-files.sh"

systemd_operations_enabled() {
    ((USE_SYSTEMD)) || return 1
    [[ -z "$STAGING_ROOT" || "${WINLAUFEN_INSTALL_TEST_SYSTEMD:-0}" == "1" ]]
}

supported_platform() {
    [[ -r /etc/os-release ]] || return 1
    # shellcheck disable=SC1091
    . /etc/os-release
    case "${ID:-}:${VERSION_ID:-}" in
        debian:*|raspbian:*) return 0 ;;
        ubuntu:24.04|ubuntu:26.04) return 0 ;;
    esac
    case " ${ID_LIKE:-} " in
        *" debian "*) return 0 ;;
    esac
    return 1
}

detect_java() {
    # Bevorzugt eine mitgelieferte jlink-Runtime, sonst System-Java.
    if [[ -x "$DIST_DIR/runtime/bin/java" ]]; then
        printf '%s' "$INSTALL_PREFIX/runtime/bin/java"
        return 0
    fi
    local candidate
    candidate=$(command -v java 2>/dev/null) || return 1
    local major
    major=$("$candidate" -XshowSettings:properties -version 2>&1 \
        | sed -n 's/.*java\.specification\.version = \([0-9][0-9]*\).*/\1/p' | head -1)
    [[ -n "$major" ]] || return 1
    ((major >= WINLAUFEN_JAVA_RELEASE)) || return 1
    printf '%s' "$candidate"
}

local_addresses() {
    if command -v ip >/dev/null 2>&1; then
        ip -4 -o addr show scope global 2>/dev/null | awk '{split($4,a,"/"); print a[1]}'
    elif command -v hostname >/dev/null 2>&1; then
        hostname -I 2>/dev/null | tr ' ' '\n' | grep -v '^$' || true
    fi
}

active_firewalls() {
    [[ -z "$STAGING_ROOT" ]] || return 0
    if command -v ufw >/dev/null 2>&1 \
            && ufw status 2>/dev/null | grep -q '^Status: active'; then
        echo "UFW"
    fi
    if command -v firewall-cmd >/dev/null 2>&1 \
            && [[ "$(firewall-cmd --state 2>/dev/null || true)" == "running" ]]; then
        echo "firewalld"
    fi
    if systemctl is-active --quiet nftables.service 2>/dev/null; then
        echo "nftables"
    elif command -v nft >/dev/null 2>&1 \
            && [[ -n "$(nft list ruleset 2>/dev/null || true)" ]]; then
        echo "nftables (Regelsatz erkannt)"
    fi
}

show_firewall_notice() {
    local detected
    detected=$(active_firewalls | sort -u | paste -sd ', ' - || true)
    cat <<EOF

Firewall-Hinweis:
Der Linux-Installer hat keine Firewall aktiviert und keine Firewallregel
angelegt oder geändert.
EOF
    if [[ -n "$detected" ]]; then
        echo "Erkannte aktive lokale Firewall: $detected"
    else
        echo "Es wurde keine bekannte aktive lokale Firewall erkannt; externe Firewalls"
        echo "oder anderweitig verwaltete Regeln können trotzdem vorhanden sein."
    fi
    echo
    case "$PROFILE" in
        all-in-one)
            cat <<EOF
Eingehend für die vorgesehenen LAN-Clients erforderlich:
  TCP $WINLAUFEN_LIVE_HTTP_PORT – Web View / HTTP
  TCP $WINLAUFEN_LIVE_WS_PORT – Live WebSocket / Bridge Ingest
  TCP $WINLAUFEN_CONTROL_PORT – Bridge Control

Ausgehend:
  TCP $WINLAUFEN_SOURCE_PORT zum WinLaufen-PC
EOF
            ;;
        bridge-only)
            cat <<EOF
Eingehend für die vorgesehenen LAN-Clients erforderlich:
  TCP $WINLAUFEN_CONTROL_PORT – Bridge Control

Ausgehend:
  TCP $WINLAUFEN_SOURCE_PORT zum WinLaufen-PC
EOF
            ;;
        presentation-node)
            cat <<EOF
Eingehend für die vorgesehenen LAN-Clients erforderlich:
  TCP $WINLAUFEN_LIVE_HTTP_PORT – Web View / HTTP
  TCP $WINLAUFEN_LIVE_WS_PORT – Live WebSocket / Bridge Ingest
EOF
            ;;
    esac
    cat <<EOF

Falls eine lokale oder externe Firewall aktiv ist, müssen die oben genannten
Ports für die vorgesehenen LAN-Clients freigegeben werden. Ein lokaler Listener
belegt nicht, dass ein Port aus dem LAN oder Internet erreichbar ist.
EOF
}

listener_details=""
listener_pid=""
listener_process=""
listener_service=""

find_listener() {
    local port=$1 output=""
    listener_details=""
    listener_pid=""
    listener_process=""
    listener_service=""

    if command -v ss >/dev/null 2>&1; then
        output=$(ss -H -ltnp "sport = :$port" 2>/dev/null || true)
    elif command -v netstat >/dev/null 2>&1; then
        output=$(netstat -ltnp 2>/dev/null | awk -v suffix=":$port" \
            '$4 ~ suffix "$" { print }')
    else
        local hex_port
        printf -v hex_port '%04X' "$port"
        output=$(awk -v port="$hex_port" \
            'NR > 1 && $2 ~ (":" port "$") && $4 == "0A" { print }' \
            /proc/net/tcp /proc/net/tcp6 2>/dev/null || true)
    fi
    [[ -n "$output" ]] || return 1

    listener_details=$(printf '%s\n' "$output" | head -1)
    listener_pid=$(printf '%s\n' "$output" \
        | sed -nE 's/.*pid=([0-9]+).*/\1/p' | head -1)
    if [[ -n "$listener_pid" && -r "/proc/$listener_pid/comm" ]]; then
        IFS= read -r listener_process < "/proc/$listener_pid/comm" || true
    fi
    if [[ -n "$listener_pid" && -r "/proc/$listener_pid/cgroup" ]]; then
        listener_service=$(sed -nE 's#^.*/([^/]+\.service)(/.*)?$#\1#p' \
            "/proc/$listener_pid/cgroup" | head -1)
    fi
    return 0
}

own_unit_for_port() {
    case "$1" in
        "$WINLAUFEN_CONTROL_PORT") printf '%s' "$BRIDGE_UNIT" ;;
        "$WINLAUFEN_LIVE_HTTP_PORT"|"$WINLAUFEN_LIVE_WS_PORT") printf '%s' "$LIVE_UNIT" ;;
    esac
}

port_owned_by_existing_installation() {
    local port=$1 unit main_pid
    [[ -z "$STAGING_ROOT" ]] && ((USE_SYSTEMD)) || return 1
    unit=$(own_unit_for_port "$port")
    [[ -n "$unit" ]] || return 1
    systemctl is-active --quiet "$unit" 2>/dev/null || return 1

    # Ein lediglich aktiver WinLaufen-Web-Dienst genügt nicht: Der gefundene
    # Listener muss tatsächlich zu genau dieser Unit gehören. Sonst könnte ein
    # fremder Prozess bei einem beschädigten Reinstall versehentlich passieren.
    main_pid=$(systemctl show "$unit" --property=MainPID --value 2>/dev/null || true)
    [[ -n "$listener_pid" && "$listener_pid" == "$main_pid" ]] \
        || [[ -n "$listener_service" && "$listener_service" == "$unit" ]]
}

check_listener_port() {
    local port=$1 purpose=$2
    if ! find_listener "$port"; then
        return 0
    fi
    if port_owned_by_existing_installation "$port"; then
        note "TCP-Port $port wird von der bestehenden $WINLAUFEN_PRODUCT_NAME-Installation übernommen"
        return 0
    fi

    echo >&2
    echo "FEHLER: TCP-Port $port ist bereits belegt." >&2
    echo >&2
    echo "Benötigt für: $purpose" >&2
    echo >&2
    if [[ -n "$listener_process" || -n "$listener_pid" ]]; then
        echo "Prozess:" >&2
        printf '  %s' "${listener_process:-unbekannt}" >&2
        [[ -n "$listener_pid" ]] && printf ' (PID %s)' "$listener_pid" >&2
        echo >&2
    else
        echo "Prozess: nicht ermittelbar" >&2
        [[ -n "$listener_details" ]] && echo "  Listener: $listener_details" >&2
    fi
    if [[ -n "$listener_service" ]]; then
        echo >&2
        echo "Dienst:" >&2
        echo "  $listener_service" >&2
    fi
    # Kein sofortiges Ende: Sind mehrere Ports belegt, soll ein Betreiber das in einem
    # Lauf erfahren und nicht einen nach dem anderen entdecken muessen.
    port_conflicts=$((port_conflicts + 1))
    return 0
}

# Ein Staging-Lauf installiert in ein Testverzeichnis und startet dort nichts: Ohne
# --staging-root gibt es keinen Fall, in dem use_systemd() ausserhalb eines Tests
# greift, und ein Dienst, den niemand startet, bindet auch keinen Port. Die Belegung
# des echten Rechners sagt ueber so einen Lauf also nichts aus.
#
# Fuer eine produktive Installation bleibt der Preflight unveraendert scharf: Dort ist
# ein belegter Port ein echter Konflikt, und es wird ausdruecklich kein Ersatzport
# gewaehlt. --check-ports erzwingt die Pruefung auch im Staging-Lauf; das braucht nur
# der Test, der die Preflight-Meldung selbst prueft.
staging_only_run() {
    ((FORCE_PORT_CHECK == 0)) && [[ -n "$STAGING_ROOT" ]]
}

port_conflicts=0

preflight_ports() {
    if staging_only_run; then
        note "Staging-Lauf ohne systemd: Portprüfung des Rechners übersprungen"
        return 0
    fi
    if ((install_live)); then
        check_listener_port "$WINLAUFEN_LIVE_HTTP_PORT" "Web View / HTTP"
        check_listener_port "$WINLAUFEN_LIVE_WS_PORT" "Live WebSocket / Bridge Ingest"
    fi
    if ((install_bridge)); then
        check_listener_port "$WINLAUFEN_CONTROL_PORT" "Bridge Control"
    fi
    if ((port_conflicts > 0)); then
        echo >&2
        echo "Die Installation wurde nicht erfolgreich abgeschlossen." >&2
        exit 1
    fi
    return 0
}

# ------------------------------------------------------------ Auswahl der Rolle

choose_profile() {
    cat <<EOF

$WINLAUFEN_PRODUCT_NAME Setup

Rolle dieses Rechners (Installationsprofil):

  [1] All-in-One
      Bridge + Live Server
      Für einen Rechner im lokalen Netz, z. B. WinLaufen-PC,
      Sprecher-PC, separater LAN-PC oder Raspberry Pi

  [2] Bridge only
      Nur WinLaufen Bridge

  [3] Presentation Node
      Nur Live Server / Web View

EOF
    local answer
    read -r -p "Auswahl [1]: " answer || answer=""
    case "${answer:-1}" in
        1|"") PROFILE="all-in-one" ;;
        2) PROFILE="bridge-only" ;;
        3) PROFILE="presentation-node" ;;
        *) fail "Ungültige Auswahl: $answer" ;;
    esac
}

install_bridge=0
install_live=0

case "$PROFILE" in
    all-in-one) install_bridge=1; install_live=1 ;;
    bridge-only) install_bridge=1 ;;
    presentation-node) install_live=1 ;;
    "") ;;
    *) echo "Unbekannte Rolle: $PROFILE (all-in-one | bridge-only | presentation-node)" >&2; exit 2 ;;
esac

if [[ -z "$PROFILE" ]]; then
    if ((ASSUME_YES)); then
        PROFILE="all-in-one"
    else
        choose_profile
    fi
    case "$PROFILE" in
        all-in-one) install_bridge=1; install_live=1 ;;
        bridge-only) install_bridge=1 ;;
        presentation-node) install_live=1 ;;
    esac
fi

# ------------------------------------------------------------ Vorbedingungen

if [[ -z "$DIST_DIR" ]]; then
    if [[ -d "$script_dir/../../lib" ]]; then
        DIST_DIR=$(cd -- "$script_dir/../.." && pwd -P)      # entpackte Distribution
    else
        DIST_DIR=$(cd -- "$script_dir/../.." && pwd -P)      # Repository
    fi
fi

if [[ -f "$DIST_DIR/lib/$WINLAUFEN_BRIDGE_JAR" ]]; then
    LIB_DIR="$DIST_DIR/lib"
else
    LIB_DIR=""
    [[ -f "$DIST_DIR/bridge/target/$WINLAUFEN_BRIDGE_JAR" ]] && LIB_DIR="$DIST_DIR"
fi

bridge_source=""
live_source=""
if [[ -n "$LIB_DIR" && "$LIB_DIR" != "$DIST_DIR" ]]; then
    bridge_source="$LIB_DIR/$WINLAUFEN_BRIDGE_JAR"
    live_source="$LIB_DIR/$WINLAUFEN_LIVE_JAR"
else
    bridge_source="$DIST_DIR/bridge/target/$WINLAUFEN_BRIDGE_JAR"
    live_source="$DIST_DIR/live-server/target/$WINLAUFEN_LIVE_JAR"
fi

((install_bridge)) && [[ -f "$bridge_source" ]] \
    || ((install_bridge == 0)) \
    || fail "$bridge_source fehlt. Zuerst './mvnw package' oder installer/common/build-dist.sh ausführen."
((install_live)) && [[ -f "$live_source" ]] \
    || ((install_live == 0)) \
    || fail "$live_source fehlt. Zuerst './mvnw package' oder installer/common/build-dist.sh ausführen."

if [[ -z "$STAGING_ROOT" ]]; then
    [[ $EUID -eq 0 ]] || fail "Bitte mit sudo ausführen."
    supported_platform || echo "WARNUNG: nicht getestete Distribution. Unterstützt sind Debian, Ubuntu 24.04/26.04 und Raspberry Pi OS." >&2
fi

JAVA_BIN=$(detect_java) || fail "Keine passende Java-Runtime gefunden (benötigt Java >= $WINLAUFEN_JAVA_RELEASE).
Entweder ein JDK/JRE >= $WINLAUFEN_JAVA_RELEASE installieren oder eine Distribution mit gebündelter
Runtime verwenden: installer/common/build-dist.sh --with-runtime"

# Eine mitgebrachte Runtime muss lauffähig sein, bevor irgendetwas ersetzt wird.
if [[ -d "$DIST_DIR/runtime" ]]; then
    [[ -x "$DIST_DIR/runtime/bin/java" ]] && "$DIST_DIR/runtime/bin/java" -version >/dev/null 2>&1 \
        || fail "Die Java-Runtime des Pakets ist nicht lauffähig ($DIST_DIR/runtime/bin/java). Es wurde nichts verändert."
fi

# Nur lokale Listener von WinLaufen Web prüfen. TCP 4444 ist der entfernte
# WinLaufen-Zielport und gehört ausdrücklich nicht in diesen Preflight.
preflight_ports

# ------------------------------------------------- Erstinstallation oder Upgrade
#
# Ein Bediener soll nicht aus Logzeilen erraten muessen, ob gerade etwas neu
# angelegt oder eine bestehende Installation aktualisiert wird. Erkannt wird an
# drei unabhaengigen Spuren, nicht an einem einzelnen Verzeichnis: ein
# installiertes Programmartefakt, eine vorhandene Konfiguration oder eine
# registrierte systemd-Unit. Ein leeres Verzeichnis allein zaehlt bewusst nicht.
existing_installation() {
    local artefact
    for artefact in "$INSTALL_PREFIX/lib/$WINLAUFEN_BRIDGE_JAR" "$INSTALL_PREFIX/lib/$WINLAUFEN_LIVE_JAR"; do
        [[ -f "$(staged "$artefact")" ]] && return 0
    done
    local config
    for config in "$CONFIG_DIR/bridge.properties" "$CONFIG_DIR/live-server.env"; do
        [[ -f "$(staged "$config")" ]] && return 0
    done
    local unit
    for unit in "$BRIDGE_UNIT" "$LIVE_UNIT"; do
        [[ -f "$(staged "$SYSTEMD_DIR/$unit")" ]] && return 0
    done
    return 1
}

if existing_installation; then
    INSTALL_MODE="Upgrade"
else
    INSTALL_MODE="Erstinstallation"
fi

# Zustand jeder Unit vor dem Lauf. Ein Upgrade startet nur zuvor laufende Dienste
# neu und ändert keinen Autostart; nur neu angelegte Units werden aktiviert.
declare -A unit_existed=() unit_was_state=() unit_was_active=() unit_was_enabled=()
for unit in "$BRIDGE_UNIT" "$LIVE_UNIT"; do
    [[ -f "$(staged "$SYSTEMD_DIR/$unit")" ]] || continue
    unit_existed[$unit]=1
    unit_was_state[$unit]="unbekannt"
    unit_was_active[$unit]=0
    unit_was_enabled[$unit]="unbekannt"
    if systemd_operations_enabled; then
        unit_was_state[$unit]=$(systemctl is-active "$unit" 2>/dev/null || true)
        case "${unit_was_state[$unit]}" in
            active|activating|reloading) unit_was_active[$unit]=1 ;;
        esac
        unit_was_enabled[$unit]=$(systemctl is-enabled "$unit" 2>/dev/null || true)
    fi
done

echo
echo "============================================================"
echo "$WINLAUFEN_PRODUCT_NAME – $INSTALL_MODE"
echo "============================================================"
echo
if [[ "$INSTALL_MODE" == "Upgrade" ]]; then
    echo "Bestehende $WINLAUFEN_PRODUCT_NAME-Installation gefunden."
else
    echo "Es wurde keine bestehende $WINLAUFEN_PRODUCT_NAME-Installation gefunden."
fi
echo
note "Rolle:         $PROFILE"
note "Java:          $JAVA_BIN"
note "Programm:      $(staged "$INSTALL_PREFIX")"
note "Konfiguration: $(staged "$CONFIG_DIR")"
echo
if [[ "$INSTALL_MODE" == "Upgrade" ]]; then
    echo "Programmdateien werden aktualisiert."
    echo "Einstellungen, Zugangsdaten und die importierte Startliste bleiben erhalten."
else
    echo "$WINLAUFEN_PRODUCT_NAME wird neu eingerichtet."
fi
echo "Die vorhandene WinLaufen-Installation wird nicht verändert."
if [[ "$INSTALL_MODE" == "Upgrade" ]] && systemd_operations_enabled; then
    for unit in "$LIVE_UNIT" "$BRIDGE_UNIT"; do
        [[ -n "${unit_existed[$unit]:-}" ]] || continue
        note "Dienst vorher: $unit ${unit_was_state[$unit]:-unbekannt}, Autostart ${unit_was_enabled[$unit]:-unbekannt} (wird nicht verändert)"
    done
fi

# ------------------------------------------------------------ Systembenutzer

if [[ -z "$STAGING_ROOT" ]]; then
    if ! getent group "$SERVICE_GROUP" >/dev/null 2>&1; then
        groupadd --system "$SERVICE_GROUP"
    fi
    if ! getent passwd "$SERVICE_USER" >/dev/null 2>&1; then
        # Dienstkonto ohne Login-Shell und ohne Home-Verzeichnis-Sonderrechte.
        useradd --system --gid "$SERVICE_GROUP" --home-dir "$STATE_DIR" \
                --shell /usr/sbin/nologin --comment "$WINLAUFEN_PRODUCT_NAME" "$SERVICE_USER"
    fi
fi

# ------------------------------------------------- Dienstprüfung und Rollback
#
# Ein Upgrade sichert vor dem Austausch Programmdateien, Runtime, Kommando,
# Versionsangaben und Units unter $INSTALL_PREFIX/.rollback. Schlägt danach
# etwas fehl – Austausch, Dienststart oder Health-Check –, stellt der EXIT-Trap
# den bisherigen Stand und die bisherigen Dienstzustände wieder her und prüft
# sie. Konfiguration, Startliste und Datenverzeichnis gehören nicht zur
# Sicherung und werden dabei nicht angefasst.

ROLLBACK_DIR="$INSTALL_PREFIX/.rollback"
rollback_armed=0
runtime_added=0
previous_version=""
started_units=()

installation_failed() {
    echo >&2
    echo "Die Installation wurde nicht erfolgreich abgeschlossen." >&2
    exit 1
}

show_service_diagnostics() {
    local unit=$1
    echo >&2
    echo "Status von $unit:" >&2
    systemctl status "$unit" --no-pager --lines=12 >&2 || true
}

wait_for_active_unit() {
    local unit=$1 state="" attempt attempts=${WINLAUFEN_INSTALL_TEST_START_ATTEMPTS:-15}
    for attempt in $(seq 1 "$attempts"); do
        state=$(systemctl is-active "$unit" 2>/dev/null || true)
        [[ "$state" == "active" ]] && return 0
        [[ "$state" == "failed" ]] && break
        sleep 1
    done
    echo "FEHLER: Dienst $unit ist nach der Startphase nicht active (Status: ${state:-unbekannt})." >&2
    show_service_diagnostics "$unit"
    return 1
}

http_reachable() {
    local port=$1
    if command -v curl >/dev/null 2>&1; then
        curl --fail --silent --show-error --max-time 2 "http://127.0.0.1:$port/" >/dev/null 2>&1
    elif command -v wget >/dev/null 2>&1; then
        wget --quiet --timeout=2 --output-document=/dev/null "http://127.0.0.1:$port/"
    elif command -v timeout >/dev/null 2>&1; then
        timeout 2 bash -c '
            exec 3<>"/dev/tcp/127.0.0.1/$1"
            printf "GET / HTTP/1.0\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n" >&3
            IFS= read -r status <&3
            [[ "$status" == HTTP/*" 200 "* ]]
        ' -- "$port" >/dev/null 2>&1
    else
        return 1
    fi
}

wait_for_http() {
    local port=$1 purpose=$2 unit=$3 attempt attempts=${WINLAUFEN_INSTALL_TEST_START_ATTEMPTS:-15}
    for attempt in $(seq 1 "$attempts"); do
        http_reachable "$port" && return 0
        systemctl is-active --quiet "$unit" 2>/dev/null || break
        sleep 1
    done
    echo "FEHLER: $purpose ist lokal auf TCP-Port $port nicht erreichbar." >&2
    show_service_diagnostics "$unit"
    return 1
}

unit_port() {
    case "$1" in
        "$BRIDGE_UNIT") printf '%s' "$WINLAUFEN_CONTROL_PORT" ;;
        "$LIVE_UNIT") printf '%s' "$WINLAUFEN_LIVE_HTTP_PORT" ;;
    esac
}

unit_purpose() {
    case "$1" in
        "$BRIDGE_UNIT") printf 'Bridge Control' ;;
        "$LIVE_UNIT") printf 'Web View / HTTP' ;;
    esac
}

unit_started() {
    local unit
    for unit in "${started_units[@]}"; do
        [[ "$unit" == "$1" ]] && return 0
    done
    return 1
}

# Gestartete Units müssen active, lokal per HTTP erreichbar und über eine
# definierte Stabilitätsphase ohne automatischen Neustart sein: Ein kurz auf
# active springender Restart-Loop darf nicht als Erfolg gelten.
validate_units() {
    local unit restarts
    (($#)) || return 0
    for unit in "$@"; do
        wait_for_active_unit "$unit" || return 1
    done
    for unit in "$@"; do
        wait_for_http "$(unit_port "$unit")" "$(unit_purpose "$unit")" "$unit" || return 1
    done
    sleep "${WINLAUFEN_INSTALL_TEST_STABILITY_SECONDS:-3}"
    for unit in "$@"; do
        if ! systemctl is-active --quiet "$unit" 2>/dev/null; then
            echo "FEHLER: Dienst $unit blieb während der Startphase nicht active." >&2
            show_service_diagnostics "$unit"
            return 1
        fi
        restarts=$(systemctl show "$unit" --property=NRestarts --value 2>/dev/null || echo 0)
        if [[ "$restarts" =~ ^[0-9]+$ ]] && ((restarts > 0)); then
            echo "FEHLER: Dienst $unit wurde während der Startphase neu gestartet (NRestarts=$restarts)." >&2
            show_service_diagnostics "$unit"
            return 1
        fi
        if ! http_reachable "$(unit_port "$unit")"; then
            echo "FEHLER: $(unit_purpose "$unit") blieb während der Startphase nicht erreichbar." >&2
            show_service_diagnostics "$unit"
            return 1
        fi
    done
}

prepare_rollback() {
    local prefix backup item unit
    prefix=$(staged "$INSTALL_PREFIX")
    backup=$(staged "$ROLLBACK_DIR")
    if [[ -e "$backup" ]]; then
        fail "Unter $ROLLBACK_DIR liegt die Sicherung eines abgebrochenen Upgrades.
Zuerst prüfen, ob $WINLAUFEN_PRODUCT_NAME läuft (winlaufen-web --status), danach die
Sicherung entfernen: sudo rm -rf $ROLLBACK_DIR"
    fi
    previous_version=$(head -n 1 "$prefix/VERSION" 2>/dev/null || echo "unbekannt")
    mkdir -p "$backup/units"
    cp -a -- "$prefix/lib" "$backup/lib"
    for item in installer VERSION INSTALLATION; do
        if [[ -e "$prefix/$item" ]]; then
            cp -a -- "$prefix/$item" "$backup/$item"
        fi
    done
    for unit in "$BRIDGE_UNIT" "$LIVE_UNIT"; do
        if [[ -f "$(staged "$SYSTEMD_DIR/$unit")" ]]; then
            cp -a -- "$(staged "$SYSTEMD_DIR/$unit")" "$backup/units/"
        fi
    done
    rollback_armed=1
    note "GESICHERT: bisheriger Stand $previous_version ($ROLLBACK_DIR)"
}

rollback() {
    local prefix backup item unit problems=0 restore=()
    rollback_armed=0
    prefix=$(staged "$INSTALL_PREFIX")
    backup=$(staged "$ROLLBACK_DIR")
    echo >&2
    echo "Rollback: bisheriger Stand $previous_version wird wiederhergestellt ..." >&2

    if systemd_operations_enabled; then
        # Von diesem Lauf neu angelegte Units wieder stoppen und deaktivieren.
        for unit in "$BRIDGE_UNIT" "$LIVE_UNIT"; do
            if [[ -z "${unit_existed[$unit]:-}" && -f "$(staged "$SYSTEMD_DIR/$unit")" ]]; then
                systemctl disable --now "$unit" >/dev/null 2>&1 || problems=1
            fi
        done
    fi

    { rm -rf -- "${prefix:?}/lib" && mv -- "$backup/lib" "$prefix/lib"; } || problems=1
    rm -rf -- "${prefix:?}/runtime.new"
    if [[ -d "$backup/runtime" ]]; then
        { rm -rf -- "${prefix:?}/runtime" && mv -- "$backup/runtime" "$prefix/runtime"; } || problems=1
    elif ((runtime_added)); then
        rm -rf -- "${prefix:?}/runtime" || problems=1
    fi
    for item in installer VERSION INSTALLATION; do
        rm -rf -- "${prefix:?}/$item"
        if [[ -e "$backup/$item" ]]; then
            mv -- "$backup/$item" "$prefix/$item" || problems=1
        fi
    done
    for unit in "$BRIDGE_UNIT" "$LIVE_UNIT"; do
        if [[ -f "$backup/units/$unit" ]]; then
            cp -a -- "$backup/units/$unit" "$(staged "$SYSTEMD_DIR/$unit")" || problems=1
        else
            rm -f -- "$(staged "$SYSTEMD_DIR/$unit")"
        fi
    done

    if systemd_operations_enabled; then
        systemctl daemon-reload || problems=1
        for unit in "$BRIDGE_UNIT" "$LIVE_UNIT"; do
            [[ -n "${unit_existed[$unit]:-}" ]] || continue
            # Nur ein Rollenwechsel (remove_unit) ändert den Autostart einer bestehenden Unit.
            if [[ "${unit_was_enabled[$unit]}" == "enabled" \
                  && "$(systemctl is-enabled "$unit" 2>/dev/null || true)" != "enabled" ]]; then
                systemctl enable "$unit" >/dev/null 2>&1 || problems=1
            fi
            if [[ "${unit_was_active[$unit]:-0}" == 1 ]]; then
                systemctl reset-failed "$unit" >/dev/null 2>&1 || true
                systemctl restart "$unit" || problems=1
                restore+=("$unit")
            fi
        done
        if ((problems == 0)); then
            validate_units "${restore[@]}" || problems=1
        fi
    fi

    if ((problems)); then
        cat >&2 <<EOF

ROLLBACK FEHLGESCHLAGEN: Der bisherige Stand $previous_version konnte nicht
vollständig wiederhergestellt oder nicht erfolgreich gestartet werden.
Dienste prüfen: systemctl status $BRIDGE_UNIT $LIVE_UNIT
Die verbliebene Sicherung bleibt unter $ROLLBACK_DIR erhalten.
Konfiguration, Startliste und Datenverzeichnis wurden vom Rollback nicht angefasst.
EOF
        return 1
    fi
    rm -rf -- "$backup"
    echo "Rollback erfolgreich: bisheriger Stand $previous_version wiederhergestellt und geprüft." >&2
}

on_exit() {
    local status=$?
    if ((status != 0 && rollback_armed)); then
        rollback || true
    fi
    return "$status"
}
trap on_exit EXIT
trap 'exit 130' INT TERM HUP

# ------------------------------------------------------------ Dateien

if [[ "$INSTALL_MODE" == "Upgrade" && -d "$(staged "$INSTALL_PREFIX/lib")" ]]; then
    prepare_rollback
fi

install_dirs=("$INSTALL_PREFIX/lib" "$CONFIG_DIR" "$STATE_DIR")
for dir in "${install_dirs[@]}"; do
    mkdir -p "$(staged "$dir")"
done

if ((install_bridge)); then
    if [[ -f "$(staged "$INSTALL_PREFIX/lib/$WINLAUFEN_BRIDGE_JAR")" ]]; then
        step_bridge="AKTUALISIERT"
    else
        step_bridge="NEU"
    fi
    install -m 0644 "$bridge_source" "$(staged "$INSTALL_PREFIX/lib/$WINLAUFEN_BRIDGE_JAR")"
    note "$step_bridge: Bridge-Programm"
fi
if ((install_live)); then
    if [[ -f "$(staged "$INSTALL_PREFIX/lib/$WINLAUFEN_LIVE_JAR")" ]]; then
        step_live="AKTUALISIERT"
    else
        step_live="NEU"
    fi
    install -m 0644 "$live_source" "$(staged "$INSTALL_PREFIX/lib/$WINLAUFEN_LIVE_JAR")"
    note "$step_live: Live-Server-Programm"
fi

if [[ -d "$DIST_DIR/runtime" ]]; then
    if [[ -d "$(staged "$INSTALL_PREFIX/runtime")" ]]; then
        runtime_step="AKTUALISIERT"
    else
        runtime_step="NEU"
    fi
    # Erst vollständig kopieren und prüfen, dann tauschen: Ein abgebrochener
    # Kopiervorgang lässt keine Installation ohne Java zurück.
    runtime_dir=$(staged "$INSTALL_PREFIX/runtime")
    rm -rf -- "$runtime_dir.new"
    cp -R -- "$DIST_DIR/runtime" "$runtime_dir.new"
    "$runtime_dir.new/bin/java" -version >/dev/null 2>&1 \
        || fail "Die kopierte Java-Runtime ist nicht lauffähig ($runtime_dir.new)."
    if [[ -d "$runtime_dir" ]]; then
        if ((rollback_armed)); then
            mv -- "$runtime_dir" "$(staged "$ROLLBACK_DIR")/runtime"
        else
            rm -rf -- "$runtime_dir"
        fi
    else
        runtime_added=1
    fi
    mv -- "$runtime_dir.new" "$runtime_dir"
    note "$runtime_step: gebündelte Java-Runtime"
fi

# Verwaltungskommando winlaufen-web: Version, Upgrade und Deinstallation ohne das
# entpackte Paket. Es liegt mit seinem Uninstaller in derselben Struktur wie im
# Paket, damit es dieselben relativen Pfade verwendet.
installed_version() {
    if [[ -f "$DIST_DIR/VERSION" ]]; then
        head -n 1 -- "$DIST_DIR/VERSION"
    else
        git -c safe.directory="$DIST_DIR" -C "$DIST_DIR" describe --always --dirty 2>/dev/null \
            || echo "unbekannt"
    fi
}
if [[ -L "$(staged "$CLI_LINK")" ]]; then
    cli_step="AKTUALISIERT"
else
    cli_step="NEU"
fi
mkdir -p "$(staged "$INSTALL_PREFIX/installer/linux")" "$(staged "$INSTALL_PREFIX/installer/common")" \
         "$(staged "$(dirname -- "$CLI_LINK")")"
install -m 0755 "$script_dir/winlaufen-web" "$script_dir/uninstall.sh" \
    "$(staged "$INSTALL_PREFIX/installer/linux")/"
install -m 0644 "$script_dir/own-files.sh" "$(staged "$INSTALL_PREFIX/installer/linux")/"
install -m 0644 "$script_dir/../common/dist-manifest.env" "$(staged "$INSTALL_PREFIX/installer/common")/"
installed_version > "$(staged "$INSTALL_PREFIX/VERSION")"
# Herkunft und Zeitpunkt stehen in einer eigenen Datei; VERSION bleibt einzeilig,
# wie ältere Kommandos es lesen. winlaufen-web --upgrade nennt die Herkunft über
# WINLAUFEN_INSTALL_ORIGIN, ein direkter Aufruf leitet sie aus DIST_DIR ab.
install_origin() {
    local branch
    if [[ -n "${WINLAUFEN_INSTALL_ORIGIN:-}" ]]; then
        printf '%s' "$WINLAUFEN_INSTALL_ORIGIN"
    elif [[ -f "$DIST_DIR/VERSION" ]]; then
        printf 'Paket %s' "$DIST_DIR"
    elif branch=$(git -c safe.directory="$DIST_DIR" -C "$DIST_DIR" symbolic-ref --short -q HEAD 2>/dev/null); then
        printf 'lokaler Checkout %s (Branch %s)' "$DIST_DIR" "$branch"
    elif git -c safe.directory="$DIST_DIR" -C "$DIST_DIR" rev-parse --git-dir >/dev/null 2>&1; then
        printf 'lokaler Checkout %s (ohne Branch)' "$DIST_DIR"
    else
        printf 'Verzeichnis %s' "$DIST_DIR"
    fi
}
printf 'origin=%s\ninstalled_at=%s\n' "$(install_origin | tr -d '\n')" "$(date -Iseconds)" \
    > "$(staged "$INSTALL_PREFIX/INSTALLATION")"
# Eine fremde Datei gleichen Namens wird nicht überschrieben.
if [[ -e "$(staged "$CLI_LINK")" && ! -L "$(staged "$CLI_LINK")" ]]; then
    note "WARNUNG: $CLI_LINK ist eine fremde Datei und bleibt unverändert;"
    note "         das Kommando liegt unter $INSTALL_PREFIX/installer/linux/winlaufen-web"
else
    ln -sfn "$INSTALL_PREFIX/installer/linux/winlaufen-web" "$(staged "$CLI_LINK")"
    note "$cli_step: Kommando winlaufen-web ($(head -n 1 "$(staged "$INSTALL_PREFIX/VERSION")"))"
fi

# ------------------------------------------------------------ Konfiguration
#
# Vorhandene Konfiguration wird niemals überschrieben. Defaults entstehen nur
# bei einer echten Erstinstallation, damit ein Upgrade eine bereits gepflegte
# WinLaufen-Adresse oder Target-Liste nicht zurücksetzt.

bridge_config="$CONFIG_DIR/bridge.properties"
live_config="$CONFIG_DIR/live-server.env"
# Freigegebene Bridges (#14): je Zeile Hash des Schlüssels, Kennung, Name. Der Live
# Server liest die Datei; winlaufen-web --approve/--revoke und dieser Installer
# schreiben sie. Wartende Bridges schreibt der Live Server selbst.
approvals_file="$CONFIG_DIR/live-server-bridges"
pending_file="$STATE_DIR/live-server-pending"

# Ein Schlüssel der Bridge: 256 Zufallsbits, base64url ohne Auffüllung, wie
# BridgeKey.generate() in der Bridge.
new_bridge_key() {
    head -c 32 /dev/urandom | base64 | tr '+/' '-_' | tr -d '=\n'
}

bridge_key_hash() {
    printf '%s' "$1" | sha256sum | cut -d' ' -f1
}

bridge_key_id() {
    local head
    head=$(printf '%s' "${1:0:8}" | tr 'a-f' 'A-F')
    printf '%s-%s' "${head:0:4}" "${head:4:4}"
}

ensure_approvals_file() {
    local file
    file=$(staged "$approvals_file")
    [[ -f "$file" ]] && return 0
    printf '%s\n' "# Freigegebene Bridges. Verwaltet mit winlaufen-web --approve und --revoke; je Zeile Hash des Schlüssels, Kennung, Name. Enthält keinen verwendbaren Schlüssel." > "$file"
    chmod 0640 "$file"
}

# All-in-One: Bridge und Live Server auf demselben Rechner. Der Installer gibt
# die lokale Bridge selbst frei; es entsteht kein Schritt und kein übertragenes
# Geheimnis. Ein früherer Standardschlüssel (#34) wird dabei ersetzt.
couple_local_bridge() {
    local config approvals index key hash id
    config=$(staged "$bridge_config")
    approvals=$(staged "$approvals_file")
    [[ -f "$config" ]] || return 0
    ensure_approvals_file
    for index in $(sed -n 's/^outputs\.\([0-9][0-9]*\)\.type=LOCAL$/\1/p' "$config"); do
        key=$(sed -n "s/^outputs\.$index\.secret=//p" "$config" | head -n 1)
        if [[ -z "$key" || "$key" == "$WINLAUFEN_DEFAULT_SECRET" ]]; then
            key=$(new_bridge_key)
            if grep -q "^outputs\.$index\.secret=" "$config"; then
                sed -i "s|^outputs\.$index\.secret=.*|outputs.$index.secret=$key|" "$config"
            else
                printf 'outputs.%s.secret=%s\n' "$index" "$key" >> "$config"
            fi
            note "Lokale Bridge: eigener Verbindungsschlüssel statt des früheren Standardschlüssels"
        fi
        hash=$(bridge_key_hash "$key")
        id=$(bridge_key_id "$hash")
        if ! grep -q "^$hash " "$approvals"; then
            printf '%s %s %s\n' "$hash" "$id" "lokale Bridge" >> "$approvals"
            note "Lokale Bridge am Live Server freigegeben: Kennung $id"
        fi
    done
}

migrate_bridge_network_defaults() {
    local file=$1 changed=0
    grep -q '^bridge\.control\.bind=127\.0\.0\.1$' "$file" \
        && sed -i 's/^bridge\.control\.bind=127\.0\.0\.1$/bridge.control.bind=0.0.0.0/' "$file" \
        && changed=1
    grep -q '^bridge\.control\.port=8090$' "$file" \
        && sed -i "s/^bridge\.control\.port=8090$/bridge.control.port=$WINLAUFEN_CONTROL_PORT/" "$file" \
        && changed=1
    grep -q '^outputs\.[0-9][0-9]*\.endpoint=ws://127\.0\.0\.1:8081/bridge/v1/channels/local$' "$file" \
        && sed -i "s#^\(outputs\.[0-9][0-9]*\.endpoint=ws://127\.0\.0\.1:\)8081\(/bridge/v1/channels/local\)\$#\1$WINLAUFEN_LIVE_WS_PORT\2#" "$file" \
        && changed=1
    grep -q '^outputs\.[0-9][0-9]*\.endpoint=ws\\://127\.0\.0\.1\\:8081/bridge/v1/channels/local$' "$file" \
        && sed -i "s#^\(outputs\.[0-9][0-9]*\.endpoint=ws\\\\://127\.0\.0\.1\\\\:\)8081\(/bridge/v1/channels/local\)\$#\1$WINLAUFEN_LIVE_WS_PORT\2#" "$file" \
        && changed=1
    ((changed == 0)) || note "Frühere Installer-Netzwerkdefaults auf den festen Portblock migriert: $bridge_config"
}

migrate_live_network_defaults() {
    local file=$1 changed=0
    grep -q '^WINLAUFEN_LIVE_HTTP_PORT=8080$' "$file" \
        && sed -i "s/^WINLAUFEN_LIVE_HTTP_PORT=8080$/WINLAUFEN_LIVE_HTTP_PORT=$WINLAUFEN_LIVE_HTTP_PORT/" "$file" \
        && changed=1
    grep -q '^WINLAUFEN_LIVE_WS_PORT=8081$' "$file" \
        && sed -i "s/^WINLAUFEN_LIVE_WS_PORT=8081$/WINLAUFEN_LIVE_WS_PORT=$WINLAUFEN_LIVE_WS_PORT/" "$file" \
        && changed=1
    ((changed == 0)) || note "Frühere Installer-Netzwerkdefaults auf den festen Portblock migriert: $live_config"
}

if ((install_bridge)); then
    if [[ -f "$(staged "$bridge_config")" ]]; then
        migrate_bridge_network_defaults "$(staged "$bridge_config")"
        note "BEIBEHALTEN: bestehende bridge.properties ($bridge_config)"
    else
        if [[ "$PROFILE" == "all-in-one" ]]; then
            # All-in-One: lokaler Live Server ist als reguläres Output Target
            # vorkonfiguriert und nutzt denselben Bridge->Live-Server-Pfad wie
            # ein entferntes Ziel.
            cat > "$(staged "$bridge_config")" <<EOF
# $WINLAUFEN_PRODUCT_NAME - Bridge (Rolle: All-in-One)
# Erstellt bei der Installation.
# Konfiguration und Status: http://<bridge-ip>:$WINLAUFEN_CONTROL_PORT/
# Erweiterte Einstellungen koennen hier direkt vorgenommen werden, zum Beispiel
# competition.timezone fuer eine Veranstaltung ausserhalb von Europe/Berlin.
config.version=2
source.type=WINLAUFEN
source.host=$WINLAUFEN_DEFAULT_SOURCE_HOST
bridge.control.bind=$WINLAUFEN_CONTROL_BIND
bridge.control.port=$WINLAUFEN_CONTROL_PORT
outputs.count=1
outputs.0.id=local
outputs.0.type=LOCAL
outputs.0.enabled=true
outputs.0.endpoint=ws://127.0.0.1:$WINLAUFEN_LIVE_WS_PORT$WINLAUFEN_INGEST_PATH_PREFIX$WINLAUFEN_LIVE_CHANNEL
outputs.0.channelId=$WINLAUFEN_LIVE_CHANNEL
outputs.0.secret=$(new_bridge_key)
presentation.showClub=true
presentation.showAssociation=true
presentation.showNation=false
presentation.showShooting=true
presentation.showMessages=false
EOF
        else
            # Bridge only: vollständig installiert, aber ohne Output Target.
            # Das ist ein gültiger Zustand, kein Installationsfehler.
            cat > "$(staged "$bridge_config")" <<EOF
# $WINLAUFEN_PRODUCT_NAME - Bridge (Rolle: Bridge only)
# Erstellt bei der Installation. Noch ohne Output Target - das ist gueltig.
# Konfiguration und Status: http://<bridge-ip>:$WINLAUFEN_CONTROL_PORT/
# Erweiterte Einstellungen koennen hier direkt vorgenommen werden, zum Beispiel
# competition.timezone fuer eine Veranstaltung ausserhalb von Europe/Berlin.
config.version=2
source.type=WINLAUFEN
source.host=$WINLAUFEN_DEFAULT_SOURCE_HOST
bridge.control.bind=$WINLAUFEN_CONTROL_BIND
bridge.control.port=$WINLAUFEN_CONTROL_PORT
outputs.count=0
presentation.showClub=true
presentation.showAssociation=true
presentation.showNation=false
presentation.showShooting=true
presentation.showMessages=false
EOF
        fi
        note "NEU: bridge.properties ($bridge_config)"
    fi
fi

if ((install_live)); then
    if [[ -f "$(staged "$live_config")" ]]; then
        migrate_live_network_defaults "$(staged "$live_config")"
        # #34: Der frühere Standardschlüssel wird nicht mehr angenommen. Ein eigener
        # Schlüssel des Betreibers bleibt gültig.
        if grep -q "^WINLAUFEN_LIVE_SECRET=$WINLAUFEN_DEFAULT_SECRET\$" "$(staged "$live_config")"; then
            sed -i "s/^WINLAUFEN_LIVE_SECRET=$WINLAUFEN_DEFAULT_SECRET\$/# Frueherer Standardschluessel entfernt; Bridges brauchen eine Freigabe (winlaufen-web --approve)./" \
                "$(staged "$live_config")"
            note "Früheren Standardschlüssel aus live-server.env entfernt; Bridges auf anderen Rechnern einmal freigeben: sudo winlaufen-web --approve <Kennung>"
        fi
        note "BEIBEHALTEN: bestehende live-server.env ($live_config)"
    else
        cat > "$(staged "$live_config")" <<EOF
# $WINLAUFEN_PRODUCT_NAME - Live Server
# Erstellt bei der Installation.
# Rein technische Deployment-Parameter. Keine Veranstalter-Konfiguration.
WINLAUFEN_LIVE_HTTP_BIND=$WINLAUFEN_LIVE_HTTP_BIND
WINLAUFEN_LIVE_HTTP_PORT=$WINLAUFEN_LIVE_HTTP_PORT
WINLAUFEN_LIVE_WS_BIND=$WINLAUFEN_LIVE_WS_BIND
WINLAUFEN_LIVE_WS_PORT=$WINLAUFEN_LIVE_WS_PORT
WINLAUFEN_LIVE_CHANNEL=$WINLAUFEN_LIVE_CHANNEL
# Bridges werden einmal freigegeben (sudo winlaufen-web --approve <Kennung>).
# Ein eigener fester Schluessel bleibt moeglich: WINLAUFEN_LIVE_SECRET=<wert>
EOF
        note "NEU: live-server.env ($live_config)"
    fi
fi

if ((install_live)); then
    ensure_approvals_file
fi
if ((install_bridge && install_live)); then
    couple_local_bridge
fi

# Die Startliste gehoert dem Veranstalter und wird nie angefasst. Sie hier zu
# nennen, erspart die Frage, ob sie das Upgrade ueberlebt hat.
if [[ -f "$(staged "$CONFIG_DIR/startlist.properties")" ]]; then
    note "BEIBEHALTEN: importierte Startliste ($CONFIG_DIR/startlist.properties)"
fi

# ------------------------------------------------------------ systemd-Units

write_bridge_unit() {
    cat > "$(staged "$SYSTEMD_DIR/$BRIDGE_UNIT")" <<EOF
[Unit]
Description=$WINLAUFEN_PRODUCT_NAME Bridge
Documentation=$WINLAUFEN_DOCUMENTATION_URL
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
User=$SERVICE_USER
Group=$SERVICE_GROUP
WorkingDirectory=$STATE_DIR
ExecStart=$JAVA_BIN -D$WINLAUFEN_BRIDGE_CONFIG_PROPERTY=$bridge_config -D$WINLAUFEN_BRIDGE_RECORDINGS_PROPERTY=$STATE_DIR/recordings -jar $INSTALL_PREFIX/lib/$WINLAUFEN_BRIDGE_JAR
Restart=on-failure
RestartSec=5
# Java endet bei SIGTERM mit 143; ein regulärer Stopp ist kein Fehler.
SuccessExitStatus=143
StandardOutput=journal
StandardError=journal
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=true
ReadWritePaths=$STATE_DIR $CONFIG_DIR

[Install]
WantedBy=multi-user.target
EOF
}

write_live_unit() {
    cat > "$(staged "$SYSTEMD_DIR/$LIVE_UNIT")" <<EOF
[Unit]
Description=$WINLAUFEN_PRODUCT_NAME Live Server
Documentation=$WINLAUFEN_DOCUMENTATION_URL
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
User=$SERVICE_USER
Group=$SERVICE_GROUP
WorkingDirectory=$STATE_DIR
# Das Secret steht nur in der Umgebung (WINLAUFEN_LIVE_SECRET), nie in der
# Kommandozeile: die ist fuer jedes lokale Konto lesbar (#31).
EnvironmentFile=$live_config
ExecStart=$JAVA_BIN \\
  -Dwinlaufen.live.http.bind=\${WINLAUFEN_LIVE_HTTP_BIND} \\
  -Dwinlaufen.live.http.port=\${WINLAUFEN_LIVE_HTTP_PORT} \\
  -Dwinlaufen.live.websocket.bind=\${WINLAUFEN_LIVE_WS_BIND} \\
  -Dwinlaufen.live.websocket.port=\${WINLAUFEN_LIVE_WS_PORT} \\
  -Dwinlaufen.live.channel=\${WINLAUFEN_LIVE_CHANNEL} \\
  -Dwinlaufen.live.approvals=$approvals_file \\
  -Dwinlaufen.live.pending=$pending_file \\
  -jar $INSTALL_PREFIX/lib/$WINLAUFEN_LIVE_JAR
Restart=on-failure
RestartSec=5
# Java endet bei SIGTERM mit 143; ein regulärer Stopp ist kein Fehler.
SuccessExitStatus=143
StandardOutput=journal
StandardError=journal
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=true
ReadWritePaths=$STATE_DIR

[Install]
WantedBy=multi-user.target
EOF
}

# Vorlage für weitere Live-Server-Instanzen, je Wettkampf eine (#15). Der Name der
# Instanz ist ihre Channel-ID; Konfiguration und Freigaben liegen je Instanz in
# einem eigenen Verzeichnis. Angelegt werden Instanzen mit winlaufen-web --add-instance.
write_instance_template() {
    cat > "$(staged "$SYSTEMD_DIR/$INSTANCE_TEMPLATE")" <<EOF
[Unit]
Description=$WINLAUFEN_PRODUCT_NAME Live Server, Instanz %i
Documentation=$WINLAUFEN_DOCUMENTATION_URL
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
User=$SERVICE_USER
Group=$SERVICE_GROUP
WorkingDirectory=$STATE_DIR
EnvironmentFile=$CONFIG_DIR/instances/%i/live-server.env
ExecStart=$JAVA_BIN \\
  -Dwinlaufen.live.http.bind=\${WINLAUFEN_LIVE_HTTP_BIND} \\
  -Dwinlaufen.live.http.port=\${WINLAUFEN_LIVE_HTTP_PORT} \\
  -Dwinlaufen.live.websocket.bind=\${WINLAUFEN_LIVE_WS_BIND} \\
  -Dwinlaufen.live.websocket.port=\${WINLAUFEN_LIVE_WS_PORT} \\
  -Dwinlaufen.live.channel=%i \\
  -Dwinlaufen.live.approvals=$CONFIG_DIR/instances/%i/live-server-bridges \\
  -Dwinlaufen.live.pending=$STATE_DIR/instances/%i/live-server-pending \\
  -jar $INSTALL_PREFIX/lib/$WINLAUFEN_LIVE_JAR
Restart=on-failure
RestartSec=5
# Java endet bei SIGTERM mit 143; ein regulärer Stopp ist kein Fehler.
SuccessExitStatus=143
StandardOutput=journal
StandardError=journal
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=true
ReadWritePaths=$STATE_DIR

[Install]
WantedBy=multi-user.target
EOF
}

mkdir -p "$(staged "$SYSTEMD_DIR")"
if [[ -f "$(staged "$SYSTEMD_DIR/$BRIDGE_UNIT")" ]]; then unit_step="AKTUALISIERT"; else unit_step="NEU"; fi
((install_bridge)) && write_bridge_unit && note "$unit_step: systemd-Unit $BRIDGE_UNIT"
if [[ -f "$(staged "$SYSTEMD_DIR/$LIVE_UNIT")" ]]; then unit_step="AKTUALISIERT"; else unit_step="NEU"; fi
((install_live)) && write_live_unit && note "$unit_step: systemd-Unit $LIVE_UNIT"

# Units einer nicht gewählten Rolle aus einer früheren Installation entfernen,
# damit ein Rollenwechsel keine verwaisten Dienste hinterlässt.
remove_unit() {
    local unit=$1
    [[ -f "$(staged "$SYSTEMD_DIR/$unit")" ]] || return 0
    if [[ -z "$STAGING_ROOT" ]] && ((USE_SYSTEMD)); then
        systemctl disable --now "$unit" >/dev/null 2>&1 || true
    fi
    rm -f -- "$(staged "$SYSTEMD_DIR/$unit")"
    note "Nicht zur Rolle gehörenden Dienst entfernt: $unit"
}
((install_bridge)) || remove_unit "$BRIDGE_UNIT"
((install_live)) || remove_unit "$LIVE_UNIT"

# Instanzen gibt es nur in der Rolle Presentation Node (#15). Bei einem anderen
# Rollenwechsel enden sie; ihre Konfiguration bleibt.
if [[ "$PROFILE" == "presentation-node" ]]; then
    if [[ -f "$(staged "$SYSTEMD_DIR/$INSTANCE_TEMPLATE")" ]]; then unit_step="AKTUALISIERT"; else unit_step="NEU"; fi
    write_instance_template && note "$unit_step: systemd-Vorlage $INSTANCE_TEMPLATE (Instanzen: winlaufen-web --add-instance)"
elif [[ -f "$(staged "$SYSTEMD_DIR/$INSTANCE_TEMPLATE")" ]]; then
    while read -r name; do
        [[ -n "$name" ]] || continue
        if systemd_operations_enabled; then
            systemctl disable --now "$(instance_unit "$name")" >/dev/null 2>&1 || true
        fi
        note "Instanz beendet, Konfiguration bleibt: $(instance_unit "$name")"
    done < <(instance_names)
    rm -f -- "$(staged "$SYSTEMD_DIR/$INSTANCE_TEMPLATE")"
    note "Nicht zur Rolle gehörende Vorlage entfernt: $INSTANCE_TEMPLATE"
fi

# ------------------------------------------------------------ Rechte

# BridgeConfigStore schreibt atomar über eine temporäre Datei im Parent-
# Verzeichnis. Daher braucht die Dienstgruppe Schreibrecht auf CONFIG_DIR;
# die einzelnen Konfigurationsdateien bleiben restriktiv.
chmod 0770 "$(staged "$CONFIG_DIR")"
[[ -f "$(staged "$bridge_config")" ]] && chmod 0640 "$(staged "$bridge_config")"
[[ -f "$(staged "$live_config")" ]] && chmod 0640 "$(staged "$live_config")"
[[ -f "$(staged "$approvals_file")" ]] && chmod 0640 "$(staged "$approvals_file")"

if [[ -z "$STAGING_ROOT" ]]; then
    chown -R root:root "$INSTALL_PREFIX"
    chown -R "$SERVICE_USER:$SERVICE_GROUP" "$STATE_DIR"
    chown root:"$SERVICE_GROUP" "$CONFIG_DIR"
    # Die Bridge schreibt ihre Konfiguration aus Bridge Control zurück.
    [[ -f "$bridge_config" ]] && chown "$SERVICE_USER:$SERVICE_GROUP" "$bridge_config"
    [[ -f "$live_config" ]] && chown root:"$SERVICE_GROUP" "$live_config"
    # Nur root schreibt die Freigaben; der Live Server liest sie.
    [[ -f "$approvals_file" ]] && chown root:"$SERVICE_GROUP" "$approvals_file"
fi

# ------------------------------------------------------------ Konten von Bridge Control

# Der Standard „Lokale Benutzerkonten“ (#56): Der Installer legt das Konto admin mit
# eigenem Zufallspasswort an und zeigt es genau einmal an; der Dienst legt keine
# Konten an. Vorhandene Konten bleiben unverändert. Gehasht wird in der Bridge selbst
# (PBKDF2-HMAC-SHA-256), damit es nur eine Implementierung gibt.
accounts_file="$CONFIG_DIR/bridge-control-users"
initial_account=""
create_initial_account() {
    local output status=0
    if [[ -n "$STAGING_ROOT" ]]; then
        note "Testmodus: Konten von Bridge Control werden nicht angelegt"
        return 0
    fi
    output=$("$JAVA_BIN" -D"$WINLAUFEN_BRIDGE_CONFIG_PROPERTY=$bridge_config" \
        -jar "$INSTALL_PREFIX/lib/$WINLAUFEN_BRIDGE_JAR" --create-initial-account 2>&1) || status=$?
    case "$status" in
        0) initial_account=$output ;;
        1) note "BEIBEHALTEN: Konten von Bridge Control ($accounts_file)" ;;
        *) echo "WARNUNG: Konto für Bridge Control nicht angelegt: $output" >&2
           echo "         Nachholen: sudo winlaufen-web --reset-admin-password" >&2 ;;
    esac
    # Bridge Control ändert Passwörter selbst (#98). Nach dem Standard „Lokale
    # Benutzerkonten“ gehört die Datei dann dem Dienstkonto, mit 0600.
    if [[ -f "$accounts_file" ]]; then
        chmod 0600 "$accounts_file"
        chown "$SERVICE_USER:$SERVICE_GROUP" "$accounts_file"
    fi
}
((install_bridge)) && create_initial_account

# ------------------------------------------------------------ Dienste starten

http_body() {
    local port=$1 path=$2
    if command -v curl >/dev/null 2>&1; then
        curl --fail --silent --show-error --max-time 2 "http://127.0.0.1:$port$path"
    elif command -v wget >/dev/null 2>&1; then
        wget --quiet --timeout=2 --output-document=- "http://127.0.0.1:$port$path"
    elif command -v timeout >/dev/null 2>&1; then
        timeout 2 bash -c '
            exec 3<>"/dev/tcp/127.0.0.1/$1"
            printf "GET %s HTTP/1.0\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n" "$2" >&3
            IFS= read -r status <&3
            [[ "$status" == HTTP/*" 200 "* ]] || exit 1
            while IFS= read -r header <&3; do
                [[ "${header%$'\r'}" == "" ]] && break
            done
            cat <&3
        ' -- "$port" "$path"
    else
        return 1
    fi
}

bridge_status_json=""
bridge_config_json=""
observed_local_state="UNBEKANNT"
local_runtime_validated=0

json_string_field() {
    local json=$1 field=$2
    printf '%s' "$json" \
        | sed -n 's/.*"'"$field"'"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p'
}

json_number_field() {
    local json=$1 field=$2
    printf '%s' "$json" \
        | sed -n 's/.*"'"$field"'"[[:space:]]*:[[:space:]]*\([0-9][0-9]*\).*/\1/p'
}

target_runtime_state() {
    local id=$1
    printf '%s' "$bridge_status_json" \
        | sed -n 's/.*"targetId"[[:space:]]*:[[:space:]]*"'"$id"'"[^}]*"state"[[:space:]]*:[[:space:]]*"\([A-Z_]*\)".*/\1/p'
}

endpoint_authority() {
    local endpoint=$1 authority
    [[ "$endpoint" == *://* ]] || return 0
    authority=${endpoint#*://}
    authority=${authority%%/*}
    [[ -n "$authority" ]] && printf '%s' "$authority"
}

local_output_connected() {
    [[ "$(target_runtime_state local)" == "CONNECTED" ]]
}

observe_local_output() {
    local attempts=${WINLAUFEN_INSTALL_TEST_DIAGNOSTIC_ATTEMPTS:-3} attempt
    for attempt in $(seq 1 "$attempts"); do
        bridge_status_json=$(http_body "$WINLAUFEN_CONTROL_PORT" "/api/v1/status" 2>/dev/null || true)
        observed_local_state=$(target_runtime_state local)
        [[ -n "$observed_local_state" ]] || observed_local_state="UNBEKANNT"
        local_output_connected && return 0
        ((attempt < attempts)) && sleep 1
    done
    # Ein nicht verbundener Datenpfad ist Betriebsstatus, kein Installationsfehler.
    return 0
}

collect_bridge_diagnostics() {
    bridge_config_json=$(http_body "$WINLAUFEN_CONTROL_PORT" "/api/v1/config" 2>/dev/null || true)
    if [[ "$PROFILE" == "all-in-one" ]]; then
        observe_local_output
    else
        bridge_status_json=$(http_body "$WINLAUFEN_CONTROL_PORT" "/api/v1/status" 2>/dev/null || true)
    fi
}

report_bridge_diagnostics() {
    local source_host source_port source_state targets target id type enabled endpoint authority state
    if [[ -z "$bridge_config_json" || -z "$bridge_status_json" ]]; then
        cat <<EOF
  WARNUNG: Der aktuelle Bridge-Verbindungsstatus konnte nicht gelesen werden.
  Die lokale Installation ist erfolgreich; Betriebsstatus später in Bridge Control prüfen.
EOF
        return 0
    fi

    source_host=$(json_string_field "$bridge_config_json" sourceHost)
    source_port=$(json_number_field "$bridge_config_json" sourcePort)
    source_state=$(json_string_field "$bridge_status_json" sourceHealth)
    [[ -n "$source_host" ]] || source_host="unbekannt"
    [[ -n "$source_port" ]] || source_port=$WINLAUFEN_SOURCE_PORT
    [[ -n "$source_state" ]] || source_state="UNBEKANNT"

    echo "WinLaufen-Quelle:"
    if [[ "$source_state" == "CONNECTED" ]]; then
        echo "  OK: CONNECTED"
    else
        echo "  WARNUNG: $source_state"
    fi
    echo "  Ziel: $source_host:$source_port"
    if [[ "$source_state" != "CONNECTED" ]]; then
        cat <<EOF

  Die Bridge wurde erfolgreich installiert. WinLaufen ist derzeit nicht verbunden.
  Nächste Schritte:
  - In WinLaufen die Wettkampfdatei öffnen und Abwicklung → Sprecher-PC… → Verbinden
    wählen; die Bridge verbindet sich danach nach wenigen Sekunden von selbst.
  - Host/IP in Bridge Control prüfen.
  - TCP $WINLAUFEN_SOURCE_PORT zwischen Bridge und WinLaufen-PC prüfen.
  - Falls WinLaufen auf einem anderen Rechner läuft, dessen Host/IP in Bridge Control eintragen.
EOF
    fi

    echo
    echo "Output Targets:"
    targets=$(printf '%s' "$bridge_config_json" \
        | sed -n 's/.*"targets"[[:space:]]*:[[:space:]]*\[\(.*\)\][[:space:]]*,[[:space:]]*"presentation".*/\1/p')
    if [[ -z "$targets" ]]; then
        echo "  HINWEIS: keine Output Targets konfiguriert."
        echo "  Targets können später in Bridge Control eingetragen werden."
        return 0
    fi

    while IFS= read -r target; do
        [[ -n "$target" ]] || continue
        id=$(json_string_field "$target" id)
        type=$(json_string_field "$target" type)
        enabled=$(printf '%s' "$target" \
            | sed -n 's/.*"enabled"[[:space:]]*:[[:space:]]*\(true\|false\).*/\1/p')
        endpoint=$(json_string_field "$target" endpoint)
        state=$(target_runtime_state "$id")
        [[ -n "$state" ]] || state="UNBEKANNT"

        echo
        echo "  Output Target:"
        echo "    ID: $id"
        echo "    Typ: $type"
        echo "    Endpoint: $endpoint"
        authority=$(endpoint_authority "$endpoint")
        [[ -n "$authority" ]] && echo "    Ziel: $authority"
        if [[ "$enabled" != "true" ]]; then
            echo "    Status: deaktiviert"
        elif [[ "$state" == "CONNECTED" ]]; then
            echo "    OK: CONNECTED"
        else
            echo "    WARNUNG: $state"
            if [[ "$PROFILE" == "all-in-one" && "$id" == "local" ]]; then
                cat <<EOF

    WARNUNG: Der lokale Datenpfad Bridge -> Live Server ist noch nicht verbunden.
    Bridge und Live Server wurden erfolgreich installiert.
    Prüfen Sie Bridge Control und die lokale Target-Konfiguration.
EOF
            else
                cat <<EOF

    Das Target ist derzeit nicht erreichbar. Die Bridge wurde trotzdem erfolgreich installiert.
    Prüfen:
    - Presentation Node installiert und gestartet?
    - Host/IP bzw. URL korrekt?
    - TCP $WINLAUFEN_LIVE_WS_PORT erreichbar?
    - Channel/Secret korrekt?
    - Firewall/VLAN/Router?
EOF
            fi
        fi
    done < <(printf '%s\n' "$targets" | sed 's/},{/}\n{/g')
}

show_installation_report() {
    cat <<EOF

============================================================
$WINLAUFEN_PRODUCT_NAME – $INSTALL_MODE erfolgreich
============================================================
EOF
    if [[ "$INSTALL_MODE" == "Upgrade" ]]; then
        cat <<EOF

AKTUALISIERT
$(((install_bridge)) && echo "  Bridge")
$(((install_live)) && echo "  Live Server")
  systemd-Units
  Kommando winlaufen-web

BEIBEHALTEN
  Konfiguration in $CONFIG_DIR
$([[ -f "$(staged "$CONFIG_DIR/startlist.properties")" ]] && echo "  importierte Startliste")
  Veranstaltungsdaten in $STATE_DIR

UNVERÄNDERT
  WinLaufen
EOF
    else
        cat <<EOF

NEU ANGELEGT
$(((install_bridge)) && echo "  Bridge")
$(((install_live)) && echo "  Live Server")
  Konfiguration in $CONFIG_DIR
  Datenverzeichnis $STATE_DIR
  systemd-Units
  Kommando winlaufen-web (Version, Upgrade, Deinstallation: winlaufen-web --help)

UNVERÄNDERT
  WinLaufen
EOF
    fi
    cat <<EOF

Lokale Komponenten:
EOF
    if ((local_runtime_validated)); then
        if ((install_bridge)) && unit_started "$BRIDGE_UNIT"; then
            cat <<EOF
  OK: Bridge Service             läuft
  OK: Bridge Control             TCP $WINLAUFEN_CONTROL_PORT erreichbar
EOF
        elif ((install_bridge)); then
            echo "  HINWEIS: Bridge Service bleibt gestoppt wie vor dem Upgrade (starten: sudo systemctl start $BRIDGE_UNIT)"
        fi
        if ((install_live)) && unit_started "$LIVE_UNIT"; then
            cat <<EOF
  OK: Live Server                läuft
  OK: Web View                   TCP $WINLAUFEN_LIVE_HTTP_PORT erreichbar
  OK: Live WebSocket             TCP $WINLAUFEN_LIVE_WS_PORT lauscht
EOF
        elif ((install_live)); then
            echo "  HINWEIS: Live Server bleibt gestoppt wie vor dem Upgrade (starten: sudo systemctl start $LIVE_UNIT)"
        fi
    else
        ((install_bridge)) && echo "  HINWEIS: Bridge installiert; Startprüfung wurde übersprungen."
        ((install_live)) && echo "  HINWEIS: Live Server installiert; Startprüfung wurde übersprungen."
    fi

    echo
    echo "Verbindungen / Betriebsbereitschaft:"
    if ((install_bridge)) && ((local_runtime_validated)) && unit_started "$BRIDGE_UNIT"; then
        report_bridge_diagnostics
    elif ((install_bridge)) && ((local_runtime_validated)); then
        echo "  HINWEIS: Bridge gestoppt; Verbindungsstatus nach dem Start mit winlaufen-web --status prüfen."
    elif ((install_bridge)); then
        echo "  HINWEIS: nach dem Dienststart in Bridge Control prüfen."
        if [[ "$PROFILE" == "bridge-only" ]]; then
            echo "  WinLaufen prüfen und mindestens ein Output Target eintragen; dies ist später in Bridge Control möglich."
        fi
    else
        cat <<EOF
  HINWEIS: Bridge-Ingest wartet auf eine Bridge.
  Für entfernte Bridges muss TCP $WINLAUFEN_LIVE_WS_PORT vom Bridge-Rechner erreichbar sein.
  Diesen Presentation Node später auf der Bridge als Output Target eintragen.
EOF
    fi
}

profile_units=()
((install_live)) && profile_units+=("$LIVE_UNIT")
((install_bridge)) && profile_units+=("$BRIDGE_UNIT")

if systemd_operations_enabled; then
    systemctl daemon-reload || { echo "FEHLER: systemd-Konfiguration konnte nicht neu geladen werden." >&2; installation_failed; }
    # Neu angelegte Units werden aktiviert und gestartet, bestehende behalten
    # ihren Autostart; gestartet werden nur Dienste, die vorher liefen.
    for unit in "${profile_units[@]}"; do
        if [[ -z "${unit_existed[$unit]:-}" ]]; then
            systemctl enable "$unit" >/dev/null \
                || { echo "FEHLER: $unit konnte nicht aktiviert werden." >&2; installation_failed; }
            note "Autostart aktiviert (neuer Dienst): $unit"
            started_units+=("$unit")
        elif [[ "${unit_was_active[$unit]}" == 1 ]]; then
            started_units+=("$unit")
        else
            note "Dienst bleibt gestoppt: $unit (vorher ${unit_was_state[$unit]:-unbekannt}, Autostart ${unit_was_enabled[$unit]:-unbekannt})"
        fi
    done
    for unit in "${started_units[@]}"; do
        systemctl reset-failed "$unit" >/dev/null 2>&1 || true
        systemctl restart "$unit" \
            || { echo "FEHLER: $unit konnte nicht gestartet werden." >&2; show_service_diagnostics "$unit"; installation_failed; }
        note "Dienst gestartet: $unit"
    done
    validate_units "${started_units[@]}" || installation_failed
    local_runtime_validated=1
    # Laufende Instanzen (#15) übernehmen das neue Programm; gestoppte bleiben
    # gestoppt. Ein Fehler hier betrifft nur diese Instanz und rollt nichts zurück.
    if [[ "$PROFILE" == "presentation-node" ]]; then
        while read -r name; do
            [[ -n "$name" ]] || continue
            unit=$(instance_unit "$name")
            systemctl is-active --quiet "$unit" 2>/dev/null || continue
            if systemctl restart "$unit" && wait_for_active_unit "$unit"; then
                note "Instanz neu gestartet: $unit"
            else
                echo "FEHLER: Instanz $unit läuft nach dem Upgrade nicht (journalctl -u $unit)." >&2
            fi
        done < <(instance_names)
    fi
    unit_started "$BRIDGE_UNIT" && collect_bridge_diagnostics
fi

# Erfolgreich: Die Sicherung des bisherigen Standes wird nicht mehr gebraucht.
if ((rollback_armed)); then
    rollback_armed=0
    rm -rf -- "$(staged "$ROLLBACK_DIR")"
fi

# ------------------------------------------------------------ Abschlussmeldung

show_installation_report

addresses=$(local_addresses || true)
if [[ -n "${addresses:-}" ]]; then
    echo
    echo "Aktuell erkannte lokale IP-Adressen dieses Rechners (nur Hinweis,"
    echo "es wird nichts davon dauerhaft gespeichert):"
    while read -r address; do
        [[ -n "$address" ]] || continue
        ((install_bridge)) && echo "  Bridge Control: http://$address:$WINLAUFEN_CONTROL_PORT/"
        if ((install_live)); then
            echo "  Web View:       http://$address:$WINLAUFEN_LIVE_HTTP_PORT/"
            echo "  Output Target:  ws://$address:$WINLAUFEN_LIVE_WS_PORT$WINLAUFEN_INGEST_PATH_PREFIX$WINLAUFEN_LIVE_CHANNEL"
        fi
    done <<< "$addresses"
fi

show_firewall_notice

if [[ -n "$initial_account" ]]; then
    cat <<EOF

Anmeldung an Bridge Control (wird nur jetzt angezeigt, bitte notieren):
  ${initial_account#Bridge Control: }
Ändern: sudo winlaufen-web --reset-admin-password
EOF
fi

if ((install_live)); then
    cat <<EOF

Bridges auf anderen Rechnern schreiben erst nach einer Freigabe an diesen Live
Server: sudo winlaufen-web --status zeigt wartende Bridges mit Kennung,
sudo winlaufen-web --approve <Kennung> gibt sie frei.
EOF
fi
