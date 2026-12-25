#!/bin/bash
# Uses the finished Linux app the way a host would, with the real server and
# the real systemd. Only for a throwaway PC: it changes this account's setup.
# Usage: test.sh Neoplex-Server-Linux.tar.gz   (with NEOPLEX_SERVER_PACK_URL)
set -euo pipefail
tar xzf "$1" -C "$HOME"
mkdir -p out ~/.config/environment.d
app=$HOME/neoplex-server
log="$HOME/.config/Neoplex Server/launcher.log"
export XDG_RUNTIME_DIR=/run/user/$(id -u)
echo "NEOPLEX_SERVER_PACK_URL=$NEOPLEX_SERVER_PACK_URL" > ~/.config/environment.d/neoplex-test.conf
finish() { cp "$log" "$HOME/Neoplex Server/logs/latest.log" out/ 2>/dev/null || true; }
trap finish EXIT
fail() { echo "FAILED: $*"; tail -40 "$log"; journalctl --user -u neoplex-server --no-pager | tail -30 || true; exit 1; }
count() { grep -c "server: running" "$log" || true; }
# running N: the server has come up N times and answers.
running() {
  for _ in $(seq 150); do
    if [ "$(count)" -ge "$1" ] && (exec 3<>/dev/tcp/127.0.0.1/25565) 2>/dev/null; then echo "running ($1)"; return; fi
    sleep 2
  done
  fail "the server isn't running"
}
unset DISPLAY

echo "== the first time, in a terminal"
sudo loginctl enable-linger "$USER"
for _ in $(seq 20); do [ -S "$XDG_RUNTIME_DIR/bus" ] && break; sleep 1; done
(printf '\nyes\ny\n'; sleep 420) | timeout -s INT 400 "$app" > out/terminal.txt 2>&1 &
running 1
pkill -INT -f "^$app\$" || true
sleep 3
systemctl --user is-active neoplex-server || fail "closing the terminal stopped the server"

systemd-inhibit --list --no-pager || true # for information

echo "== opening it again shows the same server"
(sleep 3; echo "say hello"; sleep 90) | timeout -s INT 60 "$app" > out/again.txt 2>&1 &
for _ in $(seq 55); do grep -q "hello" out/again.txt && break; sleep 1; done
date; pkill -INT -f "^$app\$" || true
grep -q "already running" out/again.txt || fail "didn't follow the server"
grep "hello" out/again.txt || fail "the command didn't arrive"

echo "== more time to save when the PC shuts down"
grep -q "sudo ~/neoplex-server --setup" out/terminal.txt || fail "didn't say that the PC gives it too little time"
"$app" --setup && fail "the setup worked without sudo"
sudo "$app" --setup || fail "the setup didn't work"
systemctl show "user@$(id -u)" -p TimeoutStopUSec -p DropInPaths
[ "$(systemctl show "user@$(id -u)" -p TimeoutStopUSec --value)" = "3min 20s" ] || fail "the PC still doesn't wait"
[ -z "$(find "$HOME/.config" "$HOME/Neoplex Server" -user root 2>/dev/null | head -1)" ] || fail "the setup left files of root"

echo "== turning the PC off and on"
sudo systemctl stop "user@$(id -u)"
grep -q "server: exited: <nil>" "$log" || fail "the server didn't stop properly"
sudo systemctl start "user@$(id -u)"
running 2
(sleep 25) | timeout -s INT 15 "$app" > out/later.txt 2>&1 || true
grep -q "already running" out/later.txt || fail "didn't follow it again"
grep -q -- "--setup" out/later.txt && fail "still asks for the setup"

echo "== after a crash"
pkill -9 -f "Neoplex Server/java/bin/java" || fail "no Java to end"
running 3

echo "== with a window"
export DISPLAY=:99
Xvfb :99 -screen 0 1000x660x24 & sleep 2
"$app" > out/window.txt 2>&1 & window=$!
sleep 12
import -window root out/window.png
kill -0 $window || fail "the window closed by itself: $(cat out/window.txt)"
grep -q "continues in the terminal" out/window.txt && fail "no window: $(cat out/window.txt)"
kill $window
sleep 2
systemctl --user is-active neoplex-server || fail "closing the window stopped the server"

echo "== stop"
(sleep 2; echo stop; sleep 60) | timeout 90 env -u DISPLAY "$app" > out/stop.txt 2>&1 || true
grep -q "The server is off" out/stop.txt || fail "stop didn't stop it"
sleep 25
systemctl --user is-active neoplex-server && fail "it came back after stop"
echo "all good"
