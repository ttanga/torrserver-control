#!/system/bin/sh
# TorrServer Control - Magisk root-side process manager.
BIN="/data/adb/torrserver/TorrServer"
DATA_DIR="/data/adb/torrserver/data"
BIND_IP="0.0.0.0"
PROXY_URL="socks5://127.0.0.1:10808"
PROXY_MODE="tracker"
BASE="/data/adb/torrserver-control"
CONFIG="$BASE/config"
LOG="$BASE/torrserver.log"
SERVICE="/data/adb/service.d/torrserver-control-service.sh"

say() { echo "$*"; }

valid_port() {
  case "$1" in
    ''|*[!0-9]*) return 1 ;;
  esac
  [ "$1" -ge 1 ] 2>/dev/null && [ "$1" -le 65535 ] 2>/dev/null
}

load_config() {
  PORT=8090
  USE_SOCKS5=0
  if [ -f "$CONFIG" ]; then
    while IFS='=' read -r key value; do
      case "$key" in
        PORT) valid_port "$value" && PORT="$value" ;;
        USE_SOCKS5) case "$value" in 0|1) USE_SOCKS5="$value" ;; esac ;;
      esac
    done < "$CONFIG"
  fi
}

write_config() {
  action="$1"
  new_port="$2"
  new_socks="$3"
  [ "$action" = "configure" ] || { say "ERROR: invalid configuration action"; return 2; }
  valid_port "$new_port" || { say "ERROR: invalid port"; return 2; }
  case "$new_socks" in 0|1) ;; *) say "ERROR: SOCKS5 must be 0 or 1"; return 2 ;; esac
  mkdir -p "$BASE" || return 1
  tmp="$CONFIG.tmp.$$"
  {
    echo "PORT=$new_port"
    echo "USE_SOCKS5=$new_socks"
  } > "$tmp" || { rm -f "$tmp"; return 1; }
  chmod 600 "$tmp" || { rm -f "$tmp"; return 1; }
  mv -f "$tmp" "$CONFIG" || { rm -f "$tmp"; return 1; }
}

find_pids() {
  for proc in /proc/[0-9]*; do
    [ -r "$proc/cmdline" ] || continue
    first_arg="$(tr '\000' '\n' < "$proc/cmdline" 2>/dev/null | sed -n '1p')"
    [ "$first_arg" = "$BIN" ] && echo "${proc##*/}"
  done
}

start_server() {
  load_config
  [ -x "$BIN" ] || { say "ERROR: TorrServer binary not found or not executable: $BIN"; return 1; }
  [ -d "$DATA_DIR" ] || { say "ERROR: data directory not found: $DATA_DIR"; return 1; }
  existing="$(find_pids)"
  if [ -n "$existing" ]; then
    say "TorrServer already running (PID: $(echo "$existing" | tr '\n' ' '))"
    return 0
  fi
  set -- "$BIN" --ip "$BIND_IP" --port "$PORT" --path "$DATA_DIR"
  if [ "$USE_SOCKS5" = "1" ]; then
    set -- "$@" --proxyurl "$PROXY_URL" --proxymode "$PROXY_MODE"
  fi
  mkdir -p "$BASE" || return 1
  nohup "$@" >> "$LOG" 2>&1 </dev/null &
  attempt=0
  while [ "$attempt" -lt 10 ]; do
    sleep 0.2
    current="$(find_pids)"
    if [ -n "$current" ]; then
      say "TorrServer started (PID: $(echo "$current" | tr '\n' ' '))"
      return 0
    fi
    attempt=$((attempt + 1))
  done
  say "ERROR: TorrServer process did not appear. Check $LOG"
  return 1
}

stop_server() {
  pids="$(find_pids)"
  [ -n "$pids" ] || { say "TorrServer is already stopped"; return 0; }
  for pid in $pids; do kill -TERM "$pid" 2>/dev/null; done
  attempt=0
  while [ "$attempt" -lt 50 ]; do
    remaining="$(find_pids)"
    [ -z "$remaining" ] && { say "TorrServer stopped"; return 0; }
    sleep 0.2
    attempt=$((attempt + 1))
  done
  remaining="$(find_pids)"
  for pid in $remaining; do kill -KILL "$pid" 2>/dev/null; done
  sleep 0.2
  [ -z "$(find_pids)" ] && { say "TorrServer stopped (forced)"; return 0; }
  say "ERROR: TorrServer could not be stopped"
  return 1
}

print_status() {
  load_config
  say "ROOT: $(id)"
  say "PORT: $PORT"
  say "SOCKS5: $USE_SOCKS5"
  pids="$(find_pids)"
  if [ -n "$pids" ]; then
    say "STATE: running"
    say "PID: $(echo "$pids" | tr '\n' ' ')"
  else
    say "STATE: stopped"
  fi
  [ -f "$SERVICE" ] && say "AUTOSTART: enabled" || say "AUTOSTART: disabled"
}

toggle_server() {
  write_config configure "$2" "$3" || return $?
  if [ -n "$(find_pids)" ]; then
    stop_server
    result=$?
  else
    start_server
    result=$?
  fi
  print_status
  return "$result"
}

install_autostart() {
  mkdir -p /data/adb/service.d "$BASE" || return 1
  tmp="$SERVICE.tmp.$$"
  cat > "$tmp" <<'BOOT'
#!/system/bin/sh
CONTROL="/data/adb/torrserver-control/control.sh"
LOG="/data/adb/torrserver-control/boot.log"
"$CONTROL" start >> "$LOG" 2>&1
BOOT
  chmod 700 "$tmp" || { rm -f "$tmp"; return 1; }
  mv -f "$tmp" "$SERVICE" || { rm -f "$tmp"; return 1; }
  say "Magisk autostart installed: $SERVICE"
}

disable_autostart() {
  [ ! -f "$SERVICE" ] || rm -f "$SERVICE" || return 1
  rm -f "$SERVICE.tmp" 2>/dev/null
  say "Magisk autostart disabled"
}

case "$1" in
  configure) write_config "$@" ;;
  status) print_status ;;
  toggle) toggle_server "$@" ;;
  start) start_server ;;
  stop) stop_server ;;
  restart) stop_server && start_server ;;
  install-autostart) install_autostart && print_status ;;
  disable-autostart) disable_autostart && print_status ;;
  *) say "Usage: $0 {configure PORT 0|1|status|toggle PORT 0|1|start|stop|restart|install-autostart|disable-autostart}"; exit 2 ;;
esac
