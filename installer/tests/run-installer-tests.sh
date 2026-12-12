#!/usr/bin/env bash
# Automatisierte Prüfungen für den rollenbasierten Installer.
#
#   ./installer/tests/run-installer-tests.sh
#
# Der Linux-Installer wird dazu mit --staging-root in ein Temporärverzeichnis
# ausgeführt: ohne root, ohne systemd, ohne Netzwerkzugriff. Der
# Windows-Installer wird statisch geprüft, weil auf dieser Plattform kein echter
# Windows-Lauf möglich ist.
set -uo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)
repository_root=$(cd -- "$script_dir/../.." && pwd -P)
installer_linux="$repository_root/installer/linux/install.sh"
installer_windows="$repository_root/installer/windows/Install-WinLaufenWeb.ps1"
uninstaller_windows="$repository_root/installer/windows/Uninstall-WinLaufenWeb.ps1"
uninstaller_linux="$repository_root/installer/linux/uninstall.sh"
cli_linux="$repository_root/installer/linux/winlaufen-web"
manifest="$repository_root/installer/common/dist-manifest.env"
windows_legacy_fixture="$repository_root/installer/tests/fixtures/windows-legacy-java-crlf.properties"
java_version_fixtures="$repository_root/installer/tests/fixtures/java-version"

# shellcheck source=../common/dist-manifest.env
source "$manifest"

passed=0
failed=0
work=$(mktemp -d /tmp/winlaufen-installer-tests.XXXXXX) || exit 1
listener_pids=()
cleanup() {
    local pid
    for pid in "${listener_pids[@]:-}"; do
        [[ -n "$pid" ]] && kill "$pid" 2>/dev/null || true
    done
    rm -rf -- "$work"
}
trap cleanup EXIT HUP INT TERM

ok()   { printf 'PASS  %s\n' "$1"; passed=$((passed + 1)); }
bad()  { printf 'FAIL  %s\n        %s\n' "$1" "${2:-}" >&2; failed=$((failed + 1)); }

assert_file()      { [[ -f "$1" ]] && ok "$2" || bad "$2" "Datei fehlt: $1"; }
assert_no_file()   { [[ ! -e "$1" ]] && ok "$2" || bad "$2" "Datei sollte fehlen: $1"; }
assert_contains()  { grep -qF -- "$2" "$1" 2>/dev/null && ok "$3" || bad "$3" "'$2' fehlt in $1"; }
assert_absent()    { ! grep -qF -- "$2" "$1" 2>/dev/null && ok "$3" || bad "$3" "'$2' unerwartet in $1"; }
assert_equals()    { [[ "$1" == "$2" ]] && ok "$3" || bad "$3" "erwartet '$2', erhalten '$1'"; }
expect_exit() {
    local expected=$1 label=$2
    shift 2
    "$@" > "$work/exit.log" 2>&1
    assert_equals "$?" "$expected" "$label"
}

start_listener() {
    local port=$1
    # Ein bereits belegter Port erfüllt die Testvorbedingung ebenfalls. Das
    # hält die Suite wiederholbar, ohne einen fremden Listener anzufassen.
    if python3 - "$port" <<'PY'
import socket
import sys

probe = socket.socket()
probe.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
try:
    probe.bind(("0.0.0.0", int(sys.argv[1])))
except OSError:
    raise SystemExit(0)
finally:
    probe.close()
raise SystemExit(1)
PY
    then
        started_listener_pid=""
        return 0
    fi

    python3 - "$port" <<'PY' &
import socket
import sys

listener = socket.socket()
listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
listener.bind(("0.0.0.0", int(sys.argv[1])))
listener.listen()
while True:
    connection, _ = listener.accept()
    connection.close()
PY
    started_listener_pid=$!
    listener_pids+=("$started_listener_pid")
    local attempt
    for attempt in $(seq 1 30); do
        kill -0 "$started_listener_pid" 2>/dev/null || return 1
        (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null \
            && { exec 3<&-; exec 3>&-; return 0; }
        sleep .1
    done
    return 1
}

stop_listener() {
    local pid=$1
    [[ -n "$pid" ]] || return 0
    kill "$pid" 2>/dev/null || true
    wait "$pid" 2>/dev/null || true
}

# Fake-Artefakte, damit die Tests keinen Maven-Build benötigen.
fake_dist="$work/dist"
mkdir -p "$fake_dist/lib"
printf 'fake bridge jar\n' > "$fake_dist/lib/$WINLAUFEN_BRIDGE_JAR"
printf 'fake live jar\n' > "$fake_dist/lib/$WINLAUFEN_LIVE_JAR"

install_log=""

run_install() {
    local profile=$1 root=$2
    shift 2
    install_log="$work/$(basename "$root").log"
    bash "$installer_linux" --profile "$profile" --staging-root "$root" --no-systemd \
        --dist "$fake_dist" "$@" > "$install_log" 2>&1
    local status=$?
    if ((status != 0)); then
        bad "Installer-Lauf ($profile)" "Exitcode $status, Log: $(tail -3 "$install_log" | tr '\n' ' ')"
    fi
    return $status
}

assert_port_conflict() {
    local profile=$1 port=$2 purpose=$3 label=$4
    local root="$work/conflict-$port"
    start_listener "$port" || { bad "$label" "Test-Listener auf TCP $port konnte nicht starten"; return; }
    local pid=$started_listener_pid log="$work/conflict-$port.log"
    # --check-ports erzwingt den Preflight auch im Staging-Lauf. Genau dieser Test
    # prueft die Meldung, die eine produktive Installation ausgibt.
    bash "$installer_linux" --profile "$profile" --staging-root "$root" --no-systemd \
        --check-ports --dist "$fake_dist" > "$log" 2>&1
    local status=$?
    stop_listener "$pid"

    ((status != 0)) && ok "$label: Exit-Code ungleich 0" \
        || bad "$label: Exit-Code ungleich 0" "Installer war trotz Portkonflikt erfolgreich"
    assert_contains "$log" "TCP-Port $port ist bereits belegt" "$label: Portnummer wird genannt"
    assert_contains "$log" "Benötigt für: $purpose" "$label: Portzweck wird genannt"
    assert_contains "$log" "Die Installation wurde nicht erfolgreich abgeschlossen" \
        "$label: Fehlschlag wird eindeutig gemeldet"
    assert_absent "$log" "Installation erfolgreich" "$label: keine Erfolgsmeldung"
}

assert_failed_service_start() {
    local fake_bin="$work/fake-systemd-bin"
    local root="$work/service-start-failure"
    local log="$work/service-start-failure.log"
    mkdir -p "$fake_bin"
    cat > "$fake_bin/systemctl" <<'EOF'
#!/usr/bin/env bash
case "$1" in
    is-active)
        echo failed
        exit 1
        ;;
    status)
        echo "simulierter systemd-Status: failed"
        exit 3
        ;;
    *)
        exit 0
        ;;
esac
EOF
    chmod +x "$fake_bin/systemctl"

    PATH="$fake_bin:$PATH" WINLAUFEN_INSTALL_TEST_SYSTEMD=1 \
        bash "$installer_linux" --profile bridge-only --staging-root "$root" \
        --dist "$fake_dist" > "$log" 2>&1
    local status=$?

    ((status != 0)) && ok "Fehlgeschlagener Service-Start: Exit-Code ungleich 0" \
        || bad "Fehlgeschlagener Service-Start: Exit-Code ungleich 0" \
            "Installer war trotz inaktivem Dienst erfolgreich"
    assert_contains "$log" "winlaufen-bridge.service ist nach der Startphase nicht active" \
        "Fehlgeschlagener Service-Start nennt den betroffenen Dienst"
    assert_contains "$log" "Die Installation wurde nicht erfolgreich abgeschlossen" \
        "Fehlgeschlagener Service-Start wird eindeutig gemeldet"
    assert_absent "$log" "Installation erfolgreich" \
        "Fehlgeschlagener Service-Start erzeugt keine Erfolgsmeldung"
}

assert_unreachable_local_http() {
    local fake_bin="$work/fake-unreachable-http"
    local root="$work/unreachable-http"
    local log="$work/unreachable-http.log"
    mkdir -p "$fake_bin"
    cat > "$fake_bin/systemctl" <<'EOF'
#!/usr/bin/env bash
case "$1" in
    is-active) [[ " $* " == *" --quiet "* ]] || echo active; exit 0 ;;
    show) echo 0; exit 0 ;;
    status) echo "simulierter systemd-Status: active"; exit 0 ;;
    *) exit 0 ;;
esac
EOF
    cat > "$fake_bin/curl" <<'EOF'
#!/usr/bin/env bash
exit 7
EOF
    chmod +x "$fake_bin/systemctl" "$fake_bin/curl"

    PATH="$fake_bin:$PATH" WINLAUFEN_INSTALL_TEST_SYSTEMD=1 \
        WINLAUFEN_INSTALL_TEST_START_ATTEMPTS=1 \
        bash "$installer_linux" --profile bridge-only --staging-root "$root" \
        --dist "$fake_dist" > "$log" 2>&1
    local status=$?

    ((status != 0)) && ok "Nicht erreichbares lokales Bridge Control: Exit-Code ungleich 0" \
        || bad "Nicht erreichbares lokales Bridge Control: Exit-Code ungleich 0"
    assert_contains "$log" "Bridge Control ist lokal auf TCP-Port" \
        "Nicht erreichbares lokales Bridge Control bleibt ein Installationsfehler"
    assert_absent "$log" "Installation erfolgreich" \
        "Lokaler HTTP-Fehler erzeugt keine Erfolgsmeldung"
}

assert_restart_loop() {
    local fake_bin="$work/fake-restart-loop"
    local root="$work/restart-loop"
    local log="$work/restart-loop.log"
    mkdir -p "$fake_bin"
    cat > "$fake_bin/systemctl" <<'EOF'
#!/usr/bin/env bash
case "$1" in
    is-active) [[ " $* " == *" --quiet "* ]] || echo active; exit 0 ;;
    show) echo 1; exit 0 ;;
    status) echo "simulierter systemd-Status: active, Neustart erkannt"; exit 0 ;;
    *) exit 0 ;;
esac
EOF
    cat > "$fake_bin/curl" <<'EOF'
#!/usr/bin/env bash
printf '<html>ok</html>'
EOF
    chmod +x "$fake_bin/systemctl" "$fake_bin/curl"

    PATH="$fake_bin:$PATH" WINLAUFEN_INSTALL_TEST_SYSTEMD=1 \
        WINLAUFEN_INSTALL_TEST_START_ATTEMPTS=1 \
        WINLAUFEN_INSTALL_TEST_STABILITY_SECONDS=0 \
        bash "$installer_linux" --profile bridge-only --staging-root "$root" \
        --dist "$fake_dist" > "$log" 2>&1
    local status=$?

    ((status != 0)) && ok "Restart-Loop: Exit-Code ungleich 0" \
        || bad "Restart-Loop: Exit-Code ungleich 0"
    assert_contains "$log" "während der Startphase neu gestartet" \
        "Restart-Loop bleibt ein Installationsfehler"
    assert_absent "$log" "Installation erfolgreich" \
        "Restart-Loop erzeugt keine Erfolgsmeldung"
}

diagnostic_case=0
diagnostic_log=""

run_simulated_operational_report() {
    local profile=$1 source_state=$2 targets_json=$3 outputs_json=$4 label=$5
    diagnostic_case=$((diagnostic_case + 1))
    local fake_bin="$work/fake-operational-$diagnostic_case"
    local root="$work/operational-$diagnostic_case"
    local log="$work/operational-$diagnostic_case.log"
    mkdir -p "$fake_bin"
    cat > "$fake_bin/systemctl" <<'EOF'
#!/usr/bin/env bash
case "$1" in
    is-active)
        [[ " $* " == *" --quiet "* ]] || echo active
        exit 0
        ;;
    show)
        [[ " $* " == *" NRestarts "* || " $* " == *"property=NRestarts"* ]] && echo 0
        exit 0
        ;;
    status)
        echo "simulierter systemd-Status: active"
        exit 0
        ;;
    *)
        exit 0
        ;;
esac
EOF
    cat > "$fake_bin/curl" <<'EOF'
#!/usr/bin/env bash
url=${!#}
if [[ "$url" == */api/v1/status ]]; then
    printf '{"sourceHealth":"%s","outputs":%s}' \
        "${WINLAUFEN_INSTALL_TEST_SOURCE_STATE:-DISCONNECTED}" \
        "${WINLAUFEN_INSTALL_TEST_OUTPUTS_JSON:-[]}"
elif [[ "$url" == */api/v1/config ]]; then
    printf '{"sourceType":"WINLAUFEN","sourceHost":"%s","sourcePort":4444,"targets":%s,"presentation":{}}' \
        "${WINLAUFEN_INSTALL_TEST_SOURCE_HOST:-192.168.95.10}" \
        "${WINLAUFEN_INSTALL_TEST_TARGETS_JSON:-[]}"
else
    printf '<html>ok</html>'
fi
EOF
    chmod +x "$fake_bin/systemctl" "$fake_bin/curl"

    PATH="$fake_bin:$PATH" \
        WINLAUFEN_INSTALL_TEST_SYSTEMD=1 \
        WINLAUFEN_INSTALL_TEST_START_ATTEMPTS=1 \
        WINLAUFEN_INSTALL_TEST_DIAGNOSTIC_ATTEMPTS=1 \
        WINLAUFEN_INSTALL_TEST_STABILITY_SECONDS=0 \
        WINLAUFEN_INSTALL_TEST_SOURCE_STATE="$source_state" \
        WINLAUFEN_INSTALL_TEST_TARGETS_JSON="$targets_json" \
        WINLAUFEN_INSTALL_TEST_OUTPUTS_JSON="$outputs_json" \
        bash "$installer_linux" --profile "$profile" --staging-root "$root" \
        --dist "$fake_dist" > "$log" 2>&1
    local status=$?

    ((status == 0)) && ok "$label: Exit-Code 0" \
        || bad "$label: Exit-Code 0" "Exitcode $status"
    assert_contains "$log" "Erstinstallation erfolgreich" "$label: Erfolgsmeldung"
    assert_absent "$log" "Die Installation wurde nicht erfolgreich abgeschlossen" \
        "$label: Verbindungsstatus erzeugt keinen Installationsfehler"
    diagnostic_log=$log
}

echo "=== Syntaxprüfung ==="
for script in "$installer_linux" "$uninstaller_linux" "$cli_linux" \
              "$repository_root/installer/common/build-dist.sh" \
              "$repository_root/installer/tests/run-installer-tests.sh"; do
    bash -n "$script" 2>/dev/null && ok "bash -n $(basename "$script")" \
        || bad "bash -n $(basename "$script")" "Syntaxfehler"
done

echo
echo "=== Profilabhängiger Port-Preflight ==="
assert_port_conflict all-in-one "$WINLAUFEN_LIVE_HTTP_PORT" "Web View / HTTP" \
    "All-in-One erkennt belegten HTTP-Port"
assert_port_conflict presentation-node "$WINLAUFEN_LIVE_WS_PORT" "Live WebSocket / Bridge Ingest" \
    "Presentation Node erkennt belegten WebSocket-Port"
assert_port_conflict bridge-only "$WINLAUFEN_CONTROL_PORT" "Bridge Control" \
    "Bridge only erkennt belegten Bridge-Control-Port"

start_listener "$WINLAUFEN_LIVE_HTTP_PORT"
http_listener=$started_listener_pid
start_listener "$WINLAUFEN_LIVE_WS_PORT"
ws_listener=$started_listener_pid
root="$work/bridge-ignores-live-ports"
if run_install bridge-only "$root"; then
    ok "Bridge only prüft keine Live-Server-Ports"
fi
stop_listener "$http_listener"
stop_listener "$ws_listener"

start_listener "$WINLAUFEN_CONTROL_PORT"
control_listener=$started_listener_pid
root="$work/presentation-ignores-control-port"
if run_install presentation-node "$root"; then
    ok "Presentation Node prüft keinen Bridge-Control-Port"
fi
stop_listener "$control_listener"

start_listener "$WINLAUFEN_SOURCE_PORT"
source_listener=$started_listener_pid
root="$work/source-port-is-remote"
if run_install all-in-one "$root"; then
    ok "TCP 4444 wird nicht als lokaler Listener von Sprecher-Web geprüft"
fi
stop_listener "$source_listener"

echo
echo "=== Fehlgeschlagener Service-Start ==="
assert_failed_service_start
assert_unreachable_local_http
assert_restart_loop

echo
echo "=== Installation und Betriebsbereitschaft sind getrennt ==="
local_target='[{"id":"local","type":"LOCAL","enabled":true,"endpoint":"ws://127.0.0.1:44441/bridge/v1/channels/local","channelId":"local","secretConfigured":true}]'
local_connected='[{"targetId":"local","state":"CONNECTED"}]'
local_disconnected='[{"targetId":"local","state":"DISCONNECTED"}]'
external_target='[{"id":"presentation-1","type":"SELFHOST","enabled":true,"endpoint":"ws://192.168.95.30:44441/bridge/v1/channels/race","channelId":"race","secretConfigured":true}]'
external_disconnected='[{"targetId":"presentation-1","state":"RETRY_WAIT"}]'
disabled_target='[{"id":"backup","type":"SELFHOST","enabled":false,"endpoint":"ws://192.168.95.31:44441/bridge/v1/channels/backup","channelId":"backup","secretConfigured":true}]'
disabled_runtime='[{"targetId":"backup","state":"DISABLED"}]'
# Temporärer Selfhost-Presentation-Node auf einer Cloud-VM mit öffentlicher IPv4.
cloud_target='[{"id":"selfhost-203-0-113-7-local","type":"SELFHOST","enabled":true,"endpoint":"ws://203.0.113.7:44441/bridge/v1/channels/local","channelId":"local","secretConfigured":true}]'
cloud_connected='[{"targetId":"selfhost-203-0-113-7-local","state":"CONNECTED"}]'

run_simulated_operational_report all-in-one DISCONNECTED "$local_target" "$local_connected" \
    "All-in-One: Source DISCONNECTED, local CONNECTED"
assert_contains "$diagnostic_log" "WARNUNG: DISCONNECTED" \
    "All-in-One meldet die getrennte WinLaufen-Quelle als Warnung"
assert_contains "$diagnostic_log" "ID: local" "All-in-One meldet das lokale Target"
assert_contains "$diagnostic_log" "Ziel: 127.0.0.1:44441" \
    "All-in-One leitet Host und Port des lokalen Targets ab"
assert_contains "$diagnostic_log" "OK: CONNECTED" "All-in-One meldet local CONNECTED"

run_simulated_operational_report all-in-one DISCONNECTED "$local_target" "$local_disconnected" \
    "All-in-One: Source und local DISCONNECTED"
assert_contains "$diagnostic_log" "lokale Datenpfad Bridge -> Live Server ist noch nicht verbunden" \
    "All-in-One hebt den getrennten lokalen Datenpfad deutlich hervor"
assert_contains "$diagnostic_log" "Bridge und Live Server wurden erfolgreich installiert" \
    "All-in-One trennt Local-Target-Warnung vom Installationserfolg"

run_simulated_operational_report all-in-one CONNECTED "$local_target" "$local_connected" \
    "All-in-One: Source und local CONNECTED"
assert_contains "$diagnostic_log" "WinLaufen-Quelle:" "All-in-One meldet die Quelle"
assert_contains "$diagnostic_log" "Ziel: 192.168.95.10:4444" \
    "All-in-One meldet konfigurierten WinLaufen-Host und Port"
[[ $(grep -cF 'OK: CONNECTED' "$diagnostic_log") -ge 2 ]] \
    && ok "All-in-One meldet Quelle und local positiv" \
    || bad "All-in-One meldet Quelle und local positiv"

run_simulated_operational_report bridge-only DISCONNECTED "$external_target" "$external_disconnected" \
    "Bridge only: Source und externes Target getrennt"
assert_contains "$diagnostic_log" "WARNUNG: RETRY_WAIT" \
    "Bridge only meldet das nicht erreichbare Target"
assert_contains "$diagnostic_log" "Ziel: 192.168.95.30:44441" \
    "Bridge only leitet Host und Port des externen Targets ab"
assert_contains "$diagnostic_log" "Presentation Node installiert und gestartet?" \
    "Bridge only nennt neutrale nächste Schritte"

run_simulated_operational_report bridge-only CONNECTED "$external_target" "$external_disconnected" \
    "Bridge only: Source verbunden, externes Target getrennt"
assert_contains "$diagnostic_log" "OK: CONNECTED" "Bridge only meldet die verbundene Quelle"
assert_contains "$diagnostic_log" "WARNUNG: RETRY_WAIT" \
    "Bridge only lässt ein getrenntes Target den Erfolg nicht blockieren"

run_simulated_operational_report bridge-only CONNECTED "$disabled_target" "$disabled_runtime" \
    "Bridge only: deaktiviertes Target"
assert_contains "$diagnostic_log" "Status: deaktiviert" \
    "Ein deaktiviertes Target wird neutral gemeldet"
assert_absent "$diagnostic_log" "WARNUNG: DISABLED" \
    "Ein deaktiviertes Target erzeugt keine Warnung"

run_simulated_operational_report bridge-only CONNECTED "$cloud_target" "$cloud_connected" \
    "Bridge only: temporärer Selfhost-Node an öffentlicher IPv4"
assert_contains "$diagnostic_log" "ID: selfhost-203-0-113-7-local" \
    "Die aus Adresse und Channel abgeleitete Target-ID erscheint unverändert im Bericht"
assert_contains "$diagnostic_log" "Ziel: 203.0.113.7:44441" \
    "Ein Selfhost-Target an öffentlicher IPv4 wird als gültiges Ziel gemeldet"

run_simulated_operational_report presentation-node DISCONNECTED '[]' '[]' \
    "Presentation Node ohne verbundene Bridge"
assert_contains "$diagnostic_log" "Bridge-Ingest wartet auf eine Bridge" \
    "Presentation Node meldet den wartenden Ingest neutral"
assert_contains "$diagnostic_log" "TCP 44440 erreichbar" \
    "Presentation Node meldet den lokalen HTTP-Endpunkt"
assert_contains "$diagnostic_log" "TCP 44441 lauscht" \
    "Presentation Node meldet den lokalen WebSocket-Listener"

