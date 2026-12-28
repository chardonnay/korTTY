#!/usr/bin/env bash
# Linux, as an unprivileged user with sudo. Requires OpenSSH, mosh and Xvfb.
set -euo pipefail
umask 077
fixture=$(mktemp -d "$HOME/.kortty-mosh.XXXXXXXX")
export KORTTY_GUI_FIXTURE="$fixture"
cleanup() {
    local result=$?
    set +e
    if [[ -f "$fixture/sshd.pid" ]]; then
        sudo kill "$(sudo cat "$fixture/sshd.pid")"
    fi
    if (( result != 0 )); then
        mkdir -p build/mosh-diagnostics
        if [[ -f "$fixture/MoshGuiTest.png" ]]; then
            cp "$fixture/MoshGuiTest.png" build/mosh-diagnostics/
        fi
        # Retain event names only, never raw credentials or session keys.
        sudo grep -Eo 'Accepted publickey|Failed publickey|Authentication refused|Starting session|Close session|Connection closed' \
            "$fixture/sshd.log" | tee build/mosh-diagnostics/ssh-events.txt
        grep -Eo 'Waiting for [[:alpha:] ]+|Authentication failed|session started|Connection refused|[[:alnum:]]+Exception' \
            build/test-results/moshGuiTest/*.xml | tail -30 | tee build/mosh-diagnostics/client-events.txt
    fi
    rm -rf -- "$fixture"
}
trap cleanup EXIT
mkdir "$fixture/home"
ssh-keygen -q -t ed25519 -N '' -f "$fixture/host"
ssh-keygen -lf "$fixture/host.pub" | awk '{print $2}' > "$fixture/fingerprint"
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
