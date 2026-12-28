#!/usr/bin/env bash
# Linux with Docker, ssh-keygen, Xvfb and xauth. No host accounts are modified.
set -euo pipefail
umask 077
case ${1:-ssh} in
    ssh|sftp) protocol=${1:-ssh} ;;
    *) echo "Expected ssh or sftp" >&2; exit 2 ;;
esac
task="${protocol}GuiTest"
diagnostics="build/$protocol-diagnostics"
fixture=$(mktemp -d)
export KORTTY_GUI_FIXTURE="$fixture"
container=
cleanup() {
    local result=$?
    set +e
    if (( result != 0 )); then
        mkdir -p "$diagnostics"
        for image in "$fixture"/*.png; do
            if [[ -f "$image" ]]; then cp "$image" "$diagnostics"/; fi
        done
        # Keep only test steps and authentication events, never raw credentials.
        grep -hEo 'Waiting for [[:alpha:] ]+|Authentication failed|Connection refused|[[:alnum:]]+Exception' \
            build/test-results/"$task"/*.xml | tee "$diagnostics"/client-events.txt
        if [[ -n "$container" ]]; then
            docker exec "$container" grep -Eo '(Accepted|Failed) (password|publickey) for test(password|key)|Connection closed' \
                /tmp/sshd.log | tee "$diagnostics"/server-events.txt
        fi
    fi
    if [[ -n "$container" ]]; then docker rm -f "$container" >/dev/null; fi
    rm -rf -- "$fixture"
}
trap cleanup EXIT

container=$(docker run -d --rm -p 127.0.0.1::22 ubuntu:24.04 sleep infinity)
echo "$container" > "$fixture/container"
docker port "$container" 22/tcp | cut -d: -f2 > "$fixture/port"
docker exec -i "$container" bash -eu <<'SETUP'
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -y --no-install-recommends openssh-server procps
mkdir -p /run/sshd
useradd -m -s /bin/bash testpassword
useradd -m -s /bin/bash testkey
install -d -m 700 -o testkey /home/testkey/.ssh
cat >/tmp/sshd.conf <<'CONFIG'
HostKey /etc/ssh/ssh_host_ed25519_key
AllowUsers testpassword testkey
UsePAM yes
KbdInteractiveAuthentication no
DisableForwarding yes
Subsystem sftp internal-sftp
Match User testpassword
    AuthenticationMethods password
    PubkeyAuthentication no
Match User testkey
    AuthenticationMethods publickey
    PasswordAuthentication no
CONFIG
SETUP
openssl rand -hex 24 | tr -d '\n' > "$fixture/password"
printf 'testpassword:%s\n' "$(cat "$fixture/password")" | docker exec -i "$container" chpasswd
ssh-keygen -q -t rsa -b 3072 -m PEM -N '' -f "$fixture/client"
docker cp "$fixture/client.pub" "$container:/home/testkey/.ssh/authorized_keys"
docker exec "$container" chown testkey /home/testkey/.ssh/authorized_keys
docker exec "$container" ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub | awk '{print $2}' > "$fixture/fingerprint"
docker exec "$container" /usr/sbin/sshd -f /tmp/sshd.conf -E /tmp/sshd.log

xvfb-run -a -s '-screen 0 1600x1000x24' ./gradlew "$task"
# Both the initial login and reconnect must use the requested authentication method.
for event in 'Accepted password for testpassword' 'Accepted publickey for testkey'; do
    count=$(docker exec "$container" grep -cF "$event" /tmp/sshd.log)
    [[ "$count" -ge 2 ]]
done