echo
echo "=== Linux: All-in-One erzeugt Bridge + Live Server ==="
root="$work/all-in-one"
if run_install all-in-one "$root"; then
    assert_file "$root/opt/winlaufen-web/lib/$WINLAUFEN_BRIDGE_JAR" "All-in-One installiert Bridge-Artefakt"
    assert_file "$root/opt/winlaufen-web/lib/$WINLAUFEN_LIVE_JAR" "All-in-One installiert Live-Server-Artefakt"
    assert_file "$root/etc/systemd/system/winlaufen-bridge.service" "All-in-One erzeugt Bridge-Service"
    assert_file "$root/etc/systemd/system/winlaufen-live-server.service" "All-in-One erzeugt Live-Server-Service"
    for unit in winlaufen-bridge.service winlaufen-live-server.service; do
        assert_contains "$root/etc/systemd/system/$unit" "SuccessExitStatus=143" \
            "$unit wertet den regulären Stopp nicht als Fehler"
        # #209: Das Paket enthält keine README; die Unit zeigt auf die Anleitung im Repository.
        assert_contains "$root/etc/systemd/system/$unit" "Documentation=$WINLAUFEN_DOCUMENTATION_URL" \
            "$unit zeigt auf eine vorhandene Anleitung"
        assert_absent "$root/etc/systemd/system/$unit" "README.md" "$unit verweist nicht auf eine fehlende README"
    done

    config="$root/etc/winlaufen-web/bridge.properties"
    assert_file "$config" "All-in-One erzeugt Bridge-Konfiguration"
    assert_contains "$config" "source.host=$WINLAUFEN_DEFAULT_SOURCE_HOST" \
        "All-in-One: lokaler WinLaufen-Endpunkt als Default"
    assert_contains "$config" "outputs.count=1" "All-in-One: genau ein Output Target"
    assert_contains "$config" "outputs.0.type=LOCAL" "All-in-One: Target-Typ LOCAL"
    assert_contains "$config" \
        "outputs.0.endpoint=ws://127.0.0.1:$WINLAUFEN_LIVE_WS_PORT$WINLAUFEN_INGEST_PATH_PREFIX$WINLAUFEN_LIVE_CHANNEL" \
        "All-in-One: lokales Target nutzt den regulären Bridge->Live-Server-Pfad"
    assert_contains "$config" "bridge.control.port=$WINLAUFEN_CONTROL_PORT" "All-in-One: Bridge-Control-Port"
    assert_contains "$config" "bridge.control.bind=$WINLAUFEN_CONTROL_BIND" \
        "All-in-One: Bridge Control bindet für den LAN-Zugriff"
    assert_equals "$(stat -c '%a' "$root/etc/winlaufen-web")" "770" \
        "Konfigurationsverzeichnis erlaubt atomare Updates durch die Dienstgruppe"
    assert_equals "$(stat -c '%a' "$config")" "640" \
        "Bridge-Konfiguration bleibt restriktiv"

    # Eine frisch erzeugte Konfiguration darf keine kaputten Zeichen enthalten. Auf
    # Windows entstanden sie, weil der Installer selbst in der falschen Codepage
    # gelesen wurde; die Kommentare sind deshalb jetzt ASCII und damit unabhängig
    # davon, wie irgendein Werkzeug die Datei liest.
    if iconv -f ASCII -t ASCII "$config" >/dev/null 2>&1; then
        ok "Frische Bridge-Konfiguration ist reines ASCII"
    else
        bad "Frische Bridge-Konfiguration ist reines ASCII" \
            "$(iconv -f ASCII -t ASCII "$config" 2>&1 | tail -1)"
    fi
    assert_absent "$config" 'Ã' "Frische Bridge-Konfiguration enthält keine Mojibake-Sequenz Ã"
    assert_absent "$config" 'Â' "Frische Bridge-Konfiguration enthält keine Mojibake-Sequenz Â"
    assert_contains "$config" "# $WINLAUFEN_PRODUCT_NAME - Bridge (Rolle: All-in-One)" \
        "Frische Bridge-Konfiguration nennt Produkt und Rolle"
    assert_contains "$config" "# Erstellt bei der Installation." \
        "Frische Bridge-Konfiguration nennt ihre Herkunft"
    assert_contains "$config" "# Konfiguration und Status: http://<bridge-ip>:$WINLAUFEN_CONTROL_PORT/" \
        "Frische Bridge-Konfiguration nennt Bridge Control"
    assert_contains "$config" "competition.timezone" \
        "Frische Bridge-Konfiguration nennt die erweiterte Einstellung für das Ausland"

    # Der erste Lauf auf einem leeren Ziel muss sich als Erstinstallation zu erkennen
    # geben und nichts als "beibehalten" ausgeben, was es vorher nicht gab.
    assert_contains "$install_log" "Erstinstallation" "Erster Lauf meldet eine Erstinstallation"
    assert_contains "$install_log" "NEU: Bridge-Programm" "Erster Lauf legt die Bridge neu an"
    assert_contains "$install_log" "NEU: bridge.properties" \
        "Erster Lauf legt die Bridge-Konfiguration neu an"
    assert_contains "$install_log" "NEU ANGELEGT" "Erster Lauf fasst als Erstinstallation zusammen"
    assert_absent "$install_log" "BEIBEHALTEN" "Erster Lauf behauptet nichts beibehalten zu haben"
    assert_contains "$install_log" "Die vorhandene WinLaufen-Installation wird nicht verändert" \
        "Erster Lauf nennt WinLaufen ausdrücklich als unverändert"
    atomic_update=$(mktemp "$root/etc/winlaufen-web/config.properties.XXXXXX")
    cp -- "$config" "$atomic_update"
    printf 'presentation.showNation=true\n' >> "$atomic_update"
    mv -f -- "$atomic_update" "$config"
    assert_contains "$config" "presentation.showNation=true" \
        "Atomare Konfigurationsaktualisierung im geschützten Verzeichnis funktioniert"
    assert_absent "$config" "44443" "All-in-One wählt keinen Ersatzport"
    assert_absent "$config" "44444" "All-in-One wählt keinen weiteren Ersatzport"

    unit="$root/etc/systemd/system/winlaufen-bridge.service"
    assert_contains "$unit" "/opt/winlaufen-web/lib/$WINLAUFEN_BRIDGE_JAR" "Bridge-Service zeigt auf das Bridge-Artefakt"
    assert_contains "$unit" "-D$WINLAUFEN_BRIDGE_CONFIG_PROPERTY=/etc/winlaufen-web/bridge.properties" \
        "Bridge-Service verweist auf die systemweite Konfiguration"
    assert_contains "$unit" "-D$WINLAUFEN_BRIDGE_RECORDINGS_PROPERTY=/var/lib/winlaufen-web/recordings" \
        "Bridge-Service legt Rohdatenaufzeichnungen im Arbeitsverzeichnis ab, nicht unter /etc"
    assert_contains "$unit" "WantedBy=multi-user.target" "Bridge-Service startet beim Boot"
    assert_contains "$unit" "User=winlaufen" "Bridge-Service läuft nicht als root"
    assert_absent "$unit" "User=root" "Bridge-Service fordert keine Root-Rechte an"

    live_unit="$root/etc/systemd/system/winlaufen-live-server.service"
    assert_contains "$live_unit" "/opt/winlaufen-web/lib/$WINLAUFEN_LIVE_JAR" "Live-Service zeigt auf das Live-Server-Artefakt"
    assert_contains "$live_unit" "WantedBy=multi-user.target" "Live-Service startet beim Boot"
    assert_contains "$live_unit" "User=winlaufen" "Live-Service läuft nicht als root"

    assert_file "$root/etc/winlaufen-web/live-server.env" "All-in-One erzeugt Live-Server-Konfiguration"
    assert_contains "$root/etc/winlaufen-web/live-server.env" "WINLAUFEN_LIVE_HTTP_PORT=$WINLAUFEN_LIVE_HTTP_PORT" \
        "Live-Server-Konfiguration enthält den HTTP-Port aus dem Code"
    assert_contains "$root/etc/winlaufen-web/live-server.env" "WINLAUFEN_LIVE_WS_PORT=$WINLAUFEN_LIVE_WS_PORT" \
        "Live-Server-Konfiguration enthält den gemeinsamen WebSocket-Port"
    assert_contains "$install_log" "keine Firewall aktiviert und keine Firewallregel" \
        "Linux All-in-One erklärt, dass keine Firewall verändert wurde"
    assert_contains "$install_log" "TCP $WINLAUFEN_LIVE_HTTP_PORT – Web View / HTTP" \
        "Linux All-in-One nennt den eingehenden HTTP-Port"
    assert_contains "$install_log" "TCP $WINLAUFEN_LIVE_WS_PORT – Live WebSocket / Bridge Ingest" \
        "Linux All-in-One nennt den eingehenden WebSocket-Port"
    assert_contains "$install_log" "TCP $WINLAUFEN_CONTROL_PORT – Bridge Control" \
        "Linux All-in-One nennt den eingehenden Bridge-Control-Port"
    assert_contains "$install_log" "TCP $WINLAUFEN_SOURCE_PORT zum WinLaufen-PC" \
        "Linux All-in-One nennt die ausgehende WinLaufen-Verbindung"
fi

echo
echo "=== Linux: Bridge only installiert keinen Live Server ==="
root="$work/bridge-only"
if run_install bridge-only "$root"; then
    assert_file "$root/opt/winlaufen-web/lib/$WINLAUFEN_BRIDGE_JAR" "Bridge only installiert Bridge-Artefakt"
    assert_no_file "$root/opt/winlaufen-web/lib/$WINLAUFEN_LIVE_JAR" "Bridge only installiert kein Live-Server-Artefakt"
    assert_file "$root/etc/systemd/system/winlaufen-bridge.service" "Bridge only erzeugt Bridge-Service"
    assert_no_file "$root/etc/systemd/system/winlaufen-live-server.service" "Bridge only erzeugt keinen Live-Server-Service"

    config="$root/etc/winlaufen-web/bridge.properties"
    assert_contains "$config" "outputs.count=0" "Bridge only ist ohne Output Target installierbar"
    assert_contains "$config" "source.host=$WINLAUFEN_DEFAULT_SOURCE_HOST" "Bridge only: WinLaufen-Default-Host"
    assert_no_file "$root/etc/winlaufen-web/live-server.env" "Bridge only erzeugt keine Live-Server-Konfiguration"
    assert_contains "$install_log" "mindestens ein Output Target eintragen" \
        "Bridge only weist auf die noch offene Target-Konfiguration hin"
    assert_absent "$install_log" "fehlgeschlagen" "Bridge only meldet keinen Fehler"
    assert_contains "$install_log" "TCP $WINLAUFEN_CONTROL_PORT – Bridge Control" \
        "Linux Bridge only nennt nur seinen eingehenden Listener"
    assert_absent "$install_log" "TCP $WINLAUFEN_LIVE_HTTP_PORT – Web View / HTTP" \
        "Linux Bridge only nennt keinen Live-Server-Port"
fi

echo
echo "=== Linux: Presentation Node installiert keine Bridge ==="
root="$work/presentation-node"
if run_install presentation-node "$root"; then
    assert_file "$root/opt/winlaufen-web/lib/$WINLAUFEN_LIVE_JAR" "Presentation Node installiert Live-Server-Artefakt"
    assert_no_file "$root/opt/winlaufen-web/lib/$WINLAUFEN_BRIDGE_JAR" "Presentation Node installiert kein Bridge-Artefakt"
    assert_file "$root/etc/systemd/system/winlaufen-live-server.service" "Presentation Node erzeugt Live-Server-Service"
    assert_no_file "$root/etc/systemd/system/winlaufen-bridge.service" "Presentation Node erzeugt keinen Bridge-Service"
    assert_no_file "$root/etc/winlaufen-web/bridge.properties" "Presentation Node erzeugt keine Bridge-Konfiguration"
    assert_contains "$install_log" "als Output Target ein" \
        "Presentation Node erklärt den nächsten Schritt auf der Bridge"
    assert_contains "$install_log" "TCP $WINLAUFEN_LIVE_HTTP_PORT – Web View / HTTP" \
        "Linux Presentation Node nennt den HTTP-Port"
    assert_contains "$install_log" "TCP $WINLAUFEN_LIVE_WS_PORT – Live WebSocket / Bridge Ingest" \
        "Linux Presentation Node nennt den WebSocket-Port"
    assert_absent "$install_log" "TCP $WINLAUFEN_CONTROL_PORT – Bridge Control" \
        "Linux Presentation Node nennt keinen Bridge-Control-Port"
fi

echo
echo "=== Konfiguration: Reinstall überschreibt bestehende Werte nicht ==="
root="$work/reinstall"
if run_install all-in-one "$root"; then
    config="$root/etc/winlaufen-web/bridge.properties"
    # Runtime-Konfiguration simulieren, wie sie Bridge Control zurückschreibt.
    sed -i 's/^source.host=.*/source.host=10.77.0.1/' "$config"
    printf 'outputs.1.id=club\n' >> "$config"
    before=$(sha256sum "$config" | cut -d' ' -f1)

    run_install all-in-one "$root"
    after=$(sha256sum "$config" | cut -d' ' -f1)
    assert_equals "$after" "$before" "Reinstall lässt bestehende Bridge-Konfiguration unverändert"

    # Derselbe Lauf muss sich jetzt als Upgrade zu erkennen geben und sagen, was er
    # ersetzt und was er stehen lässt.
    assert_contains "$install_log" "Upgrade" "Zweiter Lauf meldet ein Upgrade"
    assert_contains "$install_log" "AKTUALISIERT: Bridge-Programm" \
        "Upgrade ersetzt das Bridge-Programm und sagt es"
    assert_contains "$install_log" "AKTUALISIERT: Live-Server-Programm" \
        "Upgrade ersetzt das Live-Server-Programm und sagt es"
    assert_contains "$install_log" "BEIBEHALTEN: bestehende bridge.properties" \
        "Upgrade nennt die erhaltene Bridge-Konfiguration"
    assert_contains "$install_log" "BEIBEHALTEN: bestehende live-server.env" \
        "Upgrade nennt die erhaltene Live-Server-Konfiguration"
    assert_absent "$install_log" "Erstinstallation" \
        "Upgrade behauptet nicht, eine Erstinstallation zu sein"
    # Wortlaut wie docs/INSTALLATION.md (#149); Live-Ergebnisse speichert
    # Sprecher-Web nicht dauerhaft.
    assert_contains "$install_log" "Einstellungen, Zugangsdaten und die importierte Startliste bleiben erhalten." \
        "Upgrade nennt, was erhalten bleibt"
    assert_absent "$install_log" "Veranstaltungsdaten bleiben erhalten" \
        "Upgrade verspricht keine Wettkampfdaten"

    # Eine importierte Startliste gehört dem Veranstalter und überlebt.
    printf 'startlist.version=1\n' > "$root/etc/winlaufen-web/startlist.properties"
    startlist_before=$(sha256sum "$root/etc/winlaufen-web/startlist.properties" | cut -d' ' -f1)
    run_install all-in-one "$root"
    assert_equals "$(sha256sum "$root/etc/winlaufen-web/startlist.properties" | cut -d' ' -f1)" \
        "$startlist_before" "Upgrade lässt die importierte Startliste unverändert"
    assert_contains "$install_log" "BEIBEHALTEN: importierte Startliste" \
        "Upgrade nennt die erhaltene Startliste"
    assert_contains "$config" "source.host=10.77.0.1" "Gepflegte WinLaufen-Adresse überlebt den Reinstall"
    assert_contains "$config" "outputs.1.id=club" "Gepflegte Target-Liste überlebt den Reinstall"
    assert_contains "$install_log" "BEIBEHALTEN: bestehende bridge.properties" \
        "Reinstall meldet den Schutz der bestehenden Konfiguration"
fi

echo
echo "=== Konfiguration: frühere Installer-Netzwerkdefaults werden migriert ==="
root="$work/network-migration"
if run_install all-in-one "$root"; then
    config="$root/etc/winlaufen-web/bridge.properties"
    live_config="$root/etc/winlaufen-web/live-server.env"
    sed -i \
        -e 's/^bridge.control.bind=.*/bridge.control.bind=127.0.0.1/' \
        -e 's/^bridge.control.port=.*/bridge.control.port=8090/' \
        -e 's#^outputs.0.endpoint=.*#outputs.0.endpoint=ws://127.0.0.1:8081/bridge/v1/channels/local#' \
        "$config"
    sed -i \
        -e 's/^WINLAUFEN_LIVE_HTTP_PORT=.*/WINLAUFEN_LIVE_HTTP_PORT=8080/' \
        -e 's/^WINLAUFEN_LIVE_WS_PORT=.*/WINLAUFEN_LIVE_WS_PORT=8081/' \
        "$live_config"
    run_install all-in-one "$root"
    assert_contains "$config" "bridge.control.bind=$WINLAUFEN_CONTROL_BIND" \
        "Alter Bridge-Control-Bind wird auf den Netzwerkvertrag migriert"
    assert_contains "$config" "bridge.control.port=$WINLAUFEN_CONTROL_PORT" \
        "Alter Bridge-Control-Port wird auf den Netzwerkvertrag migriert"
    assert_contains "$config" "outputs.0.endpoint=ws://127.0.0.1:$WINLAUFEN_LIVE_WS_PORT/bridge/v1/channels/local" \
        "Alter lokaler Ingest-Port wird auf den Netzwerkvertrag migriert"
    assert_contains "$live_config" "WINLAUFEN_LIVE_HTTP_PORT=$WINLAUFEN_LIVE_HTTP_PORT" \
        "Alter HTTP-Default wird auf den Netzwerkvertrag migriert"
    assert_contains "$live_config" "WINLAUFEN_LIVE_WS_PORT=$WINLAUFEN_LIVE_WS_PORT" \
        "Alter WebSocket-Default wird auf den Netzwerkvertrag migriert"

    sed -i \
        's#^outputs\.0\.endpoint=.*#outputs.0.endpoint=ws\\://127.0.0.1\\:8081/bridge/v1/channels/local#' \
        "$config"
    run_install all-in-one "$root"
    assert_contains "$config" \
        "outputs.0.endpoint=ws\\://127.0.0.1\\:$WINLAUFEN_LIVE_WS_PORT/bridge/v1/channels/local" \
        "Von Properties.store escapeter alter Ingest-Default wird migriert"

    for unchanged_endpoint in \
            'ws\://127.0.0.1\:9081/bridge/v1/channels/local' \
            'ws\://192.168.1.20\:8081/bridge/v1/channels/local' \
            "ws\\://127.0.0.1\\:$WINLAUFEN_LIVE_WS_PORT/bridge/v1/channels/local"; do
        sed -i "s#^outputs\.0\.endpoint=.*#outputs.0.endpoint=$unchanged_endpoint#" "$config"
        before=$(sha256sum "$config" | cut -d' ' -f1)
        run_install all-in-one "$root"
        after=$(sha256sum "$config" | cut -d' ' -f1)
        assert_equals "$after" "$before" \
            "Benutzerdefinierter oder aktueller Endpunkt bleibt unverändert: $unchanged_endpoint"
        assert_absent "$install_log" "Frühere Installer-Netzwerkdefaults auf den festen Portblock migriert" \
            "Ohne passende Legacy-Zeile erscheint keine Migrationsmeldung"
    done
fi

echo
echo "=== Live-Secret steht nicht in der Kommandozeile (#31) ==="
root="$work/secret-cmdline"
if run_install all-in-one "$root"; then
    live_unit="$root/etc/systemd/system/winlaufen-live-server.service"
    live_config="$root/etc/winlaufen-web/live-server.env"
    assert_absent "$live_unit" "winlaufen.live.secret" "Live-Service übergibt kein Secret als Argument"
    assert_absent "$live_unit" "WINLAUFEN_LIVE_SECRET}" "Live-Service setzt das Secret nicht in die Kommandozeile ein"
    assert_contains "$live_unit" "EnvironmentFile=/etc/winlaufen-web/live-server.env" \
        "Live-Service bekommt das Secret über seine Umgebung"
    assert_absent "$live_config" "WINLAUFEN_LIVE_SECRET=$WINLAUFEN_DEFAULT_SECRET" \
        "Neue Installation trägt keinen bekannten Standardschlüssel ein (#34)"

    # Upgrade einer Altinstallation: Die Unit enthielt das Secret als -D-Argument,
    # der Betreiber hat ein eigenes Secret gesetzt.
    sed -i 's#^  -jar /opt/winlaufen-web/lib/#  -Dwinlaufen.live.secret=${WINLAUFEN_LIVE_SECRET} \\\n  -jar /opt/winlaufen-web/lib/#' "$live_unit"
    printf 'WINLAUFEN_LIVE_SECRET=eigenes-geheimnis-31\n' >> "$live_config"
    assert_contains "$live_unit" "-Dwinlaufen.live.secret=" "Testaufbau: Altinstallation mit Secret im Argument"
    run_install all-in-one "$root"
    assert_absent "$live_unit" "winlaufen.live.secret" "Upgrade entfernt das Secret aus der Kommandozeile"
    assert_contains "$live_config" "WINLAUFEN_LIVE_SECRET=eigenes-geheimnis-31" \
        "Upgrade erhält das bisherige Secret"
fi

