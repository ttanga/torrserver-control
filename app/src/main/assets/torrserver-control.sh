#!/system/bin/sh
# TorrServer Control - root-side process manager for Pixel 6a.
BIN="/data/adb/torrserver/TorrServer"
DATA_DIR="/data/adb/torrserver/data"
BIND_IP="192.168.1.50"
PROXY_URL="socks5://127.0.0.1:10808"
PROXY_MODE="tracker"
BASE="/data/adb/torrserver-control"
CONFIG="$BASE/config"
LOG="$BASE/torrserver.log"
SERVICE="/data/adb/service.d/torrserver-control-service.sh"

say() { echo "$*"; }
valid_port() {
  case "$1" in ''|*[!0-9]*) return 1 ;; esac
  [ "$1" -ge 1 ] 2>/dev/null && [ "$1" -le 65535 ] 2>/dev/null
}
load_config() {
  PORT="8090"
  USE_SOCKS5="0"
  if [ -f "$CONFIG" ]; then
    . "$CONFIG"
  fi
  valid_port "$PORT" || PORT="8090"
  case "$USE_SOCKS5" in 1) ;; *) USE_SOCKS5="0" ;; esac
}
find_pids() {
  for f in /proc/[0-9]*/cmdline; do
    [ -r "$f" ] || continue
    first="$(tr '\000' '\n' < "$f" 2>/dev/null | sed -n '1p')"
    [ "$first" = "$BIN" ] && echo "${f#/proc/}" | sed 's,/cmdline,,'
  done
}
is_running() {
  [ -n "$(find_pids)" ]
}
write_config() {
  valid_port "$2" || { say "ERROR: порт должен быть числом от 1 до 65535"; return 2; }
  case "$3" in 0|1) ;; *) say "ERROR: неверное значение SOCKS5"; return 2 ;; esac
  mkdir -p "$BASE" || return 1
  umask 077
  printf 'PORT=%s\nUSE_SOCKS5=%s\n' "$2" "$3" > "$CONFIG.tmp" || return 1
  chmod 600 "$CONFIG.tmp"
  mv "$CONFIG.tmp" "$CONFIG"
  say "Настройки сохранены: порт=$2, SOCKS5=$3"
}
start_server() {
  load_config
  [ -x "$BIN" ] || { say "ERROR: бинарник не найден или не исполняемый: $BIN"; return 1; }
  [ -d "$DATA_DIR" ] || { say "ERROR: каталог данных не найден: $DATA_DIR"; return 1; }
  existing="$(find_pids)"
  if [ -n "$existing" ]; then
    say "TorrServer уже запущен. PID: $(echo "$existing" | tr '\n' ' ')"
    return 0
  fi
  mkdir -p "$BASE"
  if [ "$USE_SOCKS5" = "1" ]; then
    nohup "$BIN" --ip "$BIND_IP" --port "$PORT" --path "$DATA_DIR" --proxyurl "$PROXY_URL" --proxymode "$PROXY_MODE" >> "$LOG" 2>&1 </dev/null &
  else
    nohup "$BIN" --ip "$BIND_IP" --port "$PORT" --path "$DATA_DIR" >> "$LOG" 2>&1 </dev/null &
  fi
  sleep 2
  pids="$(find_pids)"
  if [ -n "$pids" ]; then
    say "TorrServer запущен. PID: $(echo "$pids" | tr '\n' ' '), порт=$PORT, SOCKS5=$USE_SOCKS5"
    return 0
  fi
  say "ERROR: процесс не появился. Последние строки журнала:"
  tail -n 30 "$LOG" 2>/dev/null
  return 1
}
stop_server() {
  pids="$(find_pids)"
  [ -n "$pids" ] || { say "TorrServer уже остановлен."; return 0; }
  for pid in $pids; do
    kill -TERM "$pid" 2>/dev/null || true
  done
  n=0
  while [ "$n" -lt 10 ]; do
    remaining="$(find_pids)"
    [ -z "$remaining" ] && { say "TorrServer остановлен штатно."; return 0; }
    sleep 1
    n=$((n + 1))
  done
  remaining="$(find_pids)"
  for pid in $remaining; do kill -KILL "$pid" 2>/dev/null || true; done
  sleep 1
  remaining="$(find_pids)"
  if [ -z "$remaining" ]; then
    say "TorrServer остановлен принудительно (SIGKILL после тайм-аута SIGTERM)."
    return 0
  fi
  say "ERROR: не удалось остановить PID: $(echo "$remaining" | tr '\n' ' ')"
  return 1
}
install_autostart() {
  mkdir -p /data/adb/service.d "$BASE" || return 1
  cat > "$SERVICE.tmp" <<'BOOT'
#!/system/bin/sh
(
CONTROL="/data/adb/torrserver-control/control.sh"
CONFIG="/data/adb/torrserver-control/config"
LOG="/data/adb/torrserver-control/boot.log"
BIND_IP="192.168.1.50"
i=0
while [ "$i" -lt 120 ]; do
  if /system/bin/ip addr show wlan0 2>/dev/null | /system/bin/grep -q "inet $BIND_IP/"; then
    use_proxy=0
    [ -f "$CONFIG" ] && . "$CONFIG"
    if [ "$USE_SOCKS5" = "1" ]; then
      proxy_ready=0
      /system/bin/awk '$2 ~ /:2A38$/ && $4 == "0A" { found=1 } END { exit !found }' /proc/net/tcp 2>/dev/null && proxy_ready=1
      [ "$proxy_ready" = "1" ] || { sleep 2; i=$((i + 1)); continue; }
    fi
    "$CONTROL" start >> "$LOG" 2>&1
    exit
  fi
  sleep 2
  i=$((i + 1))
done
echo "Timed out waiting for $BIND_IP (and SOCKS5 listener if enabled)" >> "$LOG"
) &
BOOT
  chmod 700 "$SERVICE.tmp" || return 1
  mv "$SERVICE.tmp" "$SERVICE" || return 1
  say "Автозапуск Magisk установлен: $SERVICE"
}
disable_autostart() {
  if [ -f "$SERVICE" ]; then
    rm -f "$SERVICE" || return 1
    say "Автозапуск TorrServer отключён."
  else
    say "Файл автозапуска уже отсутствует."
  fi
}
case "$1" in
  configure) write_config "$@" ;;
  status)
    load_config
    say "ROOT: $(id)"
    say "PORT: $PORT"
    say "SOCKS5: $USE_SOCKS5"
    pids="$(find_pids)"
    if [ -n "$pids" ]; then say "STATE: running"; say "PID: $(echo "$pids" | tr '\n' ' ')"; else say "STATE: stopped"; fi
    [ -f "$SERVICE" ] && say "AUTOSTART: enabled" || say "AUTOSTART: disabled"
    ;;
  start) start_server ;;
  stop) stop_server ;;
  restart) stop_server && start_server ;;
  install-autostart) install_autostart ;;
  disable-autostart) disable_autostart ;;
  *) say "Usage: $0 {configure PORT 0|1|status|start|stop|restart|install-autostart|disable-autostart}"; exit 2 ;;
esac
