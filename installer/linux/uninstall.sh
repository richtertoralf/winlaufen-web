#!/usr/bin/env bash
# Deinstalliert WinLaufen Web unter Linux.
#
#   sudo ./uninstall.sh                 Dienste und Programmdateien entfernen
#   sudo ./uninstall.sh --purge         zusätzlich Konfiguration und Zustand entfernen
#
# Ohne --purge bleiben /etc/winlaufen-web und /var/lib/winlaufen-web erhalten,
# damit eine gepflegte WinLaufen-Adresse und Target-Liste eine Neuinstallation
# überleben.
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)
# shellcheck source=../common/dist-manifest.env
source "$script_dir/../common/dist-manifest.env"

PURGE=0
STAGING_ROOT=""
USE_SYSTEMD=1

while (($#)); do
    case "$1" in
        --purge) PURGE=1; shift ;;
        --staging-root)
            [[ $# -ge 2 && -n "$2" ]] || { echo "Option --staging-root braucht einen Wert." >&2; exit 2; }
            STAGING_ROOT=$2; shift 2 ;;
        --no-systemd) USE_SYSTEMD=0; shift ;;
        -h|--help) sed -n '2,12p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; exit 0 ;;
        *) echo "Unbekannte Option: $1" >&2; exit 2 ;;
    esac
done

INSTALL_PREFIX="/opt/winlaufen-web"
CONFIG_DIR="/etc/winlaufen-web"
STATE_DIR="/var/lib/winlaufen-web"
SERVICE_USER="winlaufen"
SYSTEMD_DIR="/etc/systemd/system"
CLI_LINK="/usr/local/bin/winlaufen-web"
UNITS=("winlaufen-bridge.service" "winlaufen-live-server.service")

staged() { printf '%s' "${STAGING_ROOT}$1"; }

# shellcheck source=own-files.sh
source "$script_dir/own-files.sh"

[[ -n "$STAGING_ROOT" || $EUID -eq 0 ]] || { echo "FEHLER: Bitte mit sudo ausführen." >&2; exit 1; }

echo "== Dienste stoppen und entfernen =="
# Instanzen zuerst (#15); ihre Vorlage fällt mit den übrigen Units.
mapfile -t instances < <(instance_names)
for name in "${instances[@]}"; do
    if [[ -z "$STAGING_ROOT" ]] && ((USE_SYSTEMD)); then
        systemctl disable --now "$(instance_unit "$name")" >/dev/null 2>&1 || true
    fi
    echo "  beendet: $(instance_unit "$name")"
done
for unit in "${UNITS[@]}" "$INSTANCE_TEMPLATE"; do
    if [[ -z "$STAGING_ROOT" ]] && ((USE_SYSTEMD)); then
        systemctl disable --now "$unit" >/dev/null 2>&1 || true
    fi
    if [[ -f "$(staged "$SYSTEMD_DIR/$unit")" ]]; then
        rm -f -- "$(staged "$SYSTEMD_DIR/$unit")"
        echo "  entfernt: $unit"
    fi
done
if [[ -z "$STAGING_ROOT" ]] && ((USE_SYSTEMD)); then
    systemctl daemon-reload
fi

echo "== Programmdateien entfernen =="
rm -rf -- "$(staged "$INSTALL_PREFIX")"
echo "  entfernt: $INSTALL_PREFIX"
# Nur den eigenen Symlink entfernen, nie eine fremde Datei gleichen Namens.
if [[ -L "$(staged "$CLI_LINK")" ]]; then
    rm -f -- "$(staged "$CLI_LINK")"
    echo "  entfernt: $CLI_LINK"
fi

if ((PURGE)); then
    echo "== Konfiguration und Zustand entfernen (--purge) =="
    for name in "${instances[@]}"; do
        purge_dir "$CONFIG_DIR/instances/$name" "${OWN_CONFIG_FILES[@]}"
        purge_dir "$STATE_DIR/instances/$name" "${OWN_STATE_FILES[@]}"
    done
    purge_dir "$CONFIG_DIR/instances"
    purge_dir "$STATE_DIR/instances"
    purge_dir "$CONFIG_DIR" "${OWN_CONFIG_FILES[@]}"
    purge_dir "$STATE_DIR/recordings" "${OWN_RECORDING_FILES[@]}"
    purge_dir "$STATE_DIR" "${OWN_STATE_FILES[@]}"
    if [[ -z "$STAGING_ROOT" ]] && getent passwd "$SERVICE_USER" >/dev/null 2>&1; then
        userdel "$SERVICE_USER" >/dev/null 2>&1 || true
        echo "  entfernt: Dienstkonto $SERVICE_USER"
    fi
else
    echo
    echo "Konfiguration und Zustand wurden bewusst nicht entfernt:"
    echo "  $CONFIG_DIR"
    echo "  $STATE_DIR"
    echo "Zum vollständigen Entfernen im entpackten Releasepaket:"
    echo "  sudo ./installer/linux/uninstall.sh --purge"
fi

echo
echo "Deinstallation abgeschlossen."