echo
echo "=== Freigabe der Bridge am Live Server (#14, #34) ==="
root="$work/approval"
if run_install all-in-one "$root"; then
    config="$root/etc/winlaufen-web/bridge.properties"
    approvals="$root/etc/winlaufen-web/live-server-bridges"
    live_unit="$root/etc/systemd/system/winlaufen-live-server.service"
    key=$(sed -n 's/^outputs\.0\.secret=//p' "$config")
    hash=$(printf '%s' "$key" | sha256sum | cut -d' ' -f1)
    [[ ${#key} -eq 43 && "$key" != "$WINLAUFEN_DEFAULT_SECRET" ]] \
        && ok "All-in-One: die lokale Bridge hat einen eigenen Schlüssel" \
        || bad "All-in-One: die lokale Bridge hat einen eigenen Schlüssel" "Schlüssel: $key"
    assert_contains "$approvals" "$hash " "All-in-One: der Installer gibt die lokale Bridge frei"
    assert_absent "$approvals" "$key" "Die Freigabedatei enthält keinen verwendbaren Schlüssel"
    assert_equals "$(stat -c %a "$approvals")" "640" "Die Freigabedatei ist nur für root und die Dienstgruppe lesbar"
    assert_contains "$live_unit" "-Dwinlaufen.live.approvals=/etc/winlaufen-web/live-server-bridges" \
        "Der Live Server liest die Freigaben"
    assert_contains "$live_unit" "-Dwinlaufen.live.pending=/var/lib/winlaufen-web/live-server-pending" \
        "Der Live Server schreibt wartende Bridges ins Zustandsverzeichnis"
    id=$(printf '%s' "${hash:0:8}" | tr 'a-f' 'A-F'); id="${id:0:4}-${id:4:4}"
    assert_contains "$approvals" "$hash $id lokale Bridge" "Die Kennung folgt aus dem Hash wie in der Bridge"

    run_install all-in-one "$root"
    assert_equals "$(sed -n 's/^outputs\.0\.secret=//p' "$config")" "$key" "Ein Upgrade behält den Schlüssel der Bridge"
    assert_equals "$(grep -c "^$hash " "$approvals")" "1" "Ein Upgrade trägt die Freigabe nicht doppelt ein"

    # Altinstallation: beide Seiten mit dem früheren Standardschlüssel.
    sed -i "s/^outputs\.0\.secret=.*/outputs.0.secret=$WINLAUFEN_DEFAULT_SECRET/" "$config"
    printf 'WINLAUFEN_LIVE_SECRET=%s\n' "$WINLAUFEN_DEFAULT_SECRET" >> "$root/etc/winlaufen-web/live-server.env"
    run_install all-in-one "$root"
    migrated=$(sed -n 's/^outputs\.0\.secret=//p' "$config")
    [[ "$migrated" != "$WINLAUFEN_DEFAULT_SECRET" && ${#migrated} -eq 43 ]] \
        && ok "Upgrade ersetzt den früheren Standardschlüssel der lokalen Bridge" \
        || bad "Upgrade ersetzt den früheren Standardschlüssel der lokalen Bridge" "Schlüssel: $migrated"
    assert_contains "$approvals" "$(printf '%s' "$migrated" | sha256sum | cut -d' ' -f1) " \
        "Upgrade gibt den neuen Schlüssel der lokalen Bridge frei"
    assert_absent "$root/etc/winlaufen-web/live-server.env" "WINLAUFEN_LIVE_SECRET=$WINLAUFEN_DEFAULT_SECRET" \
        "Upgrade entfernt den früheren Standardschlüssel aus live-server.env"
    assert_contains "$install_log" "Bridges auf anderen Rechnern einmal freigeben" \
        "Upgrade nennt den Schritt für Bridges auf anderen Rechnern"

    cli="$root/opt/winlaufen-web/installer/linux/winlaufen-web"
    bash "$cli" --status --staging-root "$root" > "$work/approval-status.log" 2>&1 || true
    assert_contains "$work/approval-status.log" "Bridges am Live Server:" "--status zeigt die Freigaben"
    printf '%s %s 2026-11-29T10:00:00Z Zeitnahme-PC\n' "$(printf 'x%.0s' {1..64} | tr x a)" "AAAA-AAAA" \
        > "$root/var/lib/winlaufen-web/live-server-pending"
    bash "$cli" --status --staging-root "$root" > "$work/approval-status.log" 2>&1 || true
    assert_contains "$work/approval-status.log" "wartet       AAAA-AAAA (Zeitnahme-PC)" \
        "--status zeigt eine wartende Bridge mit Kennung und Namen"
    assert_contains "$work/approval-status.log" "sudo winlaufen-web --approve <Kennung>" \
        "--status nennt den Befehl zur Freigabe"
    bash "$cli" --approve --staging-root "$root" > "$work/approval-usage.log" 2>&1
    assert_equals "$?" "2" "--approve ohne Kennung ist ein ungültiger Aufruf"

    # Anmeldung an Bridge Control (#56)
    assert_contains "$work/approval-status.log" "Anmeldung Bridge Control: gesperrt, keine Kontendatei" \
        "--status nennt eine fehlende Kontendatei als gesperrt"
    printf 'admin:pbkdf2-sha256$600000$%s$%s\n' "00112233445566778899aabbccddeeff" \
        "$(printf 'a%.0s' {1..64})" > "$root/etc/winlaufen-web/bridge-control-users"
    bash "$cli" --status --staging-root "$root" > "$work/login-status.log" 2>&1 || true
    assert_contains "$work/login-status.log" "Anmeldung Bridge Control: eingerichtet" \
        "--status erkennt ein gültiges Konto"
    assert_absent "$work/login-status.log" "00112233445566778899" "--status gibt keinen Hash aus"
fi

root="$work/approval-node"
if run_install presentation-node "$root"; then
    assert_file "$root/etc/winlaufen-web/live-server-bridges" "Presentation Node legt die Freigabedatei an"
    assert_equals "$(grep -c '^[0-9a-f]\{64\} ' "$root/etc/winlaufen-web/live-server-bridges")" "0" \
        "Presentation Node gibt von sich aus keine Bridge frei"
fi

root="$work/approval-bridge"
if run_install bridge-only "$root"; then
    assert_no_file "$root/etc/winlaufen-web/live-server-bridges" "Bridge only legt keine Freigabedatei an"
fi

echo
echo "=== --status fragt die konfigurierten Ports ab (#32) ==="
root="$work/status-ports"
if run_install all-in-one "$root"; then
    cli="$root/opt/winlaufen-web/installer/linux/winlaufen-web"
    sed -i 's/^WINLAUFEN_LIVE_WS_PORT=.*/WINLAUFEN_LIVE_WS_PORT=45999/' "$root/etc/winlaufen-web/live-server.env"
    bash "$cli" --status --staging-root "$root" > "$work/status-ports.log" 2>&1
    assert_equals "$?" "0" "Geänderte gültige Ports sind keine ungültige Konfiguration"
    if grep -q "Output Target:" "$work/status-ports.log"; then
        assert_contains "$work/status-ports.log" ":45999/bridge/v1/channels/" \
            "--status nennt den konfigurierten WebSocket-Port statt des Standards"
    fi
    sed -i 's/^bridge\.control\.port=.*/bridge.control.port=70000/' "$root/etc/winlaufen-web/bridge.properties"
    bash "$cli" --status --staging-root "$root" > "$work/status-ports.log" 2>&1
    assert_equals "$?" "2" "Ein ungültiger Port ist eine ungültige Konfiguration (Rückgabe 2)"
    assert_contains "$work/status-ports.log" "ungültiger Port in" "--status nennt Datei und Schlüssel des ungültigen Ports"
fi

echo
echo "=== --check prüft die Konfiguration, ohne etwas zu ändern (#12) ==="
root="$work/check"
if run_install all-in-one "$root"; then
    cli="$root/opt/winlaufen-web/installer/linux/winlaufen-web"
    before=$(sha256sum "$root/etc/winlaufen-web/bridge.properties" "$root/etc/winlaufen-web/live-server.env")
    bash "$cli" --check --staging-root "$root" > "$work/check.log" 2>&1
    assert_equals "$?" "0" "--check: eine frische Installation ist gültig"
    assert_contains "$work/check.log" "Bridge: " "--check prüft die Bridge-Datei"
    assert_contains "$work/check.log" "Live Server: " "--check prüft die Live-Server-Datei"
    assert_equals "$(sha256sum "$root/etc/winlaufen-web/bridge.properties" "$root/etc/winlaufen-web/live-server.env")" \
        "$before" "--check ändert keine Datei"
    # Kontendatei nach dem Standard „Lokale Benutzerkonten“: 0600, weil Bridge Control
    # Passwörter selbst ändert (#98).
    accounts="$root/etc/winlaufen-web/bridge-control-users"
    printf 'admin:pbkdf2-sha256$600000$%s$%s\n' "00112233445566778899aabbccddeeff" \
        "$(printf 'a%.0s' {1..64})" > "$accounts"
    chmod 0640 "$accounts"
    bash "$cli" --check --staging-root "$root" > "$work/check.log" 2>&1
    assert_equals "$?" "0" "--check: abweichende Rechte der Kontendatei sind ein Hinweis, kein Fehler"
    assert_contains "$work/check.log" "bridge-control-users hat die Rechte 640, erwartet 600" \
        "--check nennt abweichende Rechte der Kontendatei"
    chmod 0600 "$accounts"
    bash "$cli" --check --staging-root "$root" > "$work/check.log" 2>&1
    assert_absent "$work/check.log" "erwartet 600" "--check: 0600 ist richtig"
    rm -f "$accounts"
    sed -i 's/^WINLAUFEN_LIVE_HTTP_PORT=.*/WINLAUFEN_LIVE_HTTP_PORT=abc/' "$root/etc/winlaufen-web/live-server.env"
    bash "$cli" --check --staging-root "$root" > "$work/check.log" 2>&1
    assert_equals "$?" "2" "--check: ungültiger Port ergibt Rückgabe 2"
    bash "$cli" --check "$root/etc/winlaufen-web/live-server.env" --staging-root "$root" > "$work/check-file.log" 2>&1
    assert_equals "$?" "2" "--check DATEI prüft genau diese Datei"
    printf 'x\n' > "$work/fremd.txt"
    bash "$cli" --check "$work/fremd.txt" --staging-root "$root" > "$work/check-file.log" 2>&1
    assert_equals "$?" "2" "--check lehnt eine unbekannte Datei ab"
    rm "$root/etc/winlaufen-web/bridge.properties"
    bash "$cli" --check --staging-root "$root" > "$work/check.log" 2>&1
    assert_equals "$?" "2" "--check: fehlende Konfiguration ergibt Rückgabe 2"
fi

echo
echo "=== Profilwechsel entfernt verwaiste Dienste ==="
root="$work/switch"
if run_install all-in-one "$root"; then
    assert_file "$root/etc/systemd/system/winlaufen-live-server.service" "Ausgangszustand hat beide Dienste"
    run_install bridge-only "$root"
    assert_no_file "$root/etc/systemd/system/winlaufen-live-server.service" \
        "Wechsel auf Bridge only entfernt den Live-Server-Dienst"
    assert_file "$root/etc/systemd/system/winlaufen-bridge.service" "Wechsel auf Bridge only behält den Bridge-Dienst"
fi

echo
echo "=== Deinstallation ==="
root="$work/uninstall"
if run_install all-in-one "$root"; then
    bash "$uninstaller_linux" --staging-root "$root" --no-systemd > "$work/uninstall.log" 2>&1
    assert_no_file "$root/opt/winlaufen-web" "Deinstallation entfernt die Programmdateien"
    assert_no_file "$root/etc/systemd/system/winlaufen-bridge.service" "Deinstallation entfernt den Bridge-Dienst"
    assert_no_file "$root/etc/systemd/system/winlaufen-live-server.service" "Deinstallation entfernt den Live-Server-Dienst"
    assert_file "$root/etc/winlaufen-web/bridge.properties" "Deinstallation ohne --purge behält die Konfiguration"

    bash "$uninstaller_linux" --staging-root "$root" --no-systemd --purge >> "$work/uninstall.log" 2>&1
    assert_no_file "$root/etc/winlaufen-web" "Deinstallation mit --purge entfernt die Konfiguration"
fi

echo
echo "=== --purge entfernt nur eigene Dateien (#33) ==="
root="$work/purge-foreign"
if run_install all-in-one "$root"; then
    printf 'fremd\n' > "$root/etc/winlaufen-web/notizen.txt"
    mkdir -p "$root/etc/winlaufen-web/eigenes-verzeichnis"
    printf 'ziel\n' > "$work/purge-ziel.txt"
    rm -f "$root/etc/winlaufen-web/bridge-control-users"
    ln -s "$work/purge-ziel.txt" "$root/etc/winlaufen-web/bridge-control-users"
    printf 'x' > "$root/etc/winlaufen-web/config123.tmp"
    mkdir -p "$root/var/lib/winlaufen-web/recordings"
    printf 'x' > "$root/var/lib/winlaufen-web/recordings/winlaufen-20261212T090000.000Z.bin"
    printf 'x' > "$root/var/lib/winlaufen-web/recordings/winlaufen-20261212T090000.000Z.times"
    bash "$uninstaller_linux" --staging-root "$root" --no-systemd --purge > "$work/purge-foreign.log" 2>&1
    assert_no_file "$root/var/lib/winlaufen-web/recordings" \
        "--purge entfernt die Rohdatenaufzeichnungen der Bridge samt Verzeichnis (#26)"
    assert_no_file "$root/etc/winlaufen-web/bridge.properties" "--purge entfernt die eigene Konfiguration"
    assert_no_file "$root/etc/winlaufen-web/config123.tmp" "--purge entfernt eigene Zwischendateien"
    assert_file "$root/etc/winlaufen-web/notizen.txt" "--purge erhält eine fremde Datei im Konfigurationsverzeichnis"
    [[ -d "$root/etc/winlaufen-web/eigenes-verzeichnis" ]] && ok "--purge erhält ein fremdes Unterverzeichnis" \
        || bad "--purge erhält ein fremdes Unterverzeichnis" "fehlt"
    [[ -L "$root/etc/winlaufen-web/bridge-control-users" ]] && ok "--purge folgt keinem symbolischen Link" \
        || bad "--purge folgt keinem symbolischen Link" "Link entfernt"
    assert_file "$work/purge-ziel.txt" "Das Ziel eines symbolischen Links bleibt unberührt"
    assert_contains "$work/purge-foreign.log" "notizen.txt" "--purge nennt die erhaltene fremde Datei"
    assert_contains "$work/purge-foreign.log" "BEIBEHALTEN: /etc/winlaufen-web" "--purge nennt den Grund"
    assert_no_file "$root/var/lib/winlaufen-web" "--purge entfernt das leere eigene Zustandsverzeichnis"
fi

root="$work/purge-link"
if run_install all-in-one "$root"; then
    mkdir -p "$work/purge-fremdes-verzeichnis"
    printf 'fremd\n' > "$work/purge-fremdes-verzeichnis/bridge.properties"
    rm -rf "$root/var/lib/winlaufen-web"
    ln -s "$work/purge-fremdes-verzeichnis" "$root/var/lib/winlaufen-web"
    bash "$uninstaller_linux" --staging-root "$root" --no-systemd --purge > "$work/purge-link.log" 2>&1
    assert_file "$work/purge-fremdes-verzeichnis/bridge.properties" \
        "--purge entfernt nichts hinter einem verlinkten Verzeichnis"
    assert_contains "$work/purge-link.log" "ist ein symbolischer Link" "--purge nennt den verlinkten Ordner"
fi

root="$work/purge-abort"
if run_install all-in-one "$root" && command -v script >/dev/null 2>&1; then
    cli="$root/opt/winlaufen-web/installer/linux/winlaufen-web"
    printf 'n\n' | script -qec "bash $(printf %q "$cli") --uninstall --purge --staging-root $(printf %q "$root")" /dev/null \
        > "$work/purge-abort.log" 2>&1
    assert_contains "$work/purge-abort.log" "Abgebrochen." "Eine abgelehnte Rückfrage bricht --purge ab"
    assert_file "$root/etc/winlaufen-web/bridge.properties" "Nach abgebrochener Rückfrage bleibt die Konfiguration"
    assert_file "$cli" "Nach abgebrochener Rückfrage bleiben die Programmdateien"
fi

echo
echo "=== Kommando winlaufen-web ==="
[[ -x "$cli_linux" ]] && ok "winlaufen-web ist ausführbar" || bad "winlaufen-web ist ausführbar" "$cli_linux"

root="$work/cli"
if run_install all-in-one "$root"; then
    cli="$root/opt/winlaufen-web/installer/linux/winlaufen-web"
    assert_file "$cli" "Installer legt winlaufen-web ab"
    assert_file "$root/opt/winlaufen-web/installer/linux/uninstall.sh" "Installer legt den Uninstaller ab"
    assert_file "$root/opt/winlaufen-web/installer/common/dist-manifest.env" "Installer legt das Manifest ab"
    assert_file "$root/opt/winlaufen-web/VERSION" "Installer legt die Versionsangabe ab"
    assert_equals "$(readlink "$root/usr/local/bin/winlaufen-web")" \
        "/opt/winlaufen-web/installer/linux/winlaufen-web" "winlaufen-web liegt im PATH"

    bash "$cli" --version --staging-root "$root" > "$work/cli-version.log" 2>&1
    assert_contains "$work/cli-version.log" "Rolle all-in-one" "--version nennt die installierte Rolle"
    assert_contains "$work/cli-version.log" "Herkunft:    Verzeichnis $fake_dist" \
        "--version nennt die Herkunft der Installation"
    grep -qE '^  Installiert: [0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:]{8}[+-][0-9:]{5}$' "$work/cli-version.log" \
        && ok "--version nennt die Installationszeit" \
        || bad "--version nennt die Installationszeit" "$(cat "$work/cli-version.log")"

    # Ein Releasepaket wie aus build-dist.sh, mit Prüfsumme daneben.
    package_name="winlaufen-web-1.2.3-linux-amd64"
    package_root="$work/cli-package"
    mkdir -p "$package_root/$package_name/installer"
    cp -R "$fake_dist/lib" "$package_root/$package_name/"
    cp -R "$repository_root/installer/linux" "$repository_root/installer/common" \
        "$package_root/$package_name/installer/"
    printf 'v1.2.3\n' > "$package_root/$package_name/VERSION"
    tar -C "$package_root" -czf "$package_root/$package_name.tar.gz" "$package_name"
    (cd "$package_root" && sha256sum "$package_name.tar.gz" > SHA256SUMS)

    sed -i 's/^source\.host=.*/source.host=192.168.77.5/' "$root/etc/winlaufen-web/bridge.properties"
    if bash "$cli" --upgrade "$package_root/$package_name.tar.gz" --staging-root "$root" \
            < /dev/null > "$work/cli-noconfirm.log" 2>&1; then
        bad "--upgrade ohne Bestätigung bricht ab" "Exitcode 0"
    else
        ok "--upgrade ohne Bestätigung bricht ab"
    fi

    bash "$cli" --upgrade "$package_root/$package_name.tar.gz" --yes --staging-root "$root" \
        > "$work/cli-upgrade.log" 2>&1
    assert_contains "$work/cli-upgrade.log" "Prüfsumme OK" "--upgrade prüft SHA256SUMS"
    assert_contains "$work/cli-upgrade.log" "Upgrade erfolgreich" "--upgrade führt den Installer aus"
    assert_equals "$(cat "$root/opt/winlaufen-web/VERSION")" "v1.2.3" "--upgrade übernimmt die neue Version"
    assert_contains "$root/etc/winlaufen-web/bridge.properties" "source.host=192.168.77.5" \
        "--upgrade erhält die Konfiguration"
    assert_contains "$root/opt/winlaufen-web/INSTALLATION" "origin=Paket $package_root/$package_name.tar.gz" \
        "--upgrade vermerkt das lokale Paket als Herkunft"

    installation_before=$(sha256sum "$root/opt/winlaufen-web/INSTALLATION" | cut -d' ' -f1)
    bash "$cli" --upgrade "$package_root/$package_name.tar.gz" --yes --staging-root "$root" \
        > "$work/cli-same.log" 2>&1
    assert_equals "$?" "0" "--upgrade mit installiertem Stand endet mit Exitcode 0"
    assert_contains "$work/cli-same.log" "v1.2.3 ist bereits installiert" \
        "--upgrade erkennt den bereits installierten Stand im Paket"
    assert_absent "$work/cli-same.log" "Upgrade erfolgreich" \
        "--upgrade installiert denselben Stand nicht erneut"
    assert_equals "$(sha256sum "$root/opt/winlaufen-web/INSTALLATION" | cut -d' ' -f1)" "$installation_before" \
        "Gleicher Stand lässt die Installation unverändert"

    bash "$cli" --version --staging-root "$root" > "$work/cli-version-release.log" 2>&1
    assert_contains "$work/cli-version-release.log" "$WINLAUFEN_PRODUCT_NAME v1.2.3 · Rolle all-in-one" \
        "--version nennt die Releaseversion ohne Zusatz"
    assert_absent "$work/cli-version-release.log" "Entwicklungsstand" \
        "--version kennzeichnet ein Releasepaket nicht als Entwicklungsstand"
    assert_contains "$work/cli-version-release.log" "Sprecher-Web v1.2.3" \
        "--version nennt den Anzeigenamen Sprecher-Web (PRODUCT_SPEC §1)"

    rm -f "$root/opt/winlaufen-web/INSTALLATION"
    bash "$cli" --version --staging-root "$root" > "$work/cli-version-old.log" 2>&1
    assert_contains "$work/cli-version-old.log" "Herkunft:    unbekannt (Installation vor dieser Angabe)" \
        "--version kommt mit älteren Installationen ohne Herkunftsangabe zurecht"
    printf 'v1.2.3-4-gabc1234\n' > "$root/opt/winlaufen-web/VERSION"
    bash "$cli" --version --staging-root "$root" > "$work/cli-version-dev.log" 2>&1
    assert_contains "$work/cli-version-dev.log" "v1.2.3-4-gabc1234 (Entwicklungsstand)" \
        "--version kennzeichnet einen lokalen Build als Entwicklungsstand"

    tampered="$work/cli-tampered"
    mkdir -p "$tampered"
    cp "$package_root/$package_name.tar.gz" "$tampered/"
    printf '%064d  %s\n' 0 "$package_name.tar.gz" > "$tampered/SHA256SUMS"
    printf 'v1.0.0\n' > "$root/opt/winlaufen-web/VERSION"
    if bash "$cli" --upgrade "$tampered/$package_name.tar.gz" --yes --staging-root "$root" \
            > "$work/cli-tampered.log" 2>&1; then
        bad "--upgrade lehnt eine falsche Prüfsumme ab" "Exitcode 0"
    else
        ok "--upgrade lehnt eine falsche Prüfsumme ab"
    fi
    assert_equals "$(cat "$root/opt/winlaufen-web/VERSION")" "v1.0.0" \
        "Falsche Prüfsumme lässt die Installation unverändert"

    bash "$cli" --uninstall --yes --staging-root "$root" > "$work/cli-uninstall.log" 2>&1
    assert_no_file "$root/opt/winlaufen-web" "--uninstall entfernt die Programmdateien"
    assert_no_file "$root/usr/local/bin/winlaufen-web" "--uninstall entfernt winlaufen-web aus dem PATH"
    assert_file "$root/etc/winlaufen-web/bridge.properties" "--uninstall ohne --purge behält die Konfiguration"
fi

root="$work/cli-bridge"
if run_install bridge-only "$root"; then
    cli="$root/opt/winlaufen-web/installer/linux/winlaufen-web"
    bash "$cli" --upgrade "$package_root/$package_name.tar.gz" --staging-root "$root" \
        < /dev/null > "$work/cli-bridge.log" 2>&1 || true
    assert_contains "$work/cli-bridge.log" "zuerst den Live Server" \
        "--upgrade bei Bridge only nennt die Upgrade-Reihenfolge"

    # --purge allein bedeutet --uninstall --purge (ADR-002 Punkt 9, #77).
    bash "$cli" --purge --yes --staging-root "$root" > "$work/cli-purge.log" 2>&1
    assert_no_file "$root/etc/winlaufen-web" "--purge allein deinstalliert samt Konfiguration"
    assert_no_file "$root/opt/winlaufen-web" "--purge allein entfernt die Programmdateien"
fi

root="$work/cli-foreign"
if run_install all-in-one "$root"; then
    rm -f "$root/usr/local/bin/winlaufen-web"
    printf 'fremd\n' > "$root/usr/local/bin/winlaufen-web"
    run_install all-in-one "$root"
    assert_contains "$root/usr/local/bin/winlaufen-web" "fremd" \
        "Installer überschreibt keine fremde Datei gleichen Namens"
    bash "$uninstaller_linux" --staging-root "$root" --no-systemd > "$work/cli-foreign.log" 2>&1
    assert_file "$root/usr/local/bin/winlaufen-web" "Deinstallation entfernt keine fremde Datei gleichen Namens"
fi

echo
echo "=== Instanzen des Live Servers (#15) ==="
root="$work/instances"
if run_install presentation-node "$root"; then
    cli="$root/opt/winlaufen-web/installer/linux/winlaufen-web"
    template="$root/etc/systemd/system/winlaufen-live-server@.service"
    assert_file "$template" "Presentation Node legt die Vorlage winlaufen-live-server@.service an"
    assert_contains "$template" "-Dwinlaufen.live.channel=%i" "Vorlage: Channel-ID ist der Name der Instanz"
    assert_contains "$template" "EnvironmentFile=/etc/winlaufen-web/instances/%i/live-server.env" \
        "Vorlage: Konfiguration je Instanz"
    assert_contains "$template" "-Dwinlaufen.live.approvals=/etc/winlaufen-web/instances/%i/live-server-bridges" \
        "Vorlage: eigene Freigabeliste je Instanz"
    assert_contains "$template" "-Dwinlaufen.live.pending=/var/lib/winlaufen-web/instances/%i/live-server-pending" \
        "Vorlage: eigene wartende Bridges je Instanz"
    assert_file "$root/opt/winlaufen-web/installer/linux/own-files.sh" "Installer legt own-files.sh für das Kommando ab"

    bash "$cli" --add-instance oberhof-2026 --staging-root "$root" > "$work/instance-add.log" 2>&1
    assert_equals "$?" "0" "--add-instance richtet eine Instanz ein"
    env_file="$root/etc/winlaufen-web/instances/oberhof-2026/live-server.env"
    assert_contains "$env_file" "WINLAUFEN_LIVE_HTTP_PORT=44450" "Erste Instanz bekommt HTTP 44450"
    assert_contains "$env_file" "WINLAUFEN_LIVE_WS_PORT=44451" "Erste Instanz bekommt WebSocket 44451"
    assert_contains "$env_file" "WINLAUFEN_LIVE_HTTP_BIND=127.0.0.1" "Instanz hört nur lokal (HTTP)"
    assert_contains "$env_file" "WINLAUFEN_LIVE_WS_BIND=127.0.0.1" "Instanz hört nur lokal (WebSocket)"
    assert_absent "$env_file" "WINLAUFEN_LIVE_CHANNEL" "Instanz hat keinen zweiten Namen für den Channel"
    assert_file "$root/etc/winlaufen-web/instances/oberhof-2026/live-server-bridges" "Instanz hat eine eigene Freigabeliste"
    [[ -d "$root/var/lib/winlaufen-web/instances/oberhof-2026" ]] && ok "Instanz hat ein eigenes Zustandsverzeichnis" \
        || bad "Instanz hat ein eigenes Zustandsverzeichnis" "fehlt"
    assert_equals "$(stat -c %a "$env_file")" "640" "Konfiguration der Instanz ist nicht für alle lesbar"
    assert_contains "$work/instance-add.log" "winlaufen-live-server@oberhof-2026.service" "--add-instance nennt den Dienst"
    assert_contains "$work/instance-add.log" "--approve <Kennung> --instance oberhof-2026" \
        "--add-instance nennt die Freigabe für die Instanz"

    bash "$cli" --add-instance ruhpolding --staging-root "$root" > "$work/instance-add2.log" 2>&1
    assert_contains "$root/etc/winlaufen-web/instances/ruhpolding/live-server.env" "WINLAUFEN_LIVE_HTTP_PORT=44460" \
        "Zweite Instanz bekommt das nächste freie Portpaar"

    expect_exit 2 "--add-instance mit vorhandenem Namen endet mit 2" \
        bash "$cli" --add-instance oberhof-2026 --staging-root "$root"
    expect_exit 2 "--add-instance mit Großbuchstaben endet mit 2" \
        bash "$cli" --add-instance Oberhof --staging-root "$root"
    expect_exit 2 "--add-instance mit dem Namen des bisherigen Live Servers endet mit 2" \
        bash "$cli" --add-instance local --staging-root "$root"
    expect_exit 2 "--instance ohne --approve oder --revoke endet mit 2" \
        bash "$cli" --status --instance oberhof-2026 --staging-root "$root"
    expect_exit 2 "--approve für eine unbekannte Instanz endet mit 2" \
        bash "$cli" --approve ABCD-1234 --instance gibt-es-nicht --staging-root "$root"

    bash "$cli" --status --staging-root "$root" > "$work/instance-status.log" 2>&1
    assert_contains "$work/instance-status.log" \
        "Instanz oberhof-2026 · Channel oberhof-2026 · HTTP 44450, WebSocket 44451, gebunden an 127.0.0.1" \
        "--status nennt Instanz, Channel, Ports und Bindung"
    assert_contains "$work/instance-status.log" "Bridges an Instanz ruhpolding: 0 freigegeben" \
        "--status nennt die Freigaben je Instanz"

    bash "$cli" --check --staging-root "$root" > "$work/instance-check.log" 2>&1
    assert_equals "$?" "0" "--check mit zwei Instanzen ohne Überschneidung endet mit 0"
    assert_contains "$work/instance-check.log" "Live Server, Instanz ruhpolding:" "--check prüft jede Instanz"
    sed -i 's/^WINLAUFEN_LIVE_WS_PORT=44461$/WINLAUFEN_LIVE_WS_PORT=44451/' \
        "$root/etc/winlaufen-web/instances/ruhpolding/live-server.env"
    bash "$cli" --check --staging-root "$root" > "$work/instance-overlap.log" 2>&1
    assert_equals "$?" "2" "--check meldet einen doppelt vergebenen Port mit 2"
    assert_contains "$work/instance-overlap.log" "Port 44451 doppelt vergeben" "--check nennt den doppelten Port"
    sed -i 's/^WINLAUFEN_LIVE_WS_PORT=44451$/WINLAUFEN_LIVE_WS_PORT=44461/' \
        "$root/etc/winlaufen-web/instances/ruhpolding/live-server.env"

    printf 'notiz\n' > "$root/etc/winlaufen-web/instances/ruhpolding/notizen.txt"
    bash "$cli" --remove-instance ruhpolding --yes --staging-root "$root" > "$work/instance-remove.log" 2>&1
    assert_no_file "$root/etc/winlaufen-web/instances/ruhpolding/live-server.env" "--remove-instance entfernt die Konfiguration"
    assert_no_file "$root/var/lib/winlaufen-web/instances/ruhpolding" "--remove-instance entfernt das Zustandsverzeichnis"
    assert_file "$root/etc/winlaufen-web/instances/ruhpolding/notizen.txt" "--remove-instance erhält eine fremde Datei"
    assert_contains "$work/instance-remove.log" "BEIBEHALTEN" "--remove-instance nennt, was bleibt"
    rm -f "$root/etc/winlaufen-web/instances/ruhpolding/notizen.txt"
    rmdir "$root/etc/winlaufen-web/instances/ruhpolding"

    bash "$installer_linux" --profile all-in-one --staging-root "$root" --no-systemd --dist "$fake_dist" \
        > "$work/instance-role.log" 2>&1
    assert_no_file "$template" "Rollenwechsel weg von Presentation Node entfernt die Vorlage"
    assert_file "$env_file" "Rollenwechsel erhält die Konfiguration der Instanz"
    assert_contains "$work/instance-role.log" "Instanz beendet, Konfiguration bleibt: winlaufen-live-server@oberhof-2026.service" \
        "Rollenwechsel nennt die beendete Instanz"
    expect_exit 1 "--add-instance außerhalb der Rolle Presentation Node endet mit 1" \
        bash "$cli" --add-instance neu --staging-root "$root"

    bash "$installer_linux" --profile presentation-node --staging-root "$root" --no-systemd --dist "$fake_dist" \
        > "$work/instance-role2.log" 2>&1
    bash "$cli" --purge --yes --staging-root "$root" > "$work/instance-purge.log" 2>&1
    assert_no_file "$root/etc/winlaufen-web/instances" "--purge entfernt die Instanzen"
    assert_no_file "$root/var/lib/winlaufen-web/instances" "--purge entfernt den Zustand der Instanzen"
    assert_no_file "$template" "Deinstallation entfernt die Vorlage"
fi

root="$work/instances-aio"
if run_install all-in-one "$root"; then
    assert_no_file "$root/etc/systemd/system/winlaufen-live-server@.service" "All-in-One legt keine Instanzvorlage an"
fi

echo
echo "=== ADR-002: Upgrade erhält Dienstzustände ==="
# Fake-systemd mit Zustand je Unit: Ein Dienst, dessen installiertes Programm
# "broken" enthält, startet nicht. So lassen sich Upgrade, Startfehler und
# Rollback ohne root und ohne echtes systemd durchspielen.
fake_systemd_bin="$work/fake-systemd-state-bin"
mkdir -p "$fake_systemd_bin"
cat > "$fake_systemd_bin/systemctl" <<'EOF'
#!/usr/bin/env bash
state=$FAKE_SYSTEMD_STATE
printf '%s\n' "$*" >> "$state/calls.log"
quiet=0 now=0 property="" args=()
for arg in "$@"; do
    case "$arg" in
        --quiet) quiet=1 ;;
        --now) now=1 ;;
        --property=*) property=${arg#--property=} ;;
        --*) ;;
        *) args+=("$arg") ;;
    esac
done
command=${args[0]:-} unit=${args[1]:-}
case "$unit" in
    winlaufen-bridge.service) jar="$FAKE_ROOT/opt/winlaufen-web/lib/winlaufen-web-bridge.jar" ;;
    *) jar="$FAKE_ROOT/opt/winlaufen-web/lib/winlaufen-web-live-server.jar" ;;
