#!/system/bin/sh
# TorrServer Control - root-side process manager for Pixel 6a.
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
  
print_status() {
  load_config
  say "ROOT: $(id)"
  say "PORT: $PORT"
  say "SOCKS5: $USE_SOCKS5"
  pids="$(find_pids)"
  if [ -n "$pids" ]; then
    say "STATE: running"
    say "PID: $(echo "$pids" | tr '\\n' ' ')"
  else
    say "STATE: stopped"
  fi
  [ -f "$SERVICE" ] && say "AUTOSTART: enabled" || say "AUTOSTART: disabled"
}
toggle_server() {
  write_config configure "$2" "$3" || return $?
  if [ -n "$(find_pids)" ]; then
    stop_server
  else
    start_server
  fi
  result=$?
  print_status
  return "$result"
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
