#!/usr/bin/env bash
# 플래너 전용 서버(Ubuntu 24.04, Lightsail 1GB)의 기본 세팅. 여러 번 실행해도 된다 (이미 된 것은 그대로 둔다).
#
# 쓰는 법 (서버의 /home/ubuntu/smart-planner 에서, ubuntu 사용자로. docs/deploy.md 1단계):
#   bash setup-server.sh
# 끝에 "다시 켜야 합니다"가 나오면 sudo reboot 한다.
#
# 하는 일
#   1. 스왑 2GB (메모리 1GB 서버. 앱 512MB + DB 384MB 상한이라 넘칠 때 받아 줄 곳)
#   2. 업데이트 전부(커널 포함)와 도커·nginx·certbot 설치, nginx 버전 숨기기
#   3. 이 서버에 필요 없는 상주 프로그램 끄기 (메모리를 50MB 남짓 돌려받는다)
#   4. 보안 업데이트를 새벽에 깔고, 다시 켜야 하면 05:00(한국)에 스스로 다시 켜기
#   5. ssh 조이기 (root 로그인 끔, ubuntu 만, X11 끔, 인증 시도 3번)
#   6. 컨테이너가 서버의 메타데이터 주소(169.254.169.254)에 닿지 못하게 막기 (systemd/planner-block-imds.service)
#   7. 자동 배포·매일 백업 단위 파일을 놓기만 한다 (켜는 것은 docs/deploy.md 8단계, DB 와 앱이 생긴 뒤)
#
# 서버 시계는 UTC 다. 아래 시각은 UTC 로 적고 한국 시간을 옆에 적었다.
set -euo pipefail
export DEBIAN_FRONTEND=noninteractive NEEDRESTART_MODE=a
cd "$(dirname "$0")"

echo "[1/7] 스왑 2GB"
if ! swapon --show | grep -q '^/swapfile '; then
  if [ ! -f /swapfile ]; then
    sudo fallocate -l 2G /swapfile
    sudo chmod 600 /swapfile
    sudo mkswap /swapfile > /dev/null
  fi
  sudo swapon /swapfile
fi
grep -q '^/swapfile ' /etc/fstab || echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab > /dev/null
echo 'vm.swappiness=10' | sudo tee /etc/sysctl.d/99-swappiness.conf > /dev/null
sudo sysctl -q -p /etc/sysctl.d/99-swappiness.conf

echo "[2/7] 업데이트와 설치 (몇 분 걸린다)"
sudo -E apt-get update -q
sudo -E apt-get -y -q -o Dpkg::Options::=--force-confold -o Dpkg::Options::=--force-confdef full-upgrade
sudo -E apt-get -y -q -o Dpkg::Options::=--force-confold install docker.io docker-compose-v2 nginx certbot python3-certbot-nginx
sudo -E apt-get -y -q autoremove --purge
sudo systemctl enable --now docker nginx > /dev/null 2>&1
# nginx 가 오류 화면과 머리글에 자기 버전을 내보이지 않게 한다
sudo sed -i -E 's/^(\s*)# ?server_tokens off;/\1server_tokens off;/' /etc/nginx/nginx.conf
sudo nginx -t > /dev/null 2>&1 && sudo systemctl reload nginx

echo "[3/7] 필요 없는 상주 프로그램 끄기"
# multipathd = 여러 경로 디스크용, ModemManager = 모뎀용, udisks2 = 꽂는 디스크용, fwupd-refresh = 펌웨어 확인용.
# 클라우드 서버에는 쓸 데가 없다. 되살리려면 sudo systemctl enable --now <이름>
for unit in multipathd.socket multipathd.service ModemManager.service udisks2.service fwupd-refresh.timer; do
  sudo systemctl disable --now "$unit" > /dev/null 2>&1 || true
done
# AWS 관리 도구(SSM). Lightsail 의 브라우저 ssh 는 이것을 쓰지 않는다 (인증서 방식, /etc/ssh/lightsail_instance_ca.pub)
if snap list amazon-ssm-agent > /dev/null 2>&1; then
  sudo snap stop --disable amazon-ssm-agent > /dev/null 2>&1 || true
fi

echo "[4/7] 보안 업데이트: 새벽에 깔고, 필요하면 05:00 KST 에 다시 켜기"
sudo tee /etc/apt/apt.conf.d/52planner-auto-reboot > /dev/null <<'EOF'
// deploy/setup-server.sh 가 놓는다.
// 보안 업데이트가 다시 켜기를 요구하면 20:00 UTC (= 05:00 KST) 에 스스로 다시 켠다.
// 다시 켜도 도커(컨테이너 둘)와 nginx 는 스스로 다시 올라온다 (docs/deploy.md "다시 켠 뒤 확인").
Unattended-Upgrade::Automatic-Reboot "true";
Unattended-Upgrade::Automatic-Reboot-Time "20:00";
EOF
sudo mkdir -p /etc/systemd/system/apt-daily-upgrade.timer.d
sudo tee /etc/systemd/system/apt-daily-upgrade.timer.d/override.conf > /dev/null <<'EOF'
# deploy/setup-server.sh 가 놓는다. 업데이트 설치를 낮(15~16시 KST)이 아니라 19:00~19:20 UTC (= 04:00~04:20 KST) 에 한다
[Timer]
OnCalendar=
OnCalendar=*-*-* 19:00 UTC
RandomizedDelaySec=20m
EOF
sudo systemctl daemon-reload
sudo systemctl restart apt-daily-upgrade.timer

echo "[5/7] ssh 조이기"
sudo tee /etc/ssh/sshd_config.d/10-planner-hardening.conf > /dev/null <<'EOF'
# deploy/setup-server.sh 가 놓는다. 60-cloudimg-settings.conf 보다 먼저 읽혀서 이 값이 이긴다.
# 비밀번호 로그인은 이미 꺼져 있다 (60-cloudimg-settings.conf). Lightsail 브라우저 ssh 는 ubuntu 로 들어오므로 그대로 된다
PermitRootLogin no
X11Forwarding no
AllowUsers ubuntu
MaxAuthTries 3
EOF
sudo sshd -t
sudo systemctl reload ssh.service 2> /dev/null || true

echo "[6/7] 컨테이너 → 메타데이터 주소 막기"
sudo install -m 644 systemd/planner-block-imds.service /etc/systemd/system/planner-block-imds.service
sudo systemctl daemon-reload
sudo systemctl enable planner-block-imds.service > /dev/null 2>&1
sudo systemctl restart planner-block-imds.service

echo "[7/7] 자동 배포·매일 백업 단위 파일 놓기 (켜지는 않는다)"
for f in planner-autodeploy.service planner-autodeploy.timer planner-backup.service planner-backup.timer; do
  sudo install -m 644 "systemd/$f" "/etc/systemd/system/$f"
done
sudo systemctl daemon-reload
sudo install -d -o ubuntu -g ubuntu -m 755 /var/www/planner-status

echo "--- 결과"
sudo docker --version
sudo docker compose version
nginx -v 2>&1
certbot --version
free -m | sed -n 1,3p
if [ -f /var/run/reboot-required ]; then
  echo "다시 켜야 합니다: sudo reboot"
else
  echo "다시 켤 필요 없음"
fi
echo "SETUP-DONE"