esac
current=$(cat "$state/$unit.active" 2>/dev/null || echo inactive)
case "$command" in
    is-active) ((quiet)) || echo "$current"; [[ "$current" == active ]] ;;
    is-enabled) enabled=$(cat "$state/$unit.enabled" 2>/dev/null || echo disabled)
        echo "$enabled"; [[ "$enabled" == enabled ]] ;;
    enable) echo enabled > "$state/$unit.enabled" ;;
    disable) echo disabled > "$state/$unit.enabled"; ((now)) && echo inactive > "$state/$unit.active"; exit 0 ;;
    start|restart)
        if grep -q broken "$jar" 2>/dev/null; then echo failed > "$state/$unit.active"
        else echo active > "$state/$unit.active"; fi ;;
    stop) echo inactive > "$state/$unit.active" ;;
    show) case "$property" in NRestarts) echo 0 ;; SubState) echo running ;; *) echo ;; esac ;;
    status) echo "simulierter Status von $unit: $current"; exit 3 ;;
    *) exit 0 ;;
esac
EOF
cat > "$fake_systemd_bin/curl" <<'EOF'
#!/usr/bin/env bash
url=${!#} output="" previous=""
for arg in "$@"; do [[ "$previous" == "-o" ]] && output=$arg; previous=$arg; done
emit() {
    if [[ -z "$output" ]]; then printf '%s' "$1"
    elif [[ "$output" != /dev/null ]]; then printf '%s' "$1" > "$output"; fi
}
if [[ "$url" == */releases/latest ]]; then
    printf 'https://github.com/richtertoralf/winlaufen-web/releases/tag/%s' "$FAKE_LATEST_TAG"
    exit 0
fi
port=${url#http://127.0.0.1:}
port=${port%%/*}
case "$port" in
    44442) unit=winlaufen-bridge.service ;;
    44440) unit=winlaufen-live-server.service ;;
    *) exit 7 ;;
esac
[[ "$(cat "$FAKE_SYSTEMD_STATE/$unit.active" 2>/dev/null)" == active ]] || exit 7
[[ ! -e "$FAKE_SYSTEMD_STATE/$unit.nohttp" ]] || exit 7
case "$url" in
    */api/v1/status) emit "{\"sourceHealth\":\"${FAKE_SOURCE_STATE:-DISCONNECTED}\",\"outputs\":[{\"targetId\":\"local\",\"state\":\"CONNECTED\"}],\"startList\":{\"sourceLabel\":\"Startliste.csv\",\"entryCount\":1999,\"classCount\":46}}" ;;
    */api/v1/config) emit '{"sourceType":"WINLAUFEN","sourceHost":"192.168.95.10","sourcePort":4444,"targets":[],"presentation":{}}' ;;
    *) emit '<footer>Sprecher-Web · Version 9.9.9 · Build fake</footer>' ;;
esac
EOF
cat > "$fake_systemd_bin/ip" <<'EOF'
#!/usr/bin/env bash
case "$*" in
    *"type wireguard"*) echo "4: wg0: <POINTOPOINT,NOARP,UP,LOWER_UP> mtu 1420 qdisc noqueue" ;;
    *"addr show"*)
        echo "2: enp1s0    inet 192.168.95.50/24 brd 192.168.95.255 scope global enp1s0"
        echo "3: docker0    inet 172.17.0.1/16 brd 172.17.255.255 scope global docker0"
        echo "4: wg0    inet 10.66.0.5/32 scope global wg0" ;;
