#!/usr/bin/env bash
# Linux, as an unprivileged user with sudo. Requires OpenSSH, mosh and Xvfb.
set -euo pipefail
umask 077
fixture=$(mktemp -d "$HOME/.kortty-mosh.XXXXXXXX")
export KORTTY_MOSH_FIXTURE="$fixture"
cleanup() {
    if [[ -f "$fixture/sshd.pid" ]]; then
        sudo kill "$(cat "$fixture/sshd.pid")" || true
    fi
    rm -rf -- "$fixture"
}
trap cleanup EXIT
mkdir "$fixture/home"
ssh-keygen -q -t ed25519 -N '' -f "$fixture/host"
ssh-keygen -q -t rsa -b 3072 -m PEM -N '' -f "$fixture/client"
port=$(python3 -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])')
echo "$port" > "$fixture/port"
echo "restrict,pty,command=\"cd '$fixture/home' && HOME='$fixture/home' LANG=C.UTF-8 bash --norc -i\" $(cat "$fixture/client.pub")" > "$fixture/authorized"
cat > "$fixture/sshd.conf" <<EOF
ListenAddress 127.0.0.1
Port $port
HostKey $fixture/host
AuthorizedKeysFile $fixture/authorized
AllowUsers $(id -un)
UsePAM yes
AuthenticationMethods publickey
PasswordAuthentication no
KbdInteractiveAuthentication no
DisableForwarding yes
PidFile $fixture/sshd.pid
EOF
sudo mkdir -p /run/sshd
sudo /usr/sbin/sshd -f "$fixture/sshd.conf" -E "$fixture/sshd.log"
xvfb-run -a -s '-screen 0 1600x1000x24' ./gradlew moshGuiTest
sudo grep -q 'Accepted publickey' "$fixture/sshd.log"