esac
EOF
cat > "$fake_systemd_bin/ss" <<'EOF'
#!/usr/bin/env bash
arguments="$*"
port=${arguments##*:}
if [[ "$port" == "${FAKE_LOOPBACK_PORT:-}" ]]; then
    echo "LISTEN 0 50 127.0.0.1:$port 0.0.0.0:*"
else
    echo "LISTEN 0 50 *:$port *:*"
fi
EOF
chmod +x "$fake_systemd_bin"/*

make_test_dist() {
    local dir=$1 content=$2 version=$3
    mkdir -p "$dir/lib"
    printf '%s bridge\n' "$content" > "$dir/lib/$WINLAUFEN_BRIDGE_JAR"
    printf '%s live\n' "$content" > "$dir/lib/$WINLAUFEN_LIVE_JAR"
    printf '%s\n' "$version" > "$dir/VERSION"
}

make_test_runtime() {
    local dir=$1 marker=$2 exit_code=${3:-0}
    mkdir -p "$dir/runtime/bin"
    printf '#!/bin/sh\nexit %s\n' "$exit_code" > "$dir/runtime/bin/java"
    chmod +x "$dir/runtime/bin/java"
    printf '%s\n' "$marker" > "$dir/runtime/release"
}

for version in 1 2 3; do
    make_test_dist "$work/dist-v$version" "v$version" "v0.9.$version"
done
make_test_dist "$work/dist-broken" "broken" "v0.9.9"

svc_log=""
svc_status=0
# Installer mit Fake-systemd: run_svc_install <profil> <root> <dist> [Umgebung ...]
run_svc_install() {
    local profile=$1 root=$2 dist=$3
    shift 3
    mkdir -p "$root.state"
    svc_log="$work/$(basename "$root")-$(date +%s%N).log"
    env PATH="$fake_systemd_bin:$PATH" FAKE_SYSTEMD_STATE="$root.state" FAKE_ROOT="$root" \
        WINLAUFEN_INSTALL_TEST_SYSTEMD=1 WINLAUFEN_INSTALL_TEST_START_ATTEMPTS=1 \
        WINLAUFEN_INSTALL_TEST_STABILITY_SECONDS=0 WINLAUFEN_INSTALL_TEST_DIAGNOSTIC_ATTEMPTS=1 "$@" \
        bash "$installer_linux" --profile "$profile" --staging-root "$root" --dist "$dist" \
        > "$svc_log" 2>&1
    svc_status=$?
}

run_svc_cli() {
    local root=$1
    shift
    env PATH="$fake_systemd_bin:$PATH" FAKE_SYSTEMD_STATE="$root.state" FAKE_ROOT="$root" \
        WINLAUFEN_INSTALL_TEST_SYSTEMD=1 WINLAUFEN_INSTALL_TEST_START_ATTEMPTS=1 \
        WINLAUFEN_INSTALL_TEST_STABILITY_SECONDS=0 WINLAUFEN_INSTALL_TEST_DIAGNOSTIC_ATTEMPTS=1 \
        bash "$root/opt/winlaufen-web/installer/linux/winlaufen-web" --staging-root "$root" "$@"
}

unit_state() { cat "$1.state/$2.active" 2>/dev/null || echo inactive; }
unit_enabled() { cat "$1.state/$2.enabled" 2>/dev/null || echo disabled; }
set_unit() { echo "$3" > "$1.state/$2.active"; echo "$4" > "$1.state/$2.enabled"; }
calls() { cat "$1.state/calls.log" 2>/dev/null; }
reset_calls() { : > "$1.state/calls.log"; }

bridge=winlaufen-bridge.service
live=winlaufen-live-server.service

root="$work/svc"
run_svc_install all-in-one "$root" "$work/dist-v1"
assert_equals "$svc_status" "0" "Erstinstallation mit systemd: Exitcode 0"
calls "$root" > "$work/svc-calls.log"
assert_contains "$work/svc-calls.log" "enable $live" "Erstinstallation aktiviert den Live Server"
assert_contains "$work/svc-calls.log" "enable $bridge" "Erstinstallation aktiviert die Bridge"
assert_equals "$(unit_state "$root" "$bridge")/$(unit_state "$root" "$live")" "active/active" \
    "Erstinstallation startet beide Dienste"

reset_calls "$root"
run_svc_install all-in-one "$root" "$work/dist-v2"
calls "$root" > "$work/svc-calls.log"
assert_equals "$svc_status" "0" "Upgrade bei laufenden Diensten: Exitcode 0"
assert_contains "$work/svc-calls.log" "restart $bridge" "Upgrade startet die laufende Bridge neu"
assert_contains "$work/svc-calls.log" "restart $live" "Upgrade startet den laufenden Live Server neu"
assert_absent "$work/svc-calls.log" "enable winlaufen" "Upgrade ruft für bestehende Units kein enable auf"
assert_equals "$(head -n 1 "$root/opt/winlaufen-web/VERSION")" "v0.9.2" "Upgrade übernimmt die neue Version"
assert_no_file "$root/opt/winlaufen-web/.rollback" "Erfolgreiches Upgrade entfernt die Sicherung"
assert_contains "$svc_log" "GESICHERT: bisheriger Stand v0.9.1" "Upgrade sichert den bisherigen Stand"

set_unit "$root" "$live" inactive disabled
reset_calls "$root"
run_svc_install all-in-one "$root" "$work/dist-v3"
calls "$root" > "$work/svc-calls.log"
assert_equals "$svc_status" "0" "Upgrade mit gestopptem Live Server: Exitcode 0"
assert_absent "$work/svc-calls.log" "restart $live" "Gestoppter Live Server wird nicht gestartet"
assert_contains "$work/svc-calls.log" "restart $bridge" "Laufende Bridge wird neu gestartet"
assert_absent "$work/svc-calls.log" "enable winlaufen" "Upgrade ändert keinen Autostart"
assert_equals "$(unit_state "$root" "$live")/$(unit_enabled "$root" "$live")" "inactive/disabled" \
    "Live Server bleibt gestoppt und ohne Autostart"
assert_contains "$svc_log" "Dienst bleibt gestoppt: $live" "Upgrade nennt den gestoppten Dienst"
assert_contains "$svc_log" "Live Server bleibt gestoppt wie vor dem Upgrade" \
    "Abschlussbericht nennt den gestoppten Dienst"
assert_file "$root/etc/systemd/system/$live" "Upgrade erhält das Profil all-in-one (Live-Server-Unit)"
assert_file "$root/etc/systemd/system/$bridge" "Upgrade erhält das Profil all-in-one (Bridge-Unit)"

for profile in bridge-only presentation-node; do
    root="$work/svc-$profile"
    unit=$bridge
    [[ "$profile" == presentation-node ]] && unit=$live
    run_svc_install "$profile" "$root" "$work/dist-v1"
    set_unit "$root" "$unit" inactive enabled
    reset_calls "$root"
    run_svc_install "$profile" "$root" "$work/dist-v2"
    calls "$root" > "$work/svc-calls.log"
    assert_equals "$svc_status" "0" "$profile: Upgrade mit gestopptem Dienst endet mit 0"
    assert_absent "$work/svc-calls.log" "restart $unit" "$profile: gestoppter Dienst bleibt gestoppt"
    assert_equals "$(unit_enabled "$root" "$unit")" "enabled" "$profile: Autostart bleibt aktiviert"
done

root="$work/svc-profile-change"
run_svc_install bridge-only "$root" "$work/dist-v1"
set_unit "$root" "$bridge" inactive disabled
reset_calls "$root"
run_svc_install all-in-one "$root" "$work/dist-v2"
calls "$root" > "$work/svc-calls.log"
assert_contains "$work/svc-calls.log" "enable $live" "Profilwechsel aktiviert die neu hinzugekommene Komponente"
assert_equals "$(unit_state "$root" "$live")" "active" "Profilwechsel startet die neue Komponente"
assert_equals "$(unit_state "$root" "$bridge")/$(unit_enabled "$root" "$bridge")" "inactive/disabled" \
    "Profilwechsel lässt die bestehende gestoppte Bridge unverändert"

echo
echo "=== ADR-002: Rollback ==="
data_checksums() {
    local root=$1
    sha256sum "$root/etc/winlaufen-web/bridge.properties" "$root/etc/winlaufen-web/live-server.env" \
        "$root/etc/winlaufen-web/startlist.properties" "$root/var/lib/winlaufen-web/ereignisse.dat"
}

root="$work/svc-rollback"
run_svc_install all-in-one "$root" "$work/dist-v1"
sed -i 's/^source\.host=.*/source.host=10.20.30.40/' "$root/etc/winlaufen-web/bridge.properties"
printf 'startlist.version=1\nentries=1999\n' > "$root/etc/winlaufen-web/startlist.properties"
printf 'gespeicherte Daten\n' > "$root/var/lib/winlaufen-web/ereignisse.dat"
data_before=$(data_checksums "$root")
installation_before=$(cat "$root/opt/winlaufen-web/INSTALLATION")
run_svc_install all-in-one "$root" "$work/dist-broken"
((svc_status != 0)) && ok "Startfehler: Upgrade endet mit Fehler" || bad "Startfehler: Upgrade endet mit Fehler"
assert_contains "$svc_log" "ist nach der Startphase nicht active" "Startfehler wird erkannt"
assert_contains "$svc_log" "Rollback erfolgreich: bisheriger Stand v0.9.1" "Startfehler führt zum geprüften Rollback"
assert_equals "$(head -n 1 "$root/opt/winlaufen-web/VERSION")" "v0.9.1" "Rollback stellt VERSION wieder her"
assert_equals "$(cat "$root/opt/winlaufen-web/lib/$WINLAUFEN_BRIDGE_JAR")" "v1 bridge" \
    "Rollback stellt das Bridge-Programm wieder her"
assert_equals "$(cat "$root/opt/winlaufen-web/lib/$WINLAUFEN_LIVE_JAR")" "v1 live" \
    "Rollback stellt das Live-Server-Programm wieder her"
assert_equals "$(cat "$root/opt/winlaufen-web/INSTALLATION")" "$installation_before" \
    "Rollback stellt Herkunft und Installationszeit wieder her"
assert_equals "$(unit_state "$root" "$bridge")/$(unit_state "$root" "$live")" "active/active" \
    "Rollback startet die vorher laufenden Dienste wieder"
assert_equals "$(data_checksums "$root")" "$data_before" \
    "Rollback lässt Konfiguration, Startliste und Daten unverändert"
assert_no_file "$root/opt/winlaufen-web/.rollback" "Erfolgreicher Rollback entfernt die Sicherung"
assert_absent "$svc_log" "Upgrade erfolgreich" "Startfehler erzeugt keine Erfolgsmeldung"

set_unit "$root" "$live" inactive enabled
reset_calls "$root"
run_svc_install all-in-one "$root" "$work/dist-broken"
calls "$root" > "$work/svc-calls.log"
assert_contains "$svc_log" "Rollback erfolgreich" "Rollback mit gestopptem Live Server gelingt"
assert_equals "$(unit_state "$root" "$live")" "inactive" "Rollback startet keinen vorher gestoppten Dienst"
assert_absent "$work/svc-calls.log" "restart $live" "Gestoppter Live Server wird auch beim Rollback nicht gestartet"

root="$work/svc-rollback-failed"
run_svc_install all-in-one "$root" "$work/dist-v1"
printf 'startlist.version=1\n' > "$root/etc/winlaufen-web/startlist.properties"
printf 'gespeicherte Daten\n' > "$root/var/lib/winlaufen-web/ereignisse.dat"
data_before=$(data_checksums "$root")
# Der bisherige Stand startet selbst nicht mehr; der Rollback kann nicht gelingen.
printf 'broken old live\n' > "$root/opt/winlaufen-web/lib/$WINLAUFEN_LIVE_JAR"
run_svc_install all-in-one "$root" "$work/dist-broken"
((svc_status != 0)) && ok "Fehlgeschlagener Rollback: Exitcode ungleich 0" \
    || bad "Fehlgeschlagener Rollback: Exitcode ungleich 0"
assert_contains "$svc_log" "ROLLBACK FEHLGESCHLAGEN" "Fehlgeschlagener Rollback wird ausdrücklich gemeldet"
assert_absent "$svc_log" "Rollback erfolgreich" "Fehlgeschlagener Rollback meldet keinen Erfolg"
[[ -d "$root/opt/winlaufen-web/.rollback" ]] && ok "Fehlgeschlagener Rollback behält die Sicherung" \
    || bad "Fehlgeschlagener Rollback behält die Sicherung"
assert_equals "$(data_checksums "$root")" "$data_before" \
    "Fehlgeschlagener Rollback lässt Konfiguration, Startliste und Daten unverändert"

run_svc_install all-in-one "$root" "$work/dist-v2"
((svc_status != 0)) && ok "Verbliebene Sicherung blockiert ein weiteres Upgrade" \
    || bad "Verbliebene Sicherung blockiert ein weiteres Upgrade"
assert_contains "$svc_log" "Sicherung eines abgebrochenen Upgrades" "Verbliebene Sicherung wird erklärt"
[[ -d "$root/opt/winlaufen-web/.rollback" ]] && ok "Verbliebene Sicherung wird nicht gelöscht" \
    || bad "Verbliebene Sicherung wird nicht gelöscht"

# Austauschfehler ohne systemd: Ein Schreibfehler nach dem Runtime-Tausch muss
# Programme, Runtime und Versionsangaben zurückbringen.
make_test_dist "$work/dist-rt-v1" "v1" "v0.9.1"
make_test_runtime "$work/dist-rt-v1" "runtime-v1"
make_test_dist "$work/dist-rt-v2" "v2" "v0.9.2"
make_test_runtime "$work/dist-rt-v2" "runtime-v2"
failing_install_bin="$work/fake-install-bin"
mkdir -p "$failing_install_bin"
printf '#!/usr/bin/env bash\nfor arg in "$@"; do\n    [[ "$(basename -- "$arg")" == uninstall.sh ]] && { echo "simulierter Schreibfehler" >&2; exit 1; }\ndone\nexec %q "$@"\n' \
    "$(command -v install)" > "$failing_install_bin/install"
chmod +x "$failing_install_bin/install"

root="$work/exchange-failure"
bash "$installer_linux" --profile all-in-one --staging-root "$root" --no-systemd --dist "$work/dist-rt-v1" \
    > "$work/exchange-1.log" 2>&1
assert_equals "$(cat "$root/opt/winlaufen-web/runtime/release")" "runtime-v1" "Gebündelte Runtime wird installiert"
PATH="$failing_install_bin:$PATH" bash "$installer_linux" --profile all-in-one --staging-root "$root" \
    --no-systemd --dist "$work/dist-rt-v2" > "$work/exchange-2.log" 2>&1
status=$?
((status != 0)) && ok "Austauschfehler: Exitcode ungleich 0" || bad "Austauschfehler: Exitcode ungleich 0"
assert_contains "$work/exchange-2.log" "Rollback erfolgreich" "Austauschfehler führt zum Rollback"
assert_equals "$(cat "$root/opt/winlaufen-web/runtime/release")" "runtime-v1" \
    "Rollback stellt die bisherige Runtime wieder her"
assert_equals "$(cat "$root/opt/winlaufen-web/lib/$WINLAUFEN_BRIDGE_JAR")" "v1 bridge" \
    "Austauschfehler: bisheriges Programm ist zurück"
assert_equals "$(head -n 1 "$root/opt/winlaufen-web/VERSION")" "v0.9.1" "Austauschfehler: VERSION ist zurück"
assert_no_file "$root/opt/winlaufen-web/runtime.new" "Austauschfehler hinterlässt keine halbe Runtime"
assert_no_file "$root/opt/winlaufen-web/.rollback" "Austauschfehler: Sicherung nach Rollback entfernt"

bash "$installer_linux" --profile all-in-one --staging-root "$root" --no-systemd --dist "$work/dist-rt-v2" \
    > "$work/exchange-3.log" 2>&1
assert_equals "$(cat "$root/opt/winlaufen-web/runtime/release")" "runtime-v2" \
    "Upgrade ersetzt die Runtime nach erfolgreichem Austausch"

make_test_dist "$work/dist-rt-bad" "v3" "v0.9.3"
make_test_runtime "$work/dist-rt-bad" "runtime-bad" 1
lib_before=$(sha256sum "$root/opt/winlaufen-web/lib/"* | cut -d' ' -f1)
bash "$installer_linux" --profile all-in-one --staging-root "$root" --no-systemd --dist "$work/dist-rt-bad" \
    > "$work/exchange-bad-runtime.log" 2>&1
status=$?
((status != 0)) && ok "Defekte Runtime im Paket wird abgelehnt" || bad "Defekte Runtime im Paket wird abgelehnt"
assert_contains "$work/exchange-bad-runtime.log" "Es wurde nichts verändert" \
    "Defekte Runtime wird vor dem Austausch erkannt"
assert_equals "$(sha256sum "$root/opt/winlaufen-web/lib/"* | cut -d' ' -f1)" "$lib_before" \
    "Defekte Runtime lässt die Programme unverändert"
assert_equals "$(cat "$root/opt/winlaufen-web/runtime/release")" "runtime-v2" \
    "Defekte Runtime lässt die installierte Runtime unverändert"

echo
echo "=== ADR-002: Herkunft der Installation ==="
root="$work/origin-package"
bash "$installer_linux" --profile bridge-only --staging-root "$root" --no-systemd --dist "$work/dist-v1" \
    > "$work/origin.log" 2>&1
assert_contains "$root/opt/winlaufen-web/INSTALLATION" "origin=Paket $work/dist-v1" \
    "Direkter Aufruf aus einem Paket vermerkt das Paketverzeichnis"
grep -qE '^installed_at=[0-9]{4}-[0-9]{2}-[0-9]{2}T' "$root/opt/winlaufen-web/INSTALLATION" \
    && ok "INSTALLATION enthält die Installationszeit" || bad "INSTALLATION enthält die Installationszeit"
assert_equals "$(wc -l < "$root/opt/winlaufen-web/VERSION")" "1" "VERSION bleibt einzeilig wie für ältere Kommandos"
WINLAUFEN_INSTALL_ORIGIN="GitHub-Release v0.9.1" bash "$installer_linux" --profile bridge-only \
    --staging-root "$root" --no-systemd --dist "$work/dist-v1" > "$work/origin.log" 2>&1
assert_contains "$root/opt/winlaufen-web/INSTALLATION" "origin=GitHub-Release v0.9.1" \
    "winlaufen-web --upgrade übergibt die Herkunft an install.sh"

echo
echo "=== ADR-002: winlaufen-web --status ==="
root="$work/status"
run_svc_install all-in-one "$root" "$work/dist-v1"
mkdir -p "$root/sys/class/net/enp1s0/device"
run_svc_cli "$root" --status > "$work/status.log" 2>&1
assert_equals "$?" "0" "--status: getrennte WinLaufen-Quelle ergibt Exitcode 0"
assert_contains "$work/status.log" "WinLaufen-Quelle: DISCONNECTED · Ziel 192.168.95.10:4444" \
    "--status zeigt den Quellenzustand getrennt vom Dienstzustand"
assert_contains "$work/status.log" "Bridge        läuft, Autostart enabled · Bridge Control erreichbar · Version 9.9.9" \
    "--status zeigt Dienst, Autostart, Erreichbarkeit und laufende Version"
assert_contains "$work/status.log" "Startliste:       Startliste.csv, 1999 Einträge" "--status zeigt die Startliste"
assert_contains "$work/status.log" "local           CONNECTED" "--status zeigt die Output Targets"
assert_contains "$work/status.log" "Herkunft:    Paket $work/dist-v1" "--status zeigt die Herkunft"
assert_contains "$work/status.log" "LAN enp1s0 192.168.95.50" "--status nennt die LAN-Adresse"
assert_contains "$work/status.log" "WireGuard wg0 10.66.0.5" "--status nennt die WireGuard-Adresse"
assert_contains "$work/status.log" "Web View:       http://192.168.95.50:44440/" "--status nennt die Web-View-URL"
assert_contains "$work/status.log" "Bridge Control: http://10.66.0.5:44442/" "--status nennt Bridge Control über WireGuard"
assert_contains "$work/status.log" "Output Target:  ws://192.168.95.50:44441/bridge/v1/channels/local" \
    "--status nennt die vollständige Output-Target-URL"
assert_absent "$work/status.log" "172.17.0.1" "--status lässt Docker-Netze weg"
assert_contains "$work/status.log" "Ergebnis: kein technischer Fehler" "--status fasst das Ergebnis zusammen"

FAKE_LOOPBACK_PORT=44442 run_svc_cli "$root" --status > "$work/status-loopback.log" 2>&1
assert_absent "$work/status-loopback.log" "Bridge Control: http://192.168.95.50" \
    "--status nennt keine LAN-URL für einen nur lokal gebundenen Dienst"

set_unit "$root" "$live" inactive disabled
run_svc_cli "$root" --status > "$work/status-stopped.log" 2>&1
assert_equals "$?" "0" "--status: bewusst gestoppter Dienst ergibt Exitcode 0"
assert_contains "$work/status-stopped.log" "Live Server   gestoppt, Autostart disabled" "--status zeigt den gestoppten Dienst"

set_unit "$root" "$bridge" failed enabled
run_svc_cli "$root" --status > "$work/status-failed.log" 2>&1
assert_equals "$?" "1" "--status: fehlgeschlagener Dienst ergibt Exitcode 1"
assert_contains "$work/status-failed.log" "FEHLER: $bridge ist fehlgeschlagen" "--status nennt den fehlgeschlagenen Dienst"

set_unit "$root" "$bridge" active enabled
touch "$root.state/$bridge.nohttp"
run_svc_cli "$root" --status > "$work/status-nohttp.log" 2>&1
assert_equals "$?" "1" "--status: aktiver Dienst ohne HTTP-Antwort ergibt Exitcode 1"
assert_contains "$work/status-nohttp.log" "FEHLER: Bridge Control antwortet nicht" "--status nennt die fehlende HTTP-Antwort"
rm -f "$root.state/$bridge.nohttp"

mv "$root/etc/winlaufen-web/bridge.properties" "$root/bridge.properties.bak"
run_svc_cli "$root" --status > "$work/status-config.log" 2>&1
assert_equals "$?" "2" "--status: fehlende Konfiguration ergibt Exitcode 2"
mv "$root/bridge.properties.bak" "$root/etc/winlaufen-web/bridge.properties"

bash "$cli_linux" --status --staging-root "$work/no-installation" > "$work/status-none.log" 2>&1
assert_equals "$?" "1" "--status ohne Installation ergibt Exitcode 1"

if [[ "$(uname -m)" == "x86_64" ]]; then
    FAKE_LATEST_TAG=v0.9.1 run_svc_cli "$root" --upgrade --yes > "$work/online-same.log" 2>&1
    assert_equals "$?" "0" "Online-Upgrade auf dem neuesten Release endet mit 0"
    assert_contains "$work/online-same.log" "v0.9.1 ist bereits das neueste Release" \
        "Online-Upgrade erkennt das installierte neueste Release"
    printf 'v1.0.0\n' > "$root/opt/winlaufen-web/VERSION"
    FAKE_LATEST_TAG=v0.9.1 run_svc_cli "$root" --upgrade --yes > "$work/online-newer.log" 2>&1
    assert_contains "$work/online-newer.log" "neuer als das neueste Release v0.9.1. Es wird nichts geändert" \
        "Online-Upgrade lehnt ein unbeabsichtigtes Downgrade ab"
    assert_equals "$(head -n 1 "$root/opt/winlaufen-web/VERSION")" "v1.0.0" \
        "Online-Upgrade ohne neueres Release lässt die Installation unverändert"
fi

echo
echo "=== ADR-002: Rückgabecodes ungültiger Aufrufe ==="
expect_exit 0 "winlaufen-web --help endet mit 0" bash "$cli_linux" --help
expect_exit 2 "winlaufen-web ohne Aktion endet mit 2" bash "$cli_linux"
expect_exit 2 "winlaufen-web mit unbekannter Option endet mit 2" bash "$cli_linux" --statuss
expect_exit 2 "winlaufen-web --purge mit einer anderen Aktion endet mit 2" bash "$cli_linux" --status --purge
expect_exit 2 "winlaufen-web --staging-root ohne Wert endet mit 2" bash "$cli_linux" --version --staging-root
expect_exit 2 "winlaufen-web mit zwei Aktionen endet mit 2" bash "$cli_linux" --version --status
expect_exit 2 "winlaufen-web --status mit überzähligem Argument endet mit 2" bash "$cli_linux" --status extra
bash "$cli_linux" --help > "$work/help.log" 2>&1
assert_absent "$work/help.log" "set -euo pipefail" "winlaufen-web --help zeigt keinen Skriptcode"
assert_contains "$work/help.log" "winlaufen-web --status" "winlaufen-web --help nennt --status"
expect_exit 2 "install.sh --profile ohne Wert endet mit 2" bash "$installer_linux" --profile
expect_exit 2 "install.sh mit unbekanntem Profil endet mit 2" \
    bash "$installer_linux" --profile alles --staging-root "$work/invalid-profile" --no-systemd
expect_exit 2 "uninstall.sh --staging-root ohne Wert endet mit 2" bash "$uninstaller_linux" --staging-root

echo
echo "=== Distributionslayout: Installer finden ihre Artefakte ==="
# Eine echte Distribution mit dem echten build-dist.sh erzeugen, aber ohne
# Maven-Build: das Skript leitet seine Repository-Wurzel aus der eigenen Lage ab,
# deshalb genügt eine Kopie mit gefälschten target-Artefakten.
dist_source="$work/dist-source"
mkdir -p "$dist_source/installer" "$dist_source/bridge/target" "$dist_source/live-server/target"
cp -R "$repository_root/installer/common" "$repository_root/installer/linux" \
      "$repository_root/installer/windows" "$dist_source/installer/"
printf 'fake bridge jar\n' > "$dist_source/bridge/target/$WINLAUFEN_BRIDGE_JAR"
printf 'fake live jar\n' > "$dist_source/live-server/target/$WINLAUFEN_LIVE_JAR"
dist_root="$work/dist"
if bash "$dist_source/installer/common/build-dist.sh" --skip-build --output "$dist_root" \
        > "$work/build-dist.log" 2>&1; then
    ok "build-dist.sh erzeugt eine Distribution ohne Maven-Build"
else
    bad "build-dist.sh erzeugt eine Distribution ohne Maven-Build" \
        "$(tail -3 "$work/build-dist.log" | tr '\n' ' ')"
fi

assert_file "$dist_root/lib/$WINLAUFEN_BRIDGE_JAR" "Distribution enthält das Bridge-Artefakt in lib/"
assert_file "$dist_root/lib/$WINLAUFEN_LIVE_JAR" "Distribution enthält das Live-Server-Artefakt in lib/"
assert_file "$dist_root/VERSION" "Distribution enthält VERSION in der Wurzel"
assert_file "$dist_root/installer/linux/install.sh" "Distribution enthält den Linux-Installer"
assert_file "$dist_root/installer/windows/Install-WinLaufenWeb.ps1" "Distribution enthält den Windows-Installer"
assert_file "$dist_root/installer/common/dist-manifest.env" "Distribution enthält das gemeinsame Manifest"

# Beide Installer liegen in <Wurzel>/installer/<os>/ und lösen ihre Wurzel zwei
# Ebenen darüber auf. Genau diese Tiefe wird hier am real erzeugten Baum geprüft.
expected_root=$(cd -- "$dist_root" && pwd -P)
windows_root=$(cd -- "$dist_root/installer/windows/../.." && pwd -P)
linux_root=$(cd -- "$dist_root/installer/linux/../.." && pwd -P)
assert_equals "$windows_root" "$expected_root" \
    "Windows-Installer löst aus installer/windows die Distributionswurzel auf"
assert_equals "$linux_root" "$expected_root" \
    "Linux-Installer löst dieselbe Distributionswurzel auf"
assert_file "$windows_root/lib/$WINLAUFEN_BRIDGE_JAR" \
    "Aus der Windows-Installerlage ist lib/ mit dem Bridge-Artefakt erreichbar"
assert_file "$windows_root/lib/$WINLAUFEN_LIVE_JAR" \
    "Aus der Windows-Installerlage ist lib/ mit dem Live-Server-Artefakt erreichbar"
# Regression: die Wurzel darf nicht eine Ebene zu hoch bei installer/ stehen
# bleiben, sonst sucht der Installer in installer/bridge/target/.
assert_no_file "$dist_root/installer/lib" "Eine Distribution hat kein installer/lib"
assert_no_file "$dist_root/installer/bridge/target/$WINLAUFEN_BRIDGE_JAR" \
    "Eine Distribution hat kein installer/bridge/target; dieses Maven-Layout darf nicht erwartet werden"
assert_no_file "$dist_root/bridge/target/$WINLAUFEN_BRIDGE_JAR" \
    "Eine Distribution setzt überhaupt kein Maven-target-Verzeichnis voraus"

# Ausführbarer Nachweis desselben Vertrags: der Linux-Installer wird direkt aus
# der Distribution gestartet und muss seine Artefakte in lib/ finden.
root="$work/dist-install"
dist_log="$work/dist-install.log"
if bash "$dist_root/installer/linux/install.sh" --profile all-in-one \
        --staging-root "$root" --no-systemd > "$dist_log" 2>&1; then
    ok "Installer läuft direkt aus der Distribution heraus"
    assert_file "$root/opt/winlaufen-web/lib/$WINLAUFEN_BRIDGE_JAR" \
        "Bridge-Artefakt stammt aus der Distribution, nicht aus einem Source-Baum"
    assert_file "$root/opt/winlaufen-web/lib/$WINLAUFEN_LIVE_JAR" \
        "Live-Server-Artefakt stammt aus der Distribution"
    assert_absent "$dist_log" "target/$WINLAUFEN_BRIDGE_JAR" \
        "Der Installer verlangt in der Distribution kein Maven-target-Verzeichnis"
else
    bad "Installer läuft direkt aus der Distribution heraus" \
        "$(tail -3 "$dist_log" | tr '\n' ' ')"
fi

# Source-Checkout: dieselbe Tiefe zeigt auf die Repository-Wurzel mit dem Root-POM.
source_root=$(cd -- "$repository_root/installer/windows/../.." && pwd -P)
assert_equals "$source_root" "$repository_root" \
    "Aus installer/windows führen zwei Ebenen auf die Repository-Wurzel"
assert_file "$source_root/pom.xml" "Die Repository-Wurzel trägt das Root-POM als Source-Layout-Marke"

echo
echo "=== Installer fragt keine Netzwerkadressen ab ==="
# Ein Netzwerkpflichtfeld würde sich als interaktive Leseanweisung zeigen.
network_prompts=$(grep -nE '(read[^|]*-p|Read-Host)[^\n]*(IP|Adresse|address|Host|host|URL|url|Ziel|[Tt]arget|Domain|WSS|wss)' \
    "$installer_linux" | grep -v '^[0-9]*:\s*#' || true)
[[ -z "$network_prompts" ]] && ok "Linux-Installer hat keine Netzwerkabfrage" \
    || bad "Linux-Installer hat keine Netzwerkabfrage" "$network_prompts"

read_calls=$(grep -cE '^\s*read -r -p' "$installer_linux")
assert_equals "$read_calls" "1" "Linux-Installer stellt genau eine interaktive Frage (Profilauswahl)"
assert_contains "$installer_linux" 'read -r -p "Auswahl [1]: "' "Die einzige Frage ist die Profilauswahl"

ps_prompts=$(grep -nE 'Read-Host' "$installer_windows" | grep -viE 'Auswahl' || true)
[[ -z "$ps_prompts" ]] && ok "Windows-Installer fragt nur das Profil ab" \
    || bad "Windows-Installer fragt nur das Profil ab" "$ps_prompts"

echo
echo "=== Windows-Installer: statische Prüfung ==="
assert_file "$installer_windows" "Windows-Installer vorhanden"
assert_contains "$installer_windows" "ValidateSet('AllInOne', 'BridgeOnly', 'PresentationNode')" \
    "Windows unterstützt All-in-One, Bridge only und Presentation Node"
assert_contains "$installer_windows" "\$installBridge = (\$Profile -ne 'PresentationNode')" \
    "Windows installiert für Presentation Node keine Bridge"
assert_contains "$installer_windows" "\$installLive = (\$Profile -ne 'BridgeOnly')" \
    "Windows installiert für Bridge only keinen Live Server"
assert_contains "$installer_windows" "Remove-BackgroundTask -TaskName \$BridgeTaskName" \
    "Windows entfernt beim Wechsel zu Presentation Node die Bridge-Aufgabe"
assert_contains "$installer_windows" "New-ScheduledTaskTrigger -AtStartup" \
    "Windows-Dienste starten beim Systemstart"
assert_contains "$installer_windows" "Unregister-ScheduledTask -TaskName \$TaskName -Confirm:\$false -ErrorAction SilentlyContinue" \
    "Windows-Aufgaben werden idempotent ersetzt statt dupliziert"
assert_contains "$installer_windows" "javaw.exe" "Windows startet ohne Konsolenfenster"
assert_contains "$installer_windows" "BEIBEHALTEN: bestehende bridge.properties" \
    "Windows schützt bestehende Konfiguration"
assert_contains "$installer_windows" "outputs.0.endpoint=ws://127.0.0.1:\$LiveWsPort\$IngestPathPrefix\$LiveChannel" \
    "Windows All-in-One nutzt den regulären Bridge->Live-Server-Pfad"
assert_contains "$installer_windows" 'Split-Path -Parent (Split-Path -Parent $PSScriptRoot)' \
    "Windows-Installer löst seine Wurzel zwei Ebenen über installer\\windows auf"
assert_absent "$installer_windows" '$DistPath = Split-Path -Parent $PSScriptRoot' \
    "Windows-Installer bleibt nicht eine Ebene zu hoch bei installer\\ stehen"
assert_contains "$installer_windows" "Resolve-ArtifactLayout" \
    "Windows-Installer trennt Distribution und Source-Checkout in einer eigenen Auflösung"
assert_contains "$installer_windows" "Test-Path -LiteralPath (Join-Path \$Root 'pom.xml') -PathType Leaf" \
    "Windows-Installer erkennt das Source-Layout am Root-POM statt es zu raten"
assert_contains "$installer_windows" "Test-Path -LiteralPath \$libDir -PathType Container" \
    "Windows-Installer erkennt das Distributionslayout an lib\\"
assert_contains "$installer_windows" 'Join-Path $Root "bridge\target\$BridgeJar"' \
    "Das Maven-Layout hängt an derselben Wurzel wie lib\\ und nicht an installer\\"
assert_contains "$installer_windows" "\$runtimeSource = Join-Path \$DistPath 'runtime'" \
    "Die gebündelte Runtime wird aus der Distributionswurzel installiert"
assert_contains "$installer_windows" "Invoke-PortPreflight" \
    "Windows führt vor der Installation einen Port-Preflight aus"
assert_contains "$installer_windows" "Assert-ListenerPortAvailable -Port \$LiveHttpPort" \
    "Windows prüft den HTTP-Port profilabhängig"
assert_contains "$installer_windows" "Assert-ListenerPortAvailable -Port \$LiveWsPort" \
    "Windows prüft den WebSocket-Port profilabhängig"
assert_contains "$installer_windows" "Assert-ListenerPortAvailable -Port \$ControlPort" \
    "Windows prüft den Bridge-Control-Port profilabhängig"
assert_contains "$installer_windows" "Wait-InstalledRuntime" \
    "Windows validiert gestartete Hintergrunddienste und Listener"
assert_contains "$installer_windows" "Get-BridgeOperationalDiagnostic" \
    "Windows diagnostiziert Quellen und Targets nach dem lokalen Start"
assert_contains "$installer_windows" "Get-LocalOutputState" \
    "Windows beobachtet den lokalen All-in-One-Datenpfad"
assert_contains "$installer_windows" "Verbindungszustand ist niemals ein" \
    "Windows behandelt Verbindungen ausdrücklich nicht als Installationsfehler"
assert_absent "$installer_windows" "Wait-LocalOutputConnected" \
    "Windows besitzt keine harte Local-Target-Startbedingung mehr"
assert_contains "$installer_windows" "api/v1/status" \
    "Windows liest den bestehenden Bridge-Control-Statusvertrag"
assert_contains "$installer_windows" "Test-ListenerOwnedByThisInstallation" \
    "Windows erkennt Listener der bestehenden eigenen Installation"
assert_contains "$installer_windows" "Assert-ConfigurationPrerequisites" \
    "Windows prüft bestehende Konfiguration vor dem Stop"
assert_contains "$installer_windows" "Restore-PreviouslyRunningTasks -TaskNames \$previouslyRunningTasks" \
    "Windows versucht nach einem Fehler den vorherigen Taskzustand wiederherzustellen"
assert_contains "$installer_windows" "Update-PropertiesLines" \
    "Windows migriert Properties zeilenweise"
assert_contains "$installer_windows" "Regex]::Split(\$content, '\\r\\n|\\n')" \
    "Windows verarbeitet CRLF und LF explizit"
assert_contains "$installer_windows" 'endpoint=ws\\://127\.0\.0\.1\\:8081/bridge/v1/channels/local$' \
    "Windows erkennt Properties.store-Escaping nur für den exakten alten Default"
assert_contains "$installer_windows" "PowerShell als Administrator starten" \
    "Windows fordert bei fehlenden Rechten eine Administrator-PowerShell"
assert_contains "$installer_windows" "New-NetFirewallRule -Name \$rule.Name" \
    "Windows legt eigene benannte Firewallregeln an"
assert_contains "$installer_windows" "Name = 'WinLaufenWeb-BridgeControl-44442'; Port = 44442; Role = 'Bridge'; Profiles = 'Private,Domain'; Remote = 'Any'" \
    "Windows gibt Bridge Control nur in Private-/Domain-Netzen frei"
assert_contains "$installer_windows" "Name = 'WinLaufenWeb-HTTP-44440-Public'; Port = 44440; Role = 'Live'; Profiles = 'Public'; Remote = 'LocalSubnet'" \
    "Windows gibt die Web View im Profil Public nur für das lokale Subnetz frei (#134)"
assert_contains "$installer_windows" "Name = 'WinLaufenWeb-WebSocket-44441-Public'; Port = 44441; Role = 'Live'; Profiles = 'Public'; Remote = 'LocalSubnet'" \
    "Windows gibt den Live WebSocket im Profil Public nur für das lokale Subnetz frei (#134)"
assert_absent "$installer_windows" "Role = 'Bridge'; Profiles = 'Public'" \
    "Windows legt keine Public-Freigabe für Bridge Control an"
assert_contains "$installer_windows" '-RemoteAddress $rule.Remote' \
    "Windows setzt die Einschränkung der Gegenstelle je Regel"

windows_java_line=$(grep -n '^\$javaExe = Resolve-JavaExecutable' "$installer_windows" | cut -d: -f1)
windows_config_check_line=$(grep -n '^Assert-ConfigurationPrerequisites$' "$installer_windows" | cut -d: -f1)
windows_first_preflight_line=$(grep -n '^Invoke-PortPreflight -AllowInstalledListeners$' "$installer_windows" | cut -d: -f1)
windows_snapshot_line=$(grep -n '^\$previouslyRunningTasks = ' "$installer_windows" | cut -d: -f1)
windows_stop_line=$(grep -n '^    Stop-ExistingWinLaufenProcesses$' "$installer_windows" | cut -d: -f1)
windows_validation_line=$(grep -n '^    \$localRuntimeValidated = \$true$' "$installer_windows" | cut -d: -f1)
windows_firewall_line=$(grep -n '^    Sync-WindowsFirewallRules$' "$installer_windows" | cut -d: -f1)
windows_profile_cleanup_line=$(grep -n '^        Remove-BackgroundTask -TaskName \$LiveTaskName$' "$installer_windows" | cut -d: -f1)
windows_diagnostic_line=$(grep -n '^        \$bridgeDiagnostic = Get-BridgeOperationalDiagnostic$' "$installer_windows" | cut -d: -f1)

if [[ -n "$windows_java_line" && -n "$windows_config_check_line" &&
      -n "$windows_first_preflight_line" && -n "$windows_snapshot_line" &&
      -n "$windows_stop_line" && "$windows_java_line" -lt "$windows_stop_line" &&
      "$windows_config_check_line" -lt "$windows_stop_line" &&
      "$windows_first_preflight_line" -lt "$windows_stop_line" &&
      "$windows_snapshot_line" -lt "$windows_stop_line" ]]; then
    ok "Windows erledigt fehleranfällige Preflights vor dem Stop einer laufenden Installation"
else
    bad "Windows erledigt fehleranfällige Preflights vor dem Stop einer laufenden Installation" \
        "Java=$windows_java_line Config=$windows_config_check_line Port=$windows_first_preflight_line Snapshot=$windows_snapshot_line Stop=$windows_stop_line"
fi

if [[ -n "$windows_firewall_line" && -n "$windows_diagnostic_line" &&
      "$windows_firewall_line" -lt "$windows_diagnostic_line" ]]; then
    ok "Windows diagnostiziert externe Verbindungen erst nach der Firewall-Synchronisierung"
else
    bad "Windows diagnostiziert externe Verbindungen erst nach der Firewall-Synchronisierung" \
        "Firewall=$windows_firewall_line Diagnose=$windows_diagnostic_line"
fi

windows_operational_diagnostic=$(sed -n \
    '/^function Get-BridgeOperationalDiagnostic {/,/^}$/p' "$installer_windows")
[[ "$windows_operational_diagnostic" != *'throw '* ]] \
    && ok "Windows-Source-/Target-Diagnose kann die Installation nicht per throw abbrechen" \
    || bad "Windows-Source-/Target-Diagnose kann die Installation nicht per throw abbrechen" \
        "$windows_operational_diagnostic"

if [[ -n "$windows_validation_line" && -n "$windows_firewall_line" &&
      "$windows_validation_line" -lt "$windows_firewall_line" ]]; then
    ok "Windows synchronisiert Firewallregeln erst nach erfolgreicher Runtime-Validierung"
else
    bad "Windows synchronisiert Firewallregeln erst nach erfolgreicher Runtime-Validierung" \
        "Validierung=$windows_validation_line Firewall=$windows_firewall_line"
fi

if [[ -n "$windows_firewall_line" && -n "$windows_profile_cleanup_line" &&
      "$windows_firewall_line" -lt "$windows_profile_cleanup_line" ]]; then
    ok "Windows entfernt bei Profilwechsel alte Tasks erst nach erfolgreichem Abschluss"
else
    bad "Windows entfernt bei Profilwechsel alte Tasks erst nach erfolgreichem Abschluss" \
        "Firewall=$windows_firewall_line Profilbereinigung=$windows_profile_cleanup_line"
fi

assert_contains "$installer_windows" '$previouslyRunningTasks = @(Get-RunningWinLaufenTasks)' \
    "Windows behandelt einen Fresh Install ohne vorhandene Tasks als leeren Ausgangszustand"
assert_contains "$installer_windows" 'if ($installationWasStopped -and $previouslyRunningTasks.Count -gt 0)' \
    "Windows startet beim Fresh Install keine nicht vorhandenen Tasks zurück"
for firewall_rule in WinLaufenWeb-HTTP-44440 WinLaufenWeb-WebSocket-44441 \
                     WinLaufenWeb-BridgeControl-44442 WinLaufenWeb-HTTP-44440-Public \
                     WinLaufenWeb-WebSocket-44441-Public; do
    assert_contains "$uninstaller_windows" "'$firewall_rule'" \
        "Windows-Uninstaller kennt nur eigene Regel $firewall_rule"
done
assert_contains "$uninstaller_windows" "Get-NetFirewallRule -Name \$ruleName" \
    "Windows-Uninstaller entfernt Firewallregeln über exakte Namen"
assert_absent "$uninstaller_windows" "Get-NetFirewallRule -Group" \
    "Windows-Uninstaller entfernt keine fremden Regeln über eine breite Gruppe"
assert_contains "$installer_linux" 'chmod 0600 "$accounts_file"' \
    "Die Kontendatei hat 0600 (Standard „Lokale Benutzerkonten“, #98)"
assert_contains "$installer_linux" 'chown "$SERVICE_USER:$SERVICE_GROUP" "$accounts_file"' \
    "Die Kontendatei gehört dem Dienstkonto, damit Bridge Control Passwörter ändern kann"
assert_contains "$repository_root/installer/linux/winlaufen-web" 'chmod 0600 "$file"; chown winlaufen:winlaufen "$file"' \
    "--reset-admin-password hinterlässt die Kontendatei mit 0600 beim Dienstkonto"
assert_contains "$installer_linux" "validate_units" \
    "Linux validiert gestartete systemd-Dienste"
assert_contains "$installer_linux" "NRestarts" \
    "Linux erkennt Restart-Schleifen in der Startphase"
assert_contains "$installer_linux" "--property=MainPID" \
    "Linux übernimmt bei Reinstall nur Listener des eigenen Dienstprozesses"
assert_contains "$installer_linux" "wait_for_http" \
    "Linux prüft Bridge Control und Web View funktional"
assert_absent "$installer_linux" "ufw allow" \
    "Linux-Installer legt keine UFW-Regel an"
assert_absent "$installer_linux" "firewall-cmd --add" \
    "Linux-Installer legt keine firewalld-Regel an"
assert_absent "$installer_linux" "nft add" \
    "Linux-Installer legt keine nftables-Regel an"
windows_preflight=$(sed -n '/^function Invoke-PortPreflight {/,/^}/p' "$installer_windows")
[[ "$windows_preflight" != *'$SourcePort'* ]] \
    && ok "Windows behandelt TCP 4444 nicht als lokalen Listener" \
    || bad "Windows behandelt TCP 4444 nicht als lokalen Listener" "$windows_preflight"

assert_file "$windows_legacy_fixture" "Windows-CRLF-Legacy-Fixture vorhanden"
grep -q $'\r$' "$windows_legacy_fixture" \
    && ok "Windows-Legacy-Fixture verwendet CRLF" \
    || bad "Windows-Legacy-Fixture verwendet CRLF"
assert_contains "$windows_legacy_fixture" \
    'outputs.0.endpoint=ws\://127.0.0.1\:8081/bridge/v1/channels/local' \
    "Windows-Fixture enthält echtes Properties.store-Escaping"
assert_contains "$windows_legacy_fixture" \
    'outputs.1.endpoint=ws\://127.0.0.1\:9081/bridge/v1/channels/local' \
    "Windows-Fixture enthält einen unverändert zu lassenden Port"
assert_contains "$windows_legacy_fixture" \
    'outputs.2.endpoint=ws\://192.168.1.20\:8081/bridge/v1/channels/local' \
    "Windows-Fixture enthält einen unverändert zu lassenden Host"
assert_contains "$windows_legacy_fixture" \
    'outputs.3.endpoint=ws\://127.0.0.1\:44441/bridge/v1/channels/local' \
    "Windows-Fixture enthält den bereits aktuellen Endpunkt"

echo
echo "=== Windows: Java-Erkennung über den Konsolen-Launcher ==="
# Suchmuster und Mindestversion werden aus dem Installer selbst gelesen, damit die
# Fixtures den real verwendeten Vertrag prüfen und nicht eine Kopie davon.
java_pattern=$(grep -oE "java\\\\[.]specification\\\\[.]version[^']*" "$installer_windows" | head -1)
windows_java_release=$(grep -oP '^\$JavaRelease\s*=\s*\K[0-9]+' "$installer_windows")
[[ -n "$java_pattern" ]] \
    && ok "Suchmuster der Versionsprobe ist im Installer auffindbar" \
    || bad "Suchmuster der Versionsprobe ist im Installer auffindbar"
assert_equals "$windows_java_release" "$WINLAUFEN_JAVA_RELEASE" \
    "Windows-Installer verlangt dieselbe Java-Version wie das Manifest"

java_major_of() {
    python3 - "$java_pattern" "$1" <<'PY'
import re
import sys

pattern, path = sys.argv[1], sys.argv[2]
with open(path, encoding='utf-8') as handle:
    match = re.search(pattern, handle.read())
print(match.group(1) if match else '0')
PY
}

assert_java_major() {
    local fixture="$java_version_fixtures/$1"
    assert_file "$fixture" "Java-Fixture vorhanden: $1"
    assert_equals "$(java_major_of "$fixture")" "$2" "$3"
}

assert_java_decision() {
    local fixture="$java_version_fixtures/$1" major decision
    major=$(java_major_of "$fixture")
    decision="abgelehnt"
    ((major >= windows_java_release)) && decision="akzeptiert"
    assert_equals "$decision" "$2" "$3"
}

assert_java_major temurin-25.txt 25 "Echte JDK-25-Ausgabe ergibt Major 25"
assert_java_major java-26.txt 26 "Neuere Java-Version wird korrekt gelesen"
assert_java_major java-21.txt 21 "Ältere Java-Version wird korrekt gelesen"
assert_java_major java-8.txt 1 "Legacy-Schema 1.8 ergibt Major 1"
assert_java_major unparsebar.txt 0 "Nicht parsebare Ausgabe ergibt keine Version"
assert_java_major javaw-leer.txt 0 "Leere Ausgabe ergibt keine Version"
# java.vm.specification.version steht in echter Ausgabe daneben und trägt eine
# andere Zahl; ein zu weites Muster würde die falsche Zeile lesen.
assert_java_major vm-distraktor.txt 25 \
    "java.vm.specification.version wird nicht mit java.specification.version verwechselt"

assert_java_decision temurin-25.txt akzeptiert "Java 25 wird akzeptiert"
assert_java_decision java-26.txt akzeptiert "Java > 25 wird akzeptiert"
assert_java_decision java-21.txt abgelehnt "Java < 25 wird abgelehnt"
assert_java_decision java-8.txt abgelehnt "Java 1.8 wird abgelehnt"
assert_java_decision unparsebar.txt abgelehnt "Nicht parsebare Ausgabe wird abgelehnt"
# Regression: genau so verhielt sich javaw.exe unter Windows 11 - die Probe lieferte
# nichts und eine korrekt installierte Java-25-Runtime wurde abgelehnt.
assert_java_decision javaw-leer.txt abgelehnt \
    "Eine leere Probenausgabe darf nie als gültige Runtime durchgehen"

# Java schreibt -XshowSettings auf stderr. stdout ist leer, der Informationsträger
# ist der Fehlerstrom - genau deshalb muss der Installer beide Ströme zusammenführen.
java_major_of_streams() {
    python3 - "$java_pattern" "$1" "$2" <<'PY'
import re
import sys

pattern, stdout_path, stderr_path = sys.argv[1], sys.argv[2], sys.argv[3]


def read(path):
    with open(path, encoding='utf-8') as handle:
        return handle.read()


match = re.search(pattern, read(stdout_path) + '\n' + read(stderr_path))
print(match.group(1) if match else '0')
PY
}

assert_file "$java_version_fixtures/stdout-leer.txt" "Leerer stdout-Strom als Fixture vorhanden"
assert_equals \
    "$(java_major_of_streams "$java_version_fixtures/stdout-leer.txt" "$java_version_fixtures/temurin-25.txt")" \
    "25" "Version wird gelesen, wenn sie ausschließlich auf stderr steht"
assert_equals \
    "$(java_major_of_streams "$java_version_fixtures/temurin-25.txt" "$java_version_fixtures/stdout-leer.txt")" \
    "25" "Version wird auch gelesen, wenn sie auf stdout steht"
assert_equals \
    "$(java_major_of_streams "$java_version_fixtures/stdout-leer.txt" "$java_version_fixtures/javaw-leer.txt")" \
    "0" "Zwei leere Ströme ergeben keine Version"

windows_java_probe=$(sed -n '/^function Get-JavaMajorVersion {/,/^}$/p' "$installer_windows")
[[ "$windows_java_probe" == *'-XshowSettings:properties'* ]] \
    && ok "Versionsprobe fragt die Java-Properties ab" \
    || bad "Versionsprobe fragt die Java-Properties ab"
[[ "$windows_java_probe" != *javaw* ]] \
    && ok "Versionsprobe verwendet nie javaw.exe" \
    || bad "Versionsprobe verwendet nie javaw.exe" "$windows_java_probe"

# Regression: unter Windows PowerShell 5.1 werden native stderr-Zeilen zu
# ErrorRecords. Mit dem global gesetzten $ErrorActionPreference = 'Stop' bricht
# "& $JavaExe ... 2>&1" deshalb schon bei der ersten Java-Ausgabezeile ab. Die
# Probe muss daher einen eigenen Prozess mit umgeleiteten Strömen verwenden.
[[ "$windows_java_probe" == *'System.Diagnostics.ProcessStartInfo'* ]] \
    && ok "Versionsprobe startet einen eigenen Prozess statt eines PowerShell-Aufrufs" \
    || bad "Versionsprobe startet einen eigenen Prozess statt eines PowerShell-Aufrufs" \
        "$windows_java_probe"
[[ "$windows_java_probe" == *'[System.Diagnostics.Process]::Start($startInfo)'* ]] \
    && ok "Versionsprobe startet den Prozess über System.Diagnostics.Process" \
    || bad "Versionsprobe startet den Prozess über System.Diagnostics.Process"
[[ "$windows_java_probe" == *'$startInfo.UseShellExecute = $false'* ]] \
    && ok "Versionsprobe läuft ohne Shell" \
    || bad "Versionsprobe läuft ohne Shell"
[[ "$windows_java_probe" == *'$startInfo.RedirectStandardOutput = $true'* ]] \
    && ok "Versionsprobe leitet stdout selbst um" \
    || bad "Versionsprobe leitet stdout selbst um"
[[ "$windows_java_probe" == *'$startInfo.RedirectStandardError = $true'* ]] \
    && ok "Versionsprobe leitet stderr selbst um" \
    || bad "Versionsprobe leitet stderr selbst um"
[[ "$windows_java_probe" == *'$process.StandardOutput.ReadToEndAsync()'* ]] \
    && ok "Versionsprobe liest stdout vollständig" \
    || bad "Versionsprobe liest stdout vollständig"
[[ "$windows_java_probe" == *'$process.StandardError.ReadToEndAsync()'* ]] \
    && ok "Versionsprobe liest stderr vollständig" \
    || bad "Versionsprobe liest stderr vollständig"
[[ "$windows_java_probe" == *'$process.WaitForExit()'* ]] \
    && ok "Versionsprobe wartet auf das Prozessende" \
    || bad "Versionsprobe wartet auf das Prozessende"
[[ "$windows_java_probe" == *'[regex]::Match('* ]] \
    && ok "Version wird über einen .NET-Regex statt über Select-String gelesen" \
    || bad "Version wird über einen .NET-Regex statt über Select-String gelesen"
[[ "$windows_java_probe" == *'"$standardOutput`n$standardError"'* ]] \
    && ok "Version wird aus stdout und stderr zusammen geparst" \
    || bad "Version wird aus stdout und stderr zusammen geparst"
[[ "$windows_java_probe" != *'2>&1'* ]] \
    && ok "Versionsprobe hängt nicht mehr am PowerShell-Fehlerstrom" \
    || bad "Versionsprobe hängt nicht mehr am PowerShell-Fehlerstrom" "$windows_java_probe"
[[ "$windows_java_probe" != *'& $JavaExe'* ]] \
    && ok "Der alte direkte Native-Aufruf als Versionsprobe ist entfernt" \
    || bad "Der alte direkte Native-Aufruf als Versionsprobe ist entfernt" "$windows_java_probe"
assert_contains "$installer_windows" "\$ErrorActionPreference = 'Stop'" \
    "Der Installer bleibt global auf ErrorActionPreference Stop"
[[ "$windows_java_probe" != *'ErrorActionPreference'* ]] \
    && ok "Die Probe verstellt ErrorActionPreference nicht als Ersatzlösung" \
    || bad "Die Probe verstellt ErrorActionPreference nicht als Ersatzlösung"
assert_absent "$installer_windows" "Get-Command 'javaw.exe'" \
    "javaw.exe wird nicht mehr als Java-Kandidat gesucht"
assert_contains "$installer_windows" "Get-Command 'java.exe' -All" \
    "System-Java wird über den Konsolen-Launcher im PATH gesucht"
assert_contains "$installer_windows" "Join-Path \$env:JAVA_HOME 'bin\\java.exe'" \
    "JAVA_HOME wird berücksichtigt und über Join-Path zusammengesetzt"

windows_java_launcher=$(sed -n '/^function Select-RuntimeLauncher {/,/^}$/p' "$installer_windows")
[[ "$windows_java_launcher" == *'Split-Path -Parent $JavaExe'* ]] \
    && ok "Startprogramm stammt aus derselben Java-Installation wie die Prüfung" \
    || bad "Startprogramm stammt aus derselben Java-Installation wie die Prüfung"
[[ "$windows_java_launcher" == *"'javaw.exe'"* ]] \
    && ok "javaw.exe bleibt das bevorzugte Startprogramm ohne Konsolenfenster" \
    || bad "javaw.exe bleibt das bevorzugte Startprogramm ohne Konsolenfenster"
[[ "$windows_java_launcher" == *'return $JavaExe'* ]] \
    && ok "Ohne javaw.exe wird die geprüfte java.exe gestartet" \
    || bad "Ohne javaw.exe wird die geprüfte java.exe gestartet"

windows_java_resolve=$(sed -n '/^function Resolve-JavaExecutable {/,/^}$/p' "$installer_windows")
[[ "$windows_java_resolve" == *'runtime\bin\java.exe'* ]] \
    && ok "Gebündelte Runtime wird über ihre java.exe geprüft" \
    || bad "Gebündelte Runtime wird über ihre java.exe geprüft"
[[ "$windows_java_resolve" == *'Get-JavaMajorVersion -JavaExe $bundledJava'* ]] \
    && ok "Gebündelte Runtime wird nicht ungeprüft akzeptiert" \
    || bad "Gebündelte Runtime wird nicht ungeprüft akzeptiert"
[[ "$windows_java_resolve" == *'Join-Path $InstalledPrefix "runtime\bin\$bundledLauncher"'* ]] \
    && ok "Gebündelte Runtime wird nach der Installation aus dem Zielpfad gestartet" \
    || bad "Gebündelte Runtime wird nach der Installation aus dem Zielpfad gestartet"
echo
echo "=== Erstinstallation und Upgrade als Bedienkonzept ==="
# Beide Installer laufen hier nicht durch (die produktiven Ports sind auf einem
# Entwicklerrechner oft belegt), deshalb wird die Bedienlogik an den Skripten selbst
# festgehalten. Die reale Ausgabe prüft weiter unten der Installerlauf.
for installer in "$installer_linux" "$installer_windows"; do
    name=$(basename "$installer")
    assert_contains "$installer" "Erstinstallation" "$name kennt den Modus Erstinstallation"
    assert_contains "$installer" "Upgrade" "$name kennt den Modus Upgrade"
    assert_contains "$installer" "Die vorhandene WinLaufen-Installation wird nicht verändert" \
        "$name sagt ausdrücklich, dass WinLaufen unangetastet bleibt"
    assert_contains "$installer" "AKTUALISIERT" "$name kennzeichnet aktualisierte Bestandteile"
    assert_contains "$installer" "BEIBEHALTEN" "$name kennzeichnet beibehaltene Bestandteile"
    assert_contains "$installer" "NEU ANGELEGT" "$name fasst eine Erstinstallation zusammen"
    assert_contains "$installer" "UNVERÄNDERT" "$name nennt WinLaufen als unverändert"
    assert_contains "$installer" "BEIBEHALTEN: bestehende bridge.properties" \
        "$name benennt die erhaltene Bridge-Konfiguration konkret"
    assert_contains "$installer" "BEIBEHALTEN: importierte Startliste" \
        "$name benennt die erhaltene Startliste konkret"
done
# Die Erkennung darf nicht an einem einzelnen Verzeichnis hängen.
assert_contains "$installer_linux" 'existing_installation()' \
    "Linux erkennt eine bestehende Installation über eine eigene Prüfung"
assert_contains "$installer_windows" 'function Test-ExistingInstallation' \
    "Windows erkennt eine bestehende Installation über eine eigene Prüfung"

echo
echo "=== Erzeugte Konfigurationsdateien: ASCII-Kommentare ==="
# Diese Prüfung läuft an den Vorlagen und nicht am Ergebnis eines Installerlaufs,
# damit sie auch auf einem Rechner greift, auf dem die produktiven Ports belegt sind.
# Ein Umlaut in einer Properties-Datei ist genau die Stelle, an der eine falsche
# Codepage sichtbar wird -- und erklärt dabei nichts, was ohne ihn unklar wäre.
if python3 - "$installer_windows" "$installer_linux" > "$work/config-templates.log" 2>&1 <<'TEMPLATES'
import re
import sys

windows = open(sys.argv[1], encoding='utf-8-sig').read()
linux = open(sys.argv[2], encoding='utf-8').read()

templates = re.findall(r'\$content = @"\n(.*?)\n"@', windows, re.S)
assert len(templates) == 3, f'Windows: erwartet 3 Vorlagen, gefunden {len(templates)}'
templates += re.findall(r'cat > "\$\(staged "\$(?:bridge|live)_config"\)" <<EOF\n(.*?)\nEOF',
                        linux, re.S)
assert len(templates) == 6, f'Linux: erwartet 3 weitere Vorlagen, gefunden {len(templates) - 3}'

for body in templates:
    broken = sorted({character for character in body if ord(character) > 127})
    assert not broken, f'Nicht-ASCII in Vorlage: {broken}\n{body.splitlines()[0]}'
    assert 'Erstellt bei der Installation' in body, body.splitlines()[0]

bridge = [body for body in templates if 'config.version=2' in body]
assert len(bridge) == 4, f'erwartet 4 Bridge-Vorlagen, gefunden {len(bridge)}'
for body in bridge:
    assert 'Konfiguration und Status: http://<bridge-ip>:' in body, body.splitlines()[0]
    assert 'competition.timezone' in body, body.splitlines()[0]
    assert 'Bridge Control vornehmen' not in body, 'alter, nicht mehr zutreffender Kommentar'
TEMPLATES
then
    ok "Beide Installer erzeugen Konfigurationsdateien mit ASCII-Kommentaren"
else
    bad "Beide Installer erzeugen Konfigurationsdateien mit ASCII-Kommentaren" \
        "$(cat "$work/config-templates.log")"
fi

echo
echo "=== Windows: die geplante Aufgabe besitzt den Java-Prozess ==="
# Der eigentliche Nachweis kann nur auf Windows erbracht werden: Stop-ScheduledTask
# beendet den Dienst wirklich. Hier wird das geprüft, was diesen Nachweis überhaupt
# erst möglich macht — dass zwischen Aufgabe und Java-Prozess nichts mehr steht.
# Vorher rief die Aufgabe cmd.exe mit einer Batchdatei auf; cmd wartet nicht auf
# javaw.exe, war sofort fertig, und der Dienst lief losgelöst weiter.
assert_contains "$installer_windows" '$action = New-ScheduledTaskAction -Execute $Executable' \
    "Die Aufgabe startet den Java-Prozess direkt"
assert_absent "$installer_windows" "New-ScheduledTaskAction -Execute 'cmd.exe'" \
    "Zwischen Aufgabe und Dienst steht kein cmd.exe mehr"
assert_absent "$installer_windows" "New-ScheduledTaskAction -Execute 'powershell.exe'" \
    "Zwischen Aufgabe und Dienst steht kein PowerShell mehr"
assert_contains "$installer_windows" \
    'Register-BackgroundTask -TaskName $BridgeTaskName -Executable $javaExe -Arguments $bridgeArguments' \
    "Die Bridge-Aufgabe führt Java mit den Bridge-Argumenten aus"
assert_contains "$installer_windows" \
    'Register-BackgroundTask -TaskName $LiveTaskName -Executable $javaExe -Arguments $liveArguments' \
    "Die Live-Server-Aufgabe führt Java mit den Live-Server-Argumenten aus"

# Es darf keine Startskripte mehr geben, die den Prozess wieder entkoppeln könnten.
for stale in 'start-bridge.cmd' 'start-live-server.cmd' 'start-live-server.ps1'; do
    assert_absent "$installer_windows" "Set-Content -LiteralPath (Get-StagedPath \$$(printf '%s' "${stale%%.*}")Launcher)" \
        "Kein Startskript mehr erzeugt: $stale"
done
assert_contains "$installer_windows" \
    "foreach (\$stale in @('start-bridge.cmd', 'start-live-server.cmd', 'start-live-server.ps1'))" \
    "Startskripte früherer Installationen werden beim Upgrade entfernt"

# Argumente gehen ungequotet verloren, sobald ein Pfad ein Leerzeichen enthält —
# und der Standardpfad enthält eines.
assert_contains "$installer_windows" 'ConvertTo-CommandLineArgument $_' \
    "Die Argumente der Aufgabe werden nach den Regeln von CommandLineToArgvW zitiert"
assert_contains "$installer_windows" '$bridgeArguments = @("-D$BridgeConfigProperty=$bridgeConfig", '"'"'-jar'"'"',' \
    "Die Bridge bekommt ihren Konfigurationspfad als Systemproperty"
assert_contains "$installer_windows" '$liveArguments = @("-D$LiveConfigProperty=$liveConfig", '"'"'-jar'"'"',' \
    "Der Live Server bekommt nur den Pfad seiner Datei als Systemproperty (#31)"
assert_absent "$installer_windows" '$liveArguments += "-D$key=' \
    "Die Live-Server-Datei wird nicht mehr in Argumente der Aufgabe expandiert, auch nicht das Secret"
assert_contains "$installer_windows" "\$LiveConfigProperty   = 'winlaufen.live.config'" \
    "Der Installer nennt dieselbe Systemproperty wie der Live Server"
grep -q 'CONFIG_FILE_PROPERTY = "winlaufen.live.config"' \
        "$repository_root/live-server/src/main/java/de/winlaufen/web/liveserver/config/LiveServerConfig.java" \
    && ok "Der Live Server liest dieselbe Systemproperty wie der Installer" \
    || bad "Der Live Server liest dieselbe Systemproperty wie der Installer"
! grep -qE '^winlaufen\.live\.secret=' "$installer_windows" \
    && ok "Windows: neue Live-Server-Datei ohne früheren Standardschlüssel (#34)" \
    || bad "Windows: neue Live-Server-Datei ohne früheren Standardschlüssel (#34)"
assert_contains "$installer_windows" 'winlaufen.live.approvals=$approvalsFile' \
    "Windows: der Live Server liest die Freigaben (#14)"
assert_contains "$installer_windows" 'outputs.0.secret=$(New-BridgeKey)' \
    "Windows: die lokale Bridge bekommt einen eigenen Schlüssel"
assert_contains "$installer_windows" 'if ($installBridge) { Register-LocalBridge }' \
    "Windows All-in-One: der Installer gibt die lokale Bridge frei"
assert_contains "$installer_windows" 'Update-LiveSecurityDefaults -Path $stagedLiveConfig' \
    "Windows-Upgrade: früherer Standardschlüssel wird entfernt, Freigabepfade ergänzt"
assert_contains "$installer_windows" "[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes(\$bytes)" \
    "Windows: der Schlüssel kommt aus dem kryptografischen Zufall"
assert_contains "$installer_windows" "}.GetNewClosure()" \
    "Windows: die Ersetzung sieht ihre eigenen Werte, nicht die Schleifenvariable des Helfers"
assert_contains "$installer_linux" '-jar "$INSTALL_PREFIX/lib/$WINLAUFEN_BRIDGE_JAR" --create-initial-account' \
    "Linux: der Installer legt das erste Konto von Bridge Control über die Bridge an (#56)"
assert_contains "$installer_windows" '--create-initial-account 2>&1' \
    "Windows: der Installer legt das erste Konto von Bridge Control über die Bridge an (#56)"
assert_contains "$installer_windows" "Join-Path (Split-Path -Parent \$javaExe) 'java.exe'" \
    "Windows: das Konto wird mit java.exe angelegt, damit das Passwort ankommt"
assert_contains "$installer_windows" "/inheritance:r /grant:r '*S-1-5-18:(OI)(CI)(F)' '*S-1-5-32-544:(OI)(CI)(F)'" \
    "Windows: Konfigurationsordner nur für SYSTEM und Administratoren, ohne Vererbung"
assert_contains "$installer_windows" 'Protect-ConfigDirectory -Path $ConfigDir' \
    "Windows: Installer und Upgrade setzen die Rechte des Konfigurationsordners"
assert_contains "$installer_windows" 'Protect-SecretFile -Path $stagedLiveConfig' \
    "Die Live-Server-Datei erhält eigene Rechte"
assert_contains "$installer_windows" "/inheritance:r /grant:r '*S-1-5-18:(F)' '*S-1-5-32-544:(F)'" \
    "Nur SYSTEM und Administratoren dürfen die Live-Server-Datei lesen"

# Ein Upgrade darf keinen alten Java-Prozess auf den Ports zurücklassen.
assert_contains "$installer_windows" \
    'Where-Object { $_.CommandLine -and $_.CommandLine -like "*$InstallPrefix*" }' \
    "Das Upgrade erkennt laufende Prozesse dieser Installation an ihrer Befehlszeile"
assert_contains "$installer_windows" 'Stop-Process -Id $_.ProcessId -Force' \
    "Das Upgrade beendet sie wirklich, statt sich auf die Aufgabe zu verlassen"
# Regression: Der frühere Starter startete javaw.exe und war sofort fertig. Genau
# diese Konstruktion darf nicht zurückkehren.
assert_absent "$installer_windows" '$launcherScript = @"' \
    "Es wird keine Startskript-Vorlage mehr erzeugt"
assert_absent "$installer_windows" 'exit /b %errorlevel%' \
    "Es gibt keine cmd-Hülle mehr, die einen Exit-Code weiterreichen müsste"

# Die Quotierungsregeln von CommandLineToArgvW werden hier als Vertrag geprüft.
# Die PowerShell-Umsetzung wird zusätzlich strukturell festgenagelt, damit eine
# Änderung dort nicht unbemerkt an diesem Modell vorbeigeht.
if python3 - "$installer_windows" > "$work/argument-quoting.log" 2>&1 <<'PY'
import re
import sys


def quote(value):
    if len(value) > 0 and not re.search(r'[\s"]', value):
        return value
    out, index = ['"'], 0
    while index < len(value):
        backslashes = 0
        while index < len(value) and value[index] == '\\':
            backslashes += 1
            index += 1
        if index == len(value):
            out.append('\\' * (backslashes * 2))
        elif value[index] == '"':
            out.append('\\' * (backslashes * 2 + 1))
            out.append('"')
            index += 1
        else:
            out.append('\\' * backslashes)
            out.append(value[index])
            index += 1
    out.append('"')
    return ''.join(out)


def parse(commandline):
    args, current, index, quoted, started = [], [], 0, False, False
    while index < len(commandline):
        char = commandline[index]
        if char == '\\':
            backslashes = 0
            while index < len(commandline) and commandline[index] == '\\':
                backslashes += 1
                index += 1
            if index < len(commandline) and commandline[index] == '"':
                current.append('\\' * (backslashes // 2))
                started = True
                if backslashes % 2 == 0:
                    quoted = not quoted
                else:
                    current.append('"')
                index += 1
            else:
                current.append('\\' * backslashes)
                started = True
        elif char == '"':
            quoted = not quoted
            started = True
            index += 1
        elif char in ' \t' and not quoted:
            if started:
                args.append(''.join(current))
                current, started = [], False
            index += 1
        else:
            current.append(char)
            started = True
            index += 1
    if started:
        args.append(''.join(current))
    return args


cases = [
    '-Dwinlaufen.live.http.port=44440',
    '-Dwinlaufen.live.secret=local-development-secret',
    '-jar',
    r'C:\Program Files\WinLaufen Web\lib\winlaufen-web-live-server.jar',
    '-Dwinlaufen.live.secret=geheim mit leerzeichen',
    '-Dkey=C:\\pfad mit\\',
    '-Dkey=hat"anfuehrungszeichen',
    '',
]
for case in cases:
    assert parse(quote(case)) == [case], (case, quote(case), parse(quote(case)))
joined = ' '.join(quote(case) for case in cases if case != '')
assert parse(joined) == [case for case in cases if case != ''], joined

installer = open(sys.argv[1], encoding='utf-8').read()
for marker in ("[char]'\\'", "[char]'\"'", '$backslashes * 2', '$backslashes * 2 + 1',
               "-notmatch '[\\s\"]'"):
    assert marker in installer, marker
PY
then
    ok "Argumentquotierung überlebt Leerzeichen, Backslashes und Anführungszeichen"
else
    bad "Argumentquotierung überlebt Leerzeichen, Backslashes und Anführungszeichen" \
        "$(tail -3 "$work/argument-quoting.log" | tr '\n' ' ')"
fi

windows_wait_runtime=$(sed -n '/^function Wait-InstalledRuntime {/,/^}$/p' "$installer_windows")
[[ "$windows_wait_runtime" == *'Test-TaskRunning -TaskName $TaskName'* ]] \
    && ok "Readiness verlangt weiterhin eine laufende geplante Aufgabe" \
    || bad "Readiness verlangt weiterhin eine laufende geplante Aufgabe"
[[ "$windows_wait_runtime" == *'Get-ListenerOwner -Port $port'* ]] \
    && ok "Readiness verlangt weiterhin die eigenen Listener" \
    || bad "Readiness verlangt weiterhin die eigenen Listener"
[[ "$windows_wait_runtime" == *'Test-HttpEndpoint -Port $HttpPort'* ]] \
    && ok "Readiness verlangt weiterhin einen erreichbaren HTTP-Endpunkt" \
    || bad "Readiness verlangt weiterhin einen erreichbaren HTTP-Endpunkt"
[[ "$windows_wait_runtime" == *'Start-Sleep -Seconds 3'* ]] \
    && ok "Readiness durchläuft weiterhin eine Stabilitätsphase" \
    || bad "Readiness durchläuft weiterhin eine Stabilitätsphase"
assert_contains "$installer_windows" '-Ports @($LiveHttpPort, $LiveWsPort) -HttpPort $LiveHttpPort' \
    "Live Server wird weiterhin auf 44440 und 44441 plus HTTP geprüft"
assert_contains "$installer_windows" '-Ports @($ControlPort) -HttpPort $ControlPort' \
    "Bridge wird weiterhin auf 44442 plus HTTP geprüft"

echo
echo "=== Kenngrößen stimmen mit dem Anwendungscode überein ==="
code_control_port=$(grep -oP 'DEFAULT_CONTROL_PORT = \K[0-9]+' \
    "$repository_root/bridge/src/main/java/de/winlaufen/web/bridge/config/BridgeConfigStore.java")
assert_equals "$code_control_port" "$WINLAUFEN_CONTROL_PORT" "Bridge-Control-Port stimmt mit dem Code überein"

code_ws_port=$(grep -oP 'port\("winlaufen.live.websocket.port", \K[0-9]+' \
    "$repository_root/live-server/src/main/java/de/winlaufen/web/liveserver/config/LiveServerConfig.java")
assert_equals "$code_ws_port" "$WINLAUFEN_LIVE_WS_PORT" "Live-Server-WebSocket-Port stimmt mit dem Code überein"

code_http_port=$(grep -oP 'port\("winlaufen.live.http.port", \K[0-9]+' \
    "$repository_root/live-server/src/main/java/de/winlaufen/web/liveserver/config/LiveServerConfig.java")
assert_equals "$code_http_port" "$WINLAUFEN_LIVE_HTTP_PORT" "Live-Server-HTTP-Port stimmt mit dem Code überein"

code_control_bind=$(grep -oP 'DEFAULT_CONTROL_BIND = "\K[^"]+' \
    "$repository_root/bridge/src/main/java/de/winlaufen/web/bridge/config/BridgeConfigStore.java")
assert_equals "$code_control_bind" "$WINLAUFEN_CONTROL_BIND" \
    "Bridge-Control-Bind stimmt mit dem Code überein"

code_http_bind=$(grep -oP 'winlaufen\.live\.http\.bind", "\K[^"]+' \
    "$repository_root/live-server/src/main/java/de/winlaufen/web/liveserver/config/LiveServerConfig.java")
assert_equals "$code_http_bind" "$WINLAUFEN_LIVE_HTTP_BIND" \
    "Live-Server-HTTP-Bind stimmt mit dem Code überein"

code_ws_bind=$(grep -oP 'winlaufen\.live\.websocket\.bind", "\K[^"]+' \
    "$repository_root/live-server/src/main/java/de/winlaufen/web/liveserver/config/LiveServerConfig.java")
assert_equals "$code_ws_bind" "$WINLAUFEN_LIVE_WS_BIND" \
    "Live-Server-WebSocket-Bind stimmt mit dem Code überein"

windows_control_port=$(grep -oP '^\$ControlPort\s*=\s*\K[0-9]+' "$installer_windows")
windows_http_port=$(grep -oP '^\$LiveHttpPort\s*=\s*\K[0-9]+' "$installer_windows")
windows_ws_port=$(grep -oP '^\$LiveWsPort\s*=\s*\K[0-9]+' "$installer_windows")
windows_control_bind=$(grep -oP '^\$ControlBind\s*=\s*'"'"'\K[^'"'"']+' "$installer_windows")
windows_http_bind=$(grep -oP '^\$LiveHttpBind\s*=\s*'"'"'\K[^'"'"']+' "$installer_windows")
windows_ws_bind=$(grep -oP '^\$LiveWsBind\s*=\s*'"'"'\K[^'"'"']+' "$installer_windows")
assert_equals "$windows_control_port" "$WINLAUFEN_CONTROL_PORT" \
    "Windows-Installer übernimmt den Bridge-Control-Port aus dem Manifestvertrag"
assert_equals "$windows_http_port" "$WINLAUFEN_LIVE_HTTP_PORT" \
    "Windows-Installer übernimmt den HTTP-Port aus dem Manifestvertrag"
assert_equals "$windows_ws_port" "$WINLAUFEN_LIVE_WS_PORT" \
    "Windows-Installer übernimmt den WebSocket-Port aus dem Manifestvertrag"
assert_equals "$windows_control_bind" "$WINLAUFEN_CONTROL_BIND" \
    "Windows-Installer übernimmt den Bridge-Control-Bind aus dem Manifestvertrag"
assert_equals "$windows_http_bind" "$WINLAUFEN_LIVE_HTTP_BIND" \
    "Windows-Installer übernimmt den HTTP-Bind aus dem Manifestvertrag"
assert_equals "$windows_ws_bind" "$WINLAUFEN_LIVE_WS_BIND" \
    "Windows-Installer übernimmt den WebSocket-Bind aus dem Manifestvertrag"

code_source_port=$(grep -oP 'WINLAUFEN_PORT = \K[0-9]+' \
    "$repository_root/bridge/src/main/java/de/winlaufen/web/bridge/config/BridgeConfig.java")
assert_equals "$code_source_port" "$WINLAUFEN_SOURCE_PORT" "WinLaufen-Port stimmt mit dem Code überein"

code_ingest=$(grep -oP 'return "\K/bridge/v1/channels/' \
    "$repository_root/live-server/src/main/java/de/winlaufen/web/liveserver/web/LiveWebSocketServer.java")
assert_equals "$code_ingest" "$WINLAUFEN_INGEST_PATH_PREFIX" "Ingest-Pfad stimmt mit dem Code überein"

code_release=$(grep -oP '<maven.compiler.release>\K[0-9]+' "$repository_root/pom.xml")
assert_equals "$code_release" "$WINLAUFEN_JAVA_RELEASE" "Java-Version stimmt mit dem Root-POM überein"

echo
echo "=== Windows-Skriptkodierung ==="
# Windows PowerShell 5.1 liest eine .ps1 ohne BOM in der ANSI-Codepage des
# Systems statt als UTF-8; deutsche Umlaute erscheinen dann als je zwei falsche
# Zeichen (Issue #5). Der Fehler entsteht beim Parsen, nicht bei der Ausgabe,
# und laesst sich deshalb nur an der Datei selbst pruefen. Die echte Darstellung
# einer Windows-PowerShell-5.1-Konsole ist hier nicht testbar; geprueft wird der
# Dateizustand, der sie bestimmt.
while IFS= read -r relative; do
    absolute="$repository_root/$relative"
    if head -c 3 -- "$absolute" | cmp -s - <(printf '\xef\xbb\xbf'); then
        ok "UTF-8-BOM vorhanden: $relative"
    else
        bad "UTF-8-BOM vorhanden: $relative" \
            "Ohne BOM zeigt Windows PowerShell 5.1 Umlaute falsch an."
    fi

    if tail -c +4 -- "$absolute" | iconv -f UTF-8 -t UTF-8 >/dev/null 2>&1; then
        ok "Gueltiges UTF-8 nach dem BOM: $relative"
    else
        bad "Gueltiges UTF-8 nach dem BOM: $relative" \
            "Datei wurde vermutlich in einer Einzelbyte-Codepage gespeichert."
    fi

    # Doppelt kodierte Umlaute (UTF-8 als CP1252 gelesen und erneut als UTF-8
    # gespeichert) bleiben gueltiges UTF-8 und faenden sonst niemand. Sie
    # beginnen ausnahmslos mit U+00C3, das in deutschem Text nicht vorkommt.
    if grep -q 'Ã' -- "$absolute"; then
        bad "Keine doppelt kodierten Umlaute: $relative" \
            "$(grep -n 'Ã' -- "$absolute" | head -3)"
    else
        ok "Keine doppelt kodierten Umlaute: $relative"
    fi
done < <(cd "$repository_root" && git ls-files '*.ps1')

assert_contains "$installer_windows" "gebündelte Java-Runtime" \
    "Umlaute im Windows-Installer sind unversehrt"
assert_contains "$uninstaller_windows" "Bitte PowerShell als Administrator ausführen." \
    "Umlaute im Windows-Uninstaller sind unversehrt"

echo
echo "=== Windows-Setup-EXE: Hülle um den PowerShell-Installer (#13) ==="
setup_windows="$repository_root/installer/windows/WinLaufenWeb-Setup.iss"
assert_file "$setup_windows" "Inno-Setup-Skript vorhanden"
if head -c 3 -- "$setup_windows" | cmp -s - <(printf '\xef\xbb\xbf'); then
    ok "UTF-8-BOM vorhanden: WinLaufenWeb-Setup.iss"
else
    bad "UTF-8-BOM vorhanden: WinLaufenWeb-Setup.iss" "Ohne BOM liest Inno Setup Umlaute falsch."
fi
assert_contains "$setup_windows" '#define AppIdValue "{DAE494E2-DFAE-4630-969B-78AD558E7CDA}"' \
    "Setup-EXE behält die feste Kennung für die Erkennung vorhandener Installationen"
assert_contains "$setup_windows" "PrivilegesRequired=admin" "Setup-EXE verlangt Administratorrechte (UAC)"
assert_contains "$setup_windows" "'\\installer\\windows\\Install-WinLaufenWeb.ps1'" \
    "Setup-EXE ruft den vorhandenen PowerShell-Installer auf"
assert_contains "$setup_windows" "' -Profile ' + ProfileName(SelectedProfile)" \
    "Setup-EXE übergibt die gewählte Rolle"
assert_contains "$setup_windows" "Flags: dontcopy recursesubdirs" \
    "Setup-EXE entpackt die Distribution nur vorübergehend und installiert sie nicht selbst"
assert_absent "$setup_windows" 'DestDir: "{app}\lib' "Setup-EXE kopiert keine Programmdateien selbst"
assert_contains "$setup_windows" "function PrepareToInstall" \
    "Setup-EXE ruft den Installer vor dem Eintrag unter Apps auf"
assert_contains "$setup_windows" "Uninstall-WinLaufenWeb.ps1" "Deinstallation über Apps ruft das vorhandene Skript"
assert_contains "$setup_windows" "Params := Params + ' -Purge'" \
    "Deinstallation entfernt Konfiguration und Daten nur auf Nachfrage"
assert_contains "$setup_windows" "MB_YESNO or MB_DEFBUTTON2" "Rückfragen sind standardmäßig mit Nein vorbelegt"
assert_contains "$setup_windows" "'\"sourceHealth\":\"CONNECTED\"'" \
    "Setup-EXE warnt, wenn WinLaufen gerade Daten liefert"
assert_contains "$setup_windows" "WizardForm.NextButton.Enabled := AccountNoted.Checked" \
    "Setup-EXE zeigt ein neues Konto auf eigener Seite; Weiter erst nach dem Häkchen"
# Die Setup-EXE liest das neue Konto aus dieser Überschrift und der Folgezeile.
assert_contains "$setup_windows" "'Anmeldung an Bridge Control (wird nur jetzt angezeigt'" \
    "Setup-EXE sucht die Kontozeile unter der Überschrift des PowerShell-Installers"
assert_contains "$installer_windows" "Anmeldung an Bridge Control (wird nur jetzt angezeigt, bitte notieren):" \
    "PowerShell-Installer gibt die Überschrift aus, die die Setup-EXE erwartet"
account_line=$(grep -n 'BITTE NOTIEREN: Anmeldung an Bridge Control' "$installer_windows" | head -1 | cut -d: -f1)
last_output_line=$(grep -n 'Write-Host' "$installer_windows" | tail -1 | cut -d: -f1)
if [[ -n "$account_line" && -n "$last_output_line" ]] && ((account_line > last_output_line - 12)); then
    ok "Windows: neues Konto steht als eingerahmter letzter Block der Ausgabe"
else
    bad "Windows: neues Konto steht als eingerahmter letzter Block der Ausgabe" \
        "Block in Zeile ${account_line:-?}, letzte Ausgabe in Zeile ${last_output_line:-?}"
fi

echo
echo "=== Windows: Verwaltungskommando und Startmenü (#13, #56) ==="
command_windows="$repository_root/installer/windows/winlaufen-web.ps1"
assert_file "$command_windows" "Windows-Verwaltungskommando vorhanden"
assert_file "$repository_root/installer/windows/winlaufen-web.cmd" "Aufruf winlaufen-web für cmd und PowerShell vorhanden"
assert_contains "$repository_root/installer/windows/winlaufen-web.cmd" '-File "%~dp0command\winlaufen-web.ps1" %*' \
    "winlaufen-web.cmd reicht alle Argumente an das Skript weiter"
# Das Setup ersetzt winlaufen-web.cmd, während cmd.exe sie für --upgrade ausführt; cmd liest
# danach an der alten Byteposition weiter. Deshalb endet der Aufruf in derselben Zeile, und die
# Datei bleibt kürzer als die ersten drei Zeilen der Fassung bis 0.5.1 (175 Byte).
assert_contains "$repository_root/installer/windows/winlaufen-web.cmd" '%* & call exit /b %%^ERRORLEVEL%%' \
    "winlaufen-web.cmd beendet sich in der Zeile des Aufrufs und gibt dessen Rückgabecode weiter"
cmd_size=$(wc -c < "$repository_root/installer/windows/winlaufen-web.cmd")
[[ "$cmd_size" -lt 175 ]] && ok "winlaufen-web.cmd ist kürzer als 175 Byte ($cmd_size)" \
    || bad "winlaufen-web.cmd ist kürzer als 175 Byte" "$cmd_size Byte"
assert_contains "$command_windows" "'--help', '--version', '--upgrade', '--reset-admin-password'" \
    "Windows-Kommando kennt --help, --version, --upgrade und --reset-admin-password"
assert_contains "$command_windows" "releases/latest" "--upgrade fragt das neueste Release ab"
assert_contains "$command_windows" "Get-FileHash -LiteralPath \$setupPath -Algorithm SHA256" \
    "--upgrade prüft die Setup-EXE gegen SHA256SUMS"
assert_contains "$command_windows" "'/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', \"/REPORT=" \
    "--upgrade im Terminal führt die Setup-EXE ohne Oberfläche aus und zeigt deren Bericht"
assert_absent "$command_windows" "Install-WinLaufenWeb.ps1 -" "Windows-Kommando enthält keine eigene Installationslogik"
assert_contains "$command_windows" "'--reset-admin-password')" "Passwort setzen ruft die Bridge auf"
assert_contains "$setup_windows" 'Source: "{#DistDir}\installer\windows\winlaufen-web.ps1"; DestDir: "{app}\command"' \
    "Setup-EXE installiert das Skript des Kommandos außerhalb des PATH"
# Läge winlaufen-web.ps1 im PATH, nähme die PowerShell es statt winlaufen-web.cmd und
# scheiterte an der Ausführungsrichtlinie von Windows.
assert_absent "$setup_windows" '""{app}\winlaufen-web.ps1""' "Kein Aufruf nutzt das Skript im PATH-Ordner"
assert_contains "$setup_windows" 'Type: files; Name: "{app}\winlaufen-web.ps1"' \
    "Aktualisierung entfernt das Skript früherer Versionen aus dem PATH-Ordner"
# Was ein Update erhält, mit derselben Formulierung wie docs/INSTALLATION.md (#149).
# Live-Ergebnisse speichert Sprecher-Web nicht dauerhaft.
for kept_file in "$setup_windows" "$command_windows" "$installer_windows"; do
  assert_contains "$kept_file" 'Einstellungen, Zugangsdaten und die importierte Startliste bleiben erhalten.' \
      "Update-Hinweis nennt, was erhalten bleibt: ${kept_file##*/}"
  assert_absent "$kept_file" 'Daten bleiben erhalten' \
      "Update-Hinweis verspricht keine Wettkampfdaten: ${kept_file##*/}"
done
assert_contains "$setup_windows" "AddToPath(ExpandConstant('{app}'))" "Setup-EXE nimmt das Kommando in den PATH auf"
assert_contains "$setup_windows" "RemoveFromPath(ExpandConstant('{app}'))" "Deinstallation entfernt den PATH-Eintrag wieder"
assert_contains "$setup_windows" '--upgrade --start-menu' "Startmenü: aktualisieren"
assert_contains "$setup_windows" '--reset-admin-password --start-menu' "Startmenü: Passwort für Bridge Control ändern"
# Weg B (#13): feste Adresse ohne Werte, Name in der Rückfrage des Browsers, nur mit Bridge.
assert_contains "$setup_windows" 'Subkey: "Software\Classes\winlaufen-web-upgrade\shell\open\command"; ValueType: string; ValueName: ""; ValueData: """{sys}\WindowsPowerShell\v1.0\powershell.exe"" -NoProfile -ExecutionPolicy Bypass -File ""{app}\command\winlaufen-web.ps1"" --upgrade --from-browser"; Check: HasBridge' \
    "Setup-EXE registriert winlaufen-web-upgrade: mit festem Befehl"
assert_absent "$setup_windows" '%1' "Die Adresse reicht keinen Wert an das Kommando durch"
assert_contains "$setup_windows" 'ValueName: "FriendlyAppName"; ValueData: "Sprecher-Web"' \
    "Der Browser nennt in seiner Rückfrage Sprecher-Web"
assert_contains "$setup_windows" 'Flags: uninsdeletekey; Check: HasBridge' "Deinstallation entfernt die Adresse"
assert_contains "$setup_windows" 'ValueType: none; Flags: deletekey; Check: not HasBridge' \
    "Rolle ohne Bridge entfernt die Adresse"
assert_contains "$setup_windows" "WinLaufen und die Zeitnahme laufen ungestört weiter; in WinLaufen muss nichts bestätigt werden." \
    "Rückfrage im Wettkampf sagt, was unterbrochen wird und was nicht"
assert_contains "$setup_windows" "Die Ergebnisliste erscheint danach erst wieder mit der nächsten Zeitnahme." \
    "Rückfrage im Wettkampf sagt, dass die Ergebnisliste bis zur nächsten Zeitnahme leer bleibt"
assert_contains "$command_windows" "'--from-browser' { \$FromBrowser = \$true; \$StartMenu = \$true }" \
    "Kommando kennt den Aufruf aus dem Browser"
assert_contains "$command_windows" 'return ($status.update.requestPending -eq $true)' \
    "Kommando fragt ohne Auftrag aus Bridge Control nach"
assert_contains "$command_windows" "-ArgumentList '/SILENT', '/NORESTART', \"/REPORT=" \
    "Aufruf aus dem Browser: Setup mit Fortschritt, Rückfrage im Wettkampf bleibt"
assert_contains "$setup_windows" 'Filename: "http://127.0.0.1:44442/"; Comment:' "Startmenü: Bridge Control öffnen"
assert_contains "$setup_windows" 'Filename: "http://127.0.0.1:44440/"; Comment:' "Startmenü: Ergebnisanzeige öffnen"
assert_contains "$setup_windows" 'Description: "Bridge Control im Browser öffnen"; Flags: postinstall' \
    "Setup-EXE bietet am Ende an, Bridge Control zu öffnen"
assert_contains "$command_windows" 'Noch einmal versuchen? [J/n]' \
    "Passwort ändern aus dem Startmenü bietet nach einem Tippfehler einen neuen Versuch"
assert_contains "$setup_windows" "FileCopy(LogFile, ReportFile, False)" \
    "Setup-EXE gibt den Bericht für winlaufen-web --upgrade weiter"
assert_contains "$setup_windows" "AppName=Sprecher-Web" \
    "Setup-EXE zeigt den Anzeigenamen Sprecher-Web (PRODUCT_SPEC §1)"
assert_contains "$setup_windows" '{autoprograms}\Sprecher-Web\Sprecher-Web – Passwort ändern' \
    "Startmenü-Einträge heißen „Sprecher-Web – …“"
assert_contains "$setup_windows" "WizardForm.RunList.Top := WizardForm.FinishedLabel.Top + WizardForm.FinishedLabel.Height" \
    "Letzte Seite: Häkchen stehen unter dem Hinweistext, nicht darüber"

echo
echo "=== Packaging: keine Entwicklerpfade, keine Build-Artefakte ==="
dev_paths=$(grep -rnE '/home/[a-z]+/|C:\\Users\\|/Users/[a-z]+/' \
    "$repository_root/installer" || true)
[[ -z "$dev_paths" ]] && ok "Keine hardcodierten Entwicklerpfade im Installer" \
    || bad "Keine hardcodierten Entwicklerpfade im Installer" "$dev_paths"

tracked_artifacts=$( (cd "$repository_root" && git ls-files) \
    | grep -E '(^|/)target/|\.class$|\.jar$|\.log$' || true)
[[ -z "$tracked_artifacts" ]] && ok "Keine Build-Artefakte versioniert" \
    || bad "Keine Build-Artefakte versioniert" "$tracked_artifacts"

for expected in installer/linux/install.sh installer/linux/uninstall.sh installer/linux/winlaufen-web \
                installer/linux/own-files.sh \
                installer/windows/Install-WinLaufenWeb.ps1 \
                installer/windows/Uninstall-WinLaufenWeb.ps1 \
                installer/windows/WinLaufenWeb-Setup.iss \
                installer/windows/winlaufen-web.ps1 installer/windows/winlaufen-web.cmd \
                installer/common/build-dist.sh installer/common/build-dist.ps1 \
                installer/common/dist-manifest.env; do
    assert_file "$repository_root/$expected" "Erwartetes Installer-Artefakt: $expected"
done

echo
echo "=== Reproduzierbarer Developer-Build ==="
assert_file "$repository_root/mvnw" "Maven Wrapper für Unix vorhanden"
assert_file "$repository_root/mvnw.cmd" "Maven Wrapper für Windows vorhanden"
assert_file "$repository_root/.mvn/wrapper/maven-wrapper.properties" \
    "Maven-Wrapper-Konfiguration vorhanden"
assert_contains "$repository_root/.mvn/wrapper/maven-wrapper.properties" \
    "apache-maven-3.9.16-bin.zip" "Maven Wrapper pinnt Maven 3.9.16"
assert_contains "$repository_root/pom.xml" "<artifactId>maven-compiler-plugin</artifactId>" \
    "Compiler-Plugin ist explizit konfiguriert"
assert_contains "$repository_root/pom.xml" "<version>3.15.0</version>" \
    "Compiler-Plugin-Version ist explizit gepinnt"
assert_contains "$repository_root/pom.xml" "<release>\${maven.compiler.release}</release>" \
    "Compiler verwendet den zentralen release-25-Vertrag"
assert_contains "$repository_root/installer/common/build-dist.sh" "./mvnw -B -q package" \
    "Linux-Distribution verwendet den Maven Wrapper"
assert_contains "$repository_root/installer/common/build-dist.ps1" "'mvnw.cmd'" \
    "Windows-Distribution verwendet den Maven Wrapper"

echo
echo "=== Dokumentationsvertrag ==="
assert_contains "$repository_root/docs/DEVELOPMENT.md" "./mvnw clean package" \
    "Entwicklerdokumentation dokumentiert den Wrapper-Build"
assert_contains "$repository_root/docs/DEVELOPMENT.md" ".\\mvnw.cmd clean package" \
    "Windows-Developer-Build verwendet den Wrapper"
assert_contains "$repository_root/docs/INSTALLATION.md" \
    "| Bridge | WinLaufen-PC | TCP 4444 |" "Installation dokumentiert TCP 4444 als ausgehendes Ziel"
assert_contains "$repository_root/docs/INSTALLATION.md" \
    "| Viewer | Live Server | TCP 44440 |" "Installation dokumentiert Public HTTP"
assert_contains "$repository_root/docs/INSTALLATION.md" \
    "| Browser | Live Server | TCP 44441 |" "Installation dokumentiert Browser-Live"
assert_contains "$repository_root/docs/INSTALLATION.md" \
    "| Admin | Bridge | TCP 44442 |" "Installation dokumentiert Bridge Control"
assert_contains "$repository_root/docs/INSTALLATION.md" \
    "Der Installer aktiviert weder UFW" "Linux-Firewallverhalten ist dokumentiert"
assert_contains "$repository_root/docs/INSTALLATION.md" \
    "PowerShell mit Administratorrechten" "Windows-Adminanforderung ist dokumentiert"
assert_absent "$repository_root/README.md" \
    "empfohlen für die Installation direkt auf dem WinLaufen-PC" \
    "README beschränkt All-in-One nicht auf den WinLaufen-PC"

echo
echo "=== Versionskonsistenz (ADR-002) ==="
# Die Root-POM ist die einzige Versionsquelle; Badge und Beispiele folgen ihr.
pom_version=$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' "$repository_root/pom.xml" | head -1)
badge_version=${pom_version//-/--}
assert_contains "$repository_root/README.md" \
    "[![Version](https://img.shields.io/badge/version-$badge_version-blue)](pom.xml)" \
    "README-Badge zeigt die POM-Version $pom_version und verlinkt die POM"
assert_equals "$(grep -c 'img.shields.io/badge/version-' "$repository_root/README.md")" "1" \
    "README enthält genau ein statisches Versions-Badge"
assert_contains "$repository_root/README.md" \
    "releases/download/v$pom_version/winlaufen-web-$pom_version-linux-amd64.tar.gz" \
    "README-Download nennt die POM-Version"
assert_contains "$repository_root/README.md" \
    "releases/download/v$pom_version/winlaufen-web-$pom_version-windows-x64-setup.exe" \
    "README-Download des Setup-Assistenten nennt die POM-Version"
assert_contains "$repository_root/docs/RELEASE.md" "Aktuelle Version: \`$pom_version\`." \
    "RELEASE.md nennt die POM-Version"
assert_contains "$repository_root/docs/QUICKSTART_CLOUD.md" "VERSION=$pom_version" \
    "Cloud-Kurzanleitung lädt die POM-Version"

echo
echo "----------------------------------------"
printf 'Installer-Tests: %s bestanden, %s fehlgeschlagen\n' "$passed" "$failed"
((failed == 0)) || exit 1
