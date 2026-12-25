# 펜타스크 배포 순서서 (pentask.duckdns.org)

스마트 플래너는 **플래너 전용 서버** 한 대에서 돕니다(AWS Lightsail 인스턴스 `planner-prod`). 2026-12-11 에 VocaMaster 서버에서 옮겼고, 지금은 VocaMaster 와 아무것도 같이 쓰지 않습니다. 평소의 배포는 자동입니다. `main` 에 올리면 깃허브가 테스트하고 jar 를 만들고, 서버가 스스로 받아 갑니다(아래 "자동 배포").

이 문서에는 자동 배포가 도는 방식, 서버를 처음부터 다시 세우는 순서, 문제가 생겼을 때 치는 명령을 모았습니다. 명령은 그대로 복사해서 씁니다. 왜 이렇게 했는지는 [팀원용 설명 07번](explain/07-deploy.md)에 있습니다.

공유할 기본 주소는 [pentask.duckdns.org](https://pentask.duckdns.org)입니다. [기존 주소](https://smart-planner.duckdns.org)도 같은 앱과 DB를 사용합니다. nginx는 두 주소의 HTTP 요청을 각각 같은 주소의 HTTPS로 보냅니다. 로그인 쿠키와 브라우저 저장 공간은 주소별로 나뉩니다.

[Google 로그인](google-login.md)을 쓰면 같은 웹 클라이언트의 승인된 JavaScript 원본에 두 HTTPS 주소를 각각 등록합니다. 공개 웹 클라이언트 ID 외의 Google 비밀값은 필요하지 않습니다.

로그인과 초대 코드 등의 시도 제한은 앱 서버 한 대를 전제로 합니다. `LoginAttemptLimiter`와 `AttemptLimiter`가 시도 횟수를 프로세스 메모리에 저장하므로 앱을 재시작하면 기록이 사라지고, 여러 인스턴스를 띄우면 각각 따로 셉니다.

## 한눈에

```
누가 main 에 올림 ──▶ 깃허브 Actions: 테스트 → jar 빌드 → 릴리스 "live" 에 올림
                                                        │ 서버가 1분마다 보고 받아 감
브라우저 ──https──▶ nginx (서버에 직접 설치, 80·443)      ▼
                     ├─ pentask.duckdns.org ──────┐
                     ├─ smart-planner.duckdns.org ┴─▶ 127.0.0.1:8090  smart-planner 상자 (jar)
                     └─ 그 밖의 이름·IP 직접 접속 ──▶ 거절 (00-reject)

smart-planner 상자 ──도커 네트워크 smart-planner_planner──▶ smart-planner-mysql 상자 (데이터: 볼륨 smart-planner_mysql-data)
```

| 무엇 | 어디 |
|---|---|
| 서버 | Lightsail 인스턴스 `planner-prod` (서울 a, Ubuntu 24.04, 메모리 1GB, CPU 2, SSD 40GB, 월 7달러), 고정 IP `planner-ip` |
| 서버 접속 | 내 PC 에서 `ssh planner-aws` (열쇠 `~/.ssh/planner_aws`, 내 PC 에만 있음). 내 PC 를 못 쓸 때는 Lightsail 콘솔의 "Connect using SSH"(브라우저) |
| 서버 시계 | UTC (한국 시간보다 9시간 늦음). 앱 기록·백업 파일 이름·자동 배포 기록은 한국 시간 |
| 플래너 폴더 | `/home/ubuntu/smart-planner` (`deploy/` 의 파일들 + `planner.env`, `mysql.env`, `app/`, `backups/`, `state/`) |
| 실행 중인 jar | `app/smart-planner.jar` (바로 전 것은 `app/smart-planner.jar.prev`) |
| 비밀값 | `planner.env`(앱의 DB 비밀번호 등), `mysql.env`(MySQL 관리자 비밀번호). 둘 다 chmod 600, 서버에만 |
| 상자 | `smart-planner` (앱, 메모리 512MB, CPU 1.5, 127.0.0.1:8090), `smart-planner-mysql` (DB, 메모리 384MB, CPU 1) |
| DB | `smart-planner-mysql` 안의 `smart_planner`, 앱 계정 `planner` |
| nginx 파일 | `/etc/nginx/sites-available/00-reject`, `/etc/nginx/sites-available/smart-planner` (→ `sites-enabled` 에 링크) |
| 인증서 | 두 도메인을 포함하는 인증서 한 장. 기존 경로 `/etc/letsencrypt/live/smart-planner.duckdns.org/` (certbot, nginx 방식, 자동 갱신, 이메일 없이 등록) |
| 자동 배포 | `planner-autodeploy.timer`(1분마다) → `auto-deploy.sh`. 기록 `state/auto-deploy.log`, 결과 `https://pentask.duckdns.org/deploy-status.json` |
| 백업 | `planner-backup.timer`(매일 04:10 KST)와 자동 배포 직전. `backups/` 에 최근 60개 |
| 서버 자체 점검 | 매시 00분과 30분에 `planner-uptime.timer`가 첫 화면·로그인 상태 조회·MySQL·인증서를 확인합니다. 실패하면 1분 뒤에 한 번 더 시도하고 결과를 서버에 남깁니다. |
| 바깥에서 확인 | 깃허브 Actions [사이트 살아 있나 (10시간마다)](https://github.com/strawberrysusu/smart-planner/actions/workflows/uptime.yml). 10시간 구간마다 첫 예약 실행에서 사이트를 점검합니다. 실패하면 시간표를 마지막으로 수정한 사람에게 GitHub 알림 설정에 따라 전달합니다. |
| 업데이트 | 보안 업데이트를 04:00~04:20 KST 에 깔고, 다시 켜야 하면 05:00 KST 에 스스로 다시 켬 |

## 규칙

1. **플래너 일로 `vocamaster-aws`(VocaMaster 서버)에 접속하지 않습니다.** 이 문서의 서버 명령은 모두 `ssh planner-aws` 안에서 칩니다. 옛 서버에 남아 있던 플래너의 것은 2026-12-11 에 모두 지웠습니다(아래 "옛 서버 정리").
2. `docker compose` 는 `/home/ubuntu/smart-planner` 폴더에서만 실행하고, 하나만 다룰 때는 서비스 이름(`smart-planner` 또는 `mysql`)을 붙입니다. **`docker compose down -v` 는 쓰지 않습니다.** `-v` 는 DB 볼륨까지 지워서 데이터가 모두 사라집니다. `docker system prune --volumes`, `docker volume rm` 도 쓰지 않습니다.
3. nginx 는 바꾸기 전에 백업하고, `sudo nginx -t` 가 통과할 때만 `sudo systemctl reload nginx` 를 합니다. **`nginx -t` 가 실패한 채로 서버를 떠나지 않습니다.** 그대로 두면 인증서 갱신과 다음 재시작이 실패합니다.
4. Certbot에서는 기존 인증서 이름 `--cert-name smart-planner.duckdns.org`를 유지합니다. 발급할 때는 6단계처럼 두 도메인을 모두 지정합니다. 자동 갱신 때도 두 주소 모두 이 서버를 가리켜야 합니다.
5. `compose.yml` 의 포트는 언제나 `127.0.0.1:` 로 시작합니다. 빼면 도커가 그 문을 서버의 모든 주소에 엽니다.
6. 비밀번호와 백업 내용은 화면·채팅·깃허브에 내지 않습니다. 아래 명령은 비밀값을 화면에 내지 않게 짜여 있습니다.
7. 손으로 jar 를 바꾸는 동안에는 자동 배포를 멈추고(`sudo systemctl stop planner-autodeploy.timer`), 끝나면 다시 켭니다(`sudo systemctl start planner-autodeploy.timer`). DB 전체 복원도 자동 배포를 멈추고 진행합니다. 백업만 할 때는 같은 잠금으로 배포와 겹치지 않으므로 타이머를 멈출 필요가 없습니다.
8. 무언가를 바꾼 뒤에는 "확인 명령"의 처음 세 줄로 사이트·API·DB 가 대답하는지 봅니다.

## 자동 배포

`main` 에 커밋이 올라오면(직접 올리기, 웹에서 파일 올리기, PR 합치기 모두) 이렇게 지나갑니다. `docs/`, `deploy/`, `.md` 파일만 바뀐 커밋은 사이트와 상관없어서 돌지 않습니다.

1. 깃허브 Actions `테스트·빌드·사이트 반영`(`.github/workflows/deploy.yml`)의 **1. 테스트**: `./gradlew test` 와 `frontend` 의 `npm test`, `npm run build`(화면 코드의 문법·타입 오류 확인). 하나라도 실패하면 여기서 멈추고 사이트는 그대로입니다. PR 을 열면 이 단계만 돕니다.
2. **2. 빌드**: 화면까지 든 jar 를 만들어 저장소의 릴리스 `live` 에 `smart-planner-<커밋 7자리>.jar` 와 `build-info.json`(커밋, jar 이름, 지문 sha256, 실행 번호)을 올립니다. jar 안에는 `version.json` 이 들어 있어서 사이트의 `/version.json` 으로 어느 커밋인지 보입니다.
3. 서버의 `planner-autodeploy.timer` 가 1분마다 `auto-deploy.sh` 를 부릅니다. 새 `build-info.json` 이 보이면 jar 를 받아 지문을 맞춰 보고, DB 를 백업하고, jar 를 바꿔 끼운 뒤 앱 상자만 새로 만듭니다(DB 상자는 그대로). DB 에 물어보지 못하거나 백업하지 못하면 아무것도 바꾸지 않고 1분 뒤에 다시 해 봅니다. 새 버전이 `/version.json` 으로 자기 커밋을 대답하고 API 가 대답하면 끝입니다. 3분 안에 대답하지 않거나 상자가 두 번 이상 다시 켜지면(켜지다 죽으면 도커가 다시 켜므로) 이전 jar 로 되돌립니다. 결과를 `/deploy-status.json` 에 적습니다.
4. **3. 사이트 확인**: 사이트의 `/version.json` 이 이번 커밋으로 바뀌고, 서버가 `/deploy-status.json` 에 이번 빌드를 `ok` 로 적으면 ✅ 입니다. 서버가 되돌렸거나 올리지 못했다고 적었거나 12분이 지나면 ❌ 입니다. (`/version.json` 만 보면, 새 버전이 잠깐 켜졌다가 서버가 되돌린 경우에도 ✅ 가 되기 때문에 둘 다 봅니다.)

보통 `main` 에 올리고 5~8분 뒤 사이트가 바뀝니다. 바꾸는 동안 15~20초쯤 502 가 날 수 있습니다.

지키는 것:

- 깃허브에는 서버에 들어올 열쇠가 없습니다. 서버가 깃허브에서 받아 오기만 합니다. 저장소에 글을 쓸 수 있는 사람도 서버에는 들어올 수 없습니다.
- 자동으로 바뀌는 것은 jar 하나뿐입니다. `deploy/` 의 파일(스크립트, `compose.yml`, nginx 설정)과 비밀값 파일은 서버 관리자가 손으로만 바꿉니다(아래 "deploy 파일을 고쳤을 때").
- 받은 jar 는 `build-info.json` 의 지문과 같아야 쓰고, 바꾸기 전에 DB 를 백업합니다. 백업이 안 되면 바꾸지 않습니다.
- 되돌릴 때 DB 는 되돌리지 않습니다. 그래서 새 열은 비워 둘 수 있게(NULL 허용) 만들고, 쓰던 열은 한 번에 이름을 바꾸거나 지우지 않습니다(README "DB의 표를 바꿀 때").
- 한 빌드를 끝까지 처리하면(올림·되돌림·포기) 그 빌드는 다시 시도하지 않습니다. 내려받기처럼 잠깐 생긴 문제면 1분 간격으로 다섯 번까지 다시 해 봅니다.
- 빌드는 깃허브의 실행 번호로 구분합니다. 실행 번호가 지금 올라가 있는 것보다 작거나 같은 빌드(예전 실행을 다시 돌린 것)는 올리지 않고, 같은 커밋이라도 Run workflow 로 새로 돌려서 번호가 커지면 다시 올립니다.
- **DB 새로 만들기**: Run workflow 에서 "DB 새로 만들기"를 체크한 실행만 `build-info.json` 에 `"resetDb": true` 가 들어갑니다. 서버는 앱을 멈추고, 백업하고, `smart_planner` DB 를 지웠다 다시 만든 뒤 새 버전을 켭니다(새 코드대로 표를 처음부터 만들고 기본 내용을 다시 넣음). 앱을 멈추지 못하거나, DB 에 물어보지 못하거나, 백업하지 못하면 지우지 않습니다. DB 에 표는 있는데 users 표만 없을 때(되돌리다 만 것처럼 반쯤 된 DB)도 "비었다"로 치지 않고 지우지 않습니다. 새 버전이 켜지지 않으면 이전 jar 로 되돌리고 DB 도 방금 한 백업으로 되돌립니다. 같은 실행 번호로는 한 번만 지웁니다(`state/last-reset-run`). 팀원이 쓰는 순서는 README "DB 새로 만들기"에 있습니다.
- **멈춤(hold)**: DB 를 지우기 전으로 되돌리지 못했거나, DB 를 지우거나 되돌리는 도중에 서버가 꺼졌던 흔적(`state/db-in-progress`)이 있으면, 자동 배포는 앱을 켜지 않고 멈춰 둡니다(`state/hold`). 반쯤 된 DB 로 사이트가 열리면 그 위에 새 데이터가 쌓여서 더 꼬이기 때문입니다. 이때 사이트는 502 이고 Actions 는 ❌ 이며, `state/auto-deploy.log` 끝에 되돌릴 백업 파일이 적혀 있습니다. `bash restore-db.sh <그 파일>` 이 성공하면 앱이 켜지고 멈춤도 풀립니다. 끊긴 빌드는 끝난 것으로 적어 두므로 복구한 뒤에 스스로 다시 돌지 않습니다(복구한 DB 를 또 지우지 않게). 다시 올리려면 Run workflow 로 새로 실행합니다. 멈춤인 동안에는 오래된 백업을 지우지 않고, `restore-db.sh` 가 도중에 실패해도 멈춰 있던 앱을 다시 켜지 않습니다.
- 이전 jar(`app/smart-planner.jar.prev`)는 켜지는 것을 확인한 jar(`state/deployed-sha` 와 지문이 같은 것)만 됩니다. jar 를 바꿔 끼운 직후 서버가 꺼졌다가 다시 시도해도, 확인 안 된 새 jar 가 이전 jar 를 덮어쓰지 않습니다.

자주 쓰는 것:

| 하고 싶은 것 | 방법 |
|---|---|
| 지금 올라간 빌드 보기 | 브라우저나 `curl -s https://pentask.duckdns.org/version.json` |
| 마지막 자동 배포 결과 | `curl -s https://pentask.duckdns.org/deploy-status.json` (`state` 가 `ok`, `rolled-back`, `failed`) |
| 서버의 자동 배포 기록 | 서버에서 `tail -n 30 ~/smart-planner/state/auto-deploy.log`. 켜지지 않은 버전의 마지막 로그는 `~/smart-planner/state/failed-start.log` |
| 자동 배포 멈추기 / 다시 켜기 | `sudo systemctl stop planner-autodeploy.timer` / `sudo systemctl start planner-autodeploy.timer` |
| 자동 배포가 돌고 있나 | `systemctl list-timers 'planner-*' --no-pager` |
| 실패하거나 포기한 빌드를 한 번 더 시도시키기 | 서버에서 `rm ~/smart-planner/state/last-handled` (1분 안에 다시 봄) |
| 지금 `live` 의 빌드를 다시 받아 올리기 (손으로 되돌린 뒤 등) | 서버에서 `rm ~/smart-planner/state/last-handled ~/smart-planner/state/deployed-run` (1분 안에 백업하고 다시 올림. DB 새로 만들기는 다시 하지 않음) |
| 멈춤(hold)인지 보기 / 풀기 | 서버에서 `cat ~/smart-planner/state/hold` (파일이 있으면 멈춤). 풀기: `cd ~/smart-planner && bash restore-db.sh <auto-deploy.log 끝에 적힌 백업 파일>`. DB 가 멀쩡한 것을 직접 확인했으면 `rm state/hold` 후 `sudo docker compose start smart-planner` |
| 같은 main 을 새로 빌드해서 올리기 | 깃허브 Actions → `테스트·빌드·사이트 반영` → Run workflow (branch: main). 실행 번호가 커져서 서버가 새로 받아 올립니다 |
| DB 새로 만들기 (모든 데이터를 지우기로 정했을 때만) | 같은 Run workflow 화면에서 "DB 새로 만들기"를 체크하고 실행 (README "DB 새로 만들기"). 표의 구조를 바꿨을 때는 쓰지 않음. 구조 변경은 `db/migration` 의 SQL 파일이 배포할 때 적용함 |

## deploy 파일을 고쳤을 때

자동 배포는 `deploy/` 를 서버로 옮기지 않습니다. 고친 파일만 내 PC 의 PowerShell 에서 올립니다(저장소 폴더 `C:\Dev\smart-planner`).

```powershell
scp deploy\compose.yml deploy\backup-db.sh deploy\check-recovery.sh deploy\restore-db.sh deploy\create-db.sh deploy\setup-server.sh planner-aws:smart-planner/
```

`auto-deploy.sh` 는 돌고 있는 중일 수 있으므로 다른 이름으로 올린 뒤 한 번에 바꿉니다(돌고 있는 bash 가 반쯤 바뀐 파일을 읽지 않게).

```powershell
scp deploy\auto-deploy.sh planner-aws:smart-planner/.auto-deploy.sh.new
```

```powershell
ssh planner-aws "cd ~/smart-planner && chmod 755 .auto-deploy.sh.new && mv -f .auto-deploy.sh.new auto-deploy.sh"
```

올린 파일이 같은지 두 쪽의 지문을 비교합니다.

```powershell
Get-FileHash deploy\compose.yml, deploy\auto-deploy.sh -Algorithm SHA256 | ForEach-Object { $_.Hash.ToLower() }
```

```powershell
ssh planner-aws "cd ~/smart-planner && sha256sum compose.yml auto-deploy.sh"
```

그 다음 서버에서, 바뀐 것에 따라:

- `compose.yml`: `cd ~/smart-planner && sudo docker compose config --quiet && sudo docker compose up -d`. 설정이 바뀐 상자만 새로 만듭니다. DB 상자가 새로 만들어지면 앱이 10~30초 동안 DB 를 못 씁니다.
- nginx 파일(`scp deploy\nginx\*.conf planner-aws:smart-planner/nginx/` 로 올린 뒤)은 백업하고, 바꾸고, 시험이 통과할 때만 다시 읽힙니다. 기존 HTTPS 서버에 주소를 추가할 때는 먼저 두 도메인의 DNS를 확인하고 80번 블록에 새 이름을 추가합니다. `sudo nginx -t && sudo systemctl reload nginx`가 성공하면 6단계에서 인증서를 확장하세요. 기존 443번 블록은 새 인증서를 확인할 때까지 유지합니다.

  ```bash
  sudo cp -a /etc/nginx/sites-available/smart-planner ~/smart-planner/nginx/smart-planner.live.bak
  sudo cp ~/smart-planner/nginx/smart-planner.conf /etc/nginx/sites-available/smart-planner
  if sudo nginx -t; then sudo systemctl reload nginx; echo RELOADED; else sudo cp -a ~/smart-planner/nginx/smart-planner.live.bak /etc/nginx/sites-available/smart-planner; sudo nginx -t && echo "되돌림: 예전 파일로 돌아왔습니다"; fi
  ```

- `systemd/` 의 파일(`scp deploy\systemd\* planner-aws:smart-planner/systemd/` 로 올린 뒤): `sudo install -m 644 ~/smart-planner/systemd/<파일> /etc/systemd/system/ && sudo systemctl daemon-reload`.

## 처음 한 번 (서버를 처음부터 세울 때)

지금 서버는 2026-12-11 에 이 순서로 세웠습니다. 서버를 잃었거나 새로 옮길 때 그대로 따라 합니다.

### 0단계. 서버 만들기 (Lightsail 콘솔, 서버 주인이 직접)

1. Lightsail → Create instance: 위치 서울(Zone A), Linux operating system → Ubuntu 24.04 LTS, General purpose, Dual-stack, 크기 $7(1GB), 이름 `planner-prod`. 돈이 나가는 일이라 서버 주인이 누릅니다.
2. 만든 서버의 Networking 탭: **Attach static IP**(이름 `planner-ip`). 고정 IP 는 서버에 붙어 있는 동안 요금이 없습니다. 이것을 하지 않으면 서버를 껐다 켤 때 주소가 바뀝니다.
3. 같은 탭의 IPv4 Firewall: **Add rule** → Application HTTPS(443), Source 는 Any IPv4 address. 22(SSH)와 80(HTTP)은 처음부터 열려 있습니다.
4. 내 PC 의 `~/.ssh/config` 에 이 서버를 적습니다. 처음에는 서울 리전 기본 열쇠(Lightsail 콘솔 → Account → SSH keys 에서 내려받는 `LightsailDefaultKey-ap-northeast-2.pem`)로 들어가고, 9단계에서 플래너 전용 열쇠로 바꿉니다.

   ```
   Host planner-aws
       HostName <고정 IP>
       User ubuntu
       IdentityFile <기본 열쇠 경로, 9단계 뒤에는 ~/.ssh/planner_aws>
       IdentitiesOnly yes
       UserKnownHostsFile ~/.ssh/planner_aws_known_hosts
       StrictHostKeyChecking yes
   ```

   처음 한 번만 `ssh -o StrictHostKeyChecking=accept-new planner-aws "echo ok"` 로 서버 지문을 기록합니다.

### 1단계. 파일 올리기와 기본 세팅

내 PC 의 PowerShell 에서(저장소 폴더 `C:\Dev\smart-planner`):

```powershell
ssh planner-aws "mkdir -p ~/smart-planner/app ~/smart-planner/backups ~/smart-planner/nginx ~/smart-planner/systemd && chmod 700 ~/smart-planner"
```

```powershell
scp deploy\setup-server.sh deploy\auto-deploy.sh deploy\backup-db.sh deploy\check-recovery.sh deploy\restore-db.sh deploy\create-db.sh deploy\compose.yml deploy\planner.env.example deploy\mysql.env.example planner-aws:smart-planner/
```

```powershell
scp deploy\nginx\00-reject.conf deploy\nginx\00-reject.http-only.conf deploy\nginx\smart-planner.conf deploy\nginx\smart-planner.http-only.conf planner-aws:smart-planner/nginx/
```

```powershell
scp deploy\systemd\planner-autodeploy.service deploy\systemd\planner-autodeploy.timer deploy\systemd\planner-backup.service deploy\systemd\planner-backup.timer deploy\systemd\planner-block-imds.service planner-aws:smart-planner/systemd/
```

서버에서:

```bash
cd ~/smart-planner && chmod 755 *.sh && bash setup-server.sh
```

몇 분 걸립니다. 끝에 `SETUP-DONE` 이 나오고, `다시 켜야 합니다` 가 나오면 `sudo reboot` 하고 1~2분 뒤 다시 들어옵니다. `setup-server.sh` 가 하는 일은 파일 머리에 적혀 있습니다(스왑 2GB, 업데이트와 도커·nginx·certbot 설치, nginx 버전 숨기기, 필요 없는 상주 프로그램 끄기, 새벽 자동 업데이트·재시작, ssh 조이기, 컨테이너의 메타데이터 주소 막기, 자동 배포·백업 단위 파일 놓기). 여러 번 실행해도 됩니다.

### 2단계. 비밀값 파일 두 개

서버에서. 비밀번호를 새로 만들어 화면에 띄우지 않고 바로 파일에 넣습니다. 이미 있는 파일은 덮어쓰지 않습니다(비밀번호가 바뀌면 DB 와 달라져서 켜지지 않습니다).

```bash
cd ~/smart-planner
umask 077
[ -e planner.env ] || { cp planner.env.example planner.env; sed -i "s/^SPRING_DATASOURCE_PASSWORD=.*/SPRING_DATASOURCE_PASSWORD=$(openssl rand -hex 24)/" planner.env; }
[ -e mysql.env ] || printf 'MYSQL_ROOT_PASSWORD=%s\n' "$(openssl rand -hex 24)" > mysql.env
chmod 600 planner.env mysql.env
grep -c '^SPRING_DATASOURCE_PASSWORD=[0-9a-f]\{48\}$' planner.env
grep -c '^MYSQL_ROOT_PASSWORD=[0-9a-f]\{48\}$' mysql.env
ls -l planner.env mysql.env
```

`1`, `1`, 그리고 두 파일 모두 `-rw-------` 가 나오면 됩니다. 가입 인증번호를 보내려면 `nano planner.env` 로 아래쪽 메일 줄(`SPRING_MAIL_…`)을 채웁니다. 비워 두면 이메일·카카오·네이버로 새로 가입할 수 없습니다. 일정 알림 메일은 `PLANNER_MAIL_ENABLED=true` 일 때만 갑니다(처음에는 꺼 둔 채로 시작). `planner.env` 를 고친 뒤에는 `cd ~/smart-planner && sudo docker compose up -d --no-deps --force-recreate smart-planner` 로 앱 상자를 새로 만들어야 새 값이 들어갑니다(`restart` 는 예전 값을 그대로 씁니다).

일정 알림 메일을 켜기 전에 알아 둘 것: 지금은 메일로 받은 인증번호를 입력해야 가입이 끝납니다(2026-12-16 추가). 그 전에 만든 계정은 주소를 확인하지 않았으므로, 알림을 켜면 다른 사람 주소로 일정 제목과 시간이 갈 수 있습니다.

### 3단계. DB 켜고 계정 만들기

서버에서:

```bash
cd ~/smart-planner
sudo docker compose config --quiet && echo config-ok
sudo docker compose up -d mysql
for i in $(seq 1 40); do [ "$(sudo docker inspect -f '{{.State.Health.Status}}' smart-planner-mysql)" = healthy ] && { echo MYSQL-UP; break; }; sleep 3; done
bash create-db.sh
```

기대하는 출력:

```
config-ok
MYSQL-UP
result
DB 있음: smart_planner / utf8mb4 / utf8mb4_0900_ai_ci
Grants for planner@%
GRANT USAGE ON *.* TO `planner`@`%`
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, REFERENCES, INDEX, ALTER ON `smart_planner`.* TO `planner`@`%`
끝: smart_planner DB 와 planner 계정을 확인했습니다.
```

처음 켤 때 MySQL 이 DB 파일을 만드느라 30초~1분 걸립니다. `create-db.sh` 를 다시 실행해도 표는 지우지 않고 계정 비밀번호만 `planner.env` 값으로 다시 맞춥니다.

### 4단계. 자동 배포와 백업 켜기 (앱이 켜짐)

먼저 [외부 백업 설정](#외부-백업-설정)을 마칩니다.

서버에서:

```bash
sudo systemctl enable --now planner-autodeploy.timer planner-backup.timer
for i in $(seq 1 40); do curl -fsS http://127.0.0.1:8090/version.json 2>/dev/null && break; sleep 5; done; echo
tail -n 5 ~/smart-planner/state/auto-deploy.log
sudo docker logs smart-planner 2>&1 | grep -E 'profile is active|JVM 기본 시간대|DB 모양 확인|Started|WARN|ERROR'
```

1분 안에 릴리스 `live` 의 최신 jar 를 받아 앱을 켭니다. 처음에는 DB 가 비어 있어서 백업을 건너뜁니다. 기대: `{"commit":"…"}` 한 줄, 기록 끝에 `빌드 … 올라감`, 앱 기록에 `"prod"`, `JVM 기본 시간대: Asia/Seoul`, `DB 모양 확인: ... 모두 있습니다.`, `Started SmartPlannerApplication`. 앱이 켜지면서 표 15개를 만듭니다. `WARN` 은 톰캣의 `Creation of SecureRandom instance ...` 한 줄은 괜찮고, 그 밖의 `WARN`·`ERROR` 가 있으면 멈추고 봅니다.

옛 데이터를 옮겨 올 때는 이 단계 뒤에 백업 파일(`smart_planner-….sql.gz`)을 서버의 `~/smart-planner/backups/` 에 올리고:

```bash
cd ~/smart-planner && bash restore-db.sh backups/<옮겨 온 파일>.sql.gz
```

### 5단계. 주소 돌리기와 nginx 80번

1. DuckDNS에서 `pentask`와 `smart-planner`의 current ip에 플래너 서버의 같은 고정 IP를 지정합니다. **`vocamaster-app` 줄은 건드리지 않습니다.**
2. 내 PC에서 `nslookup pentask.duckdns.org 8.8.8.8`과 `nslookup smart-planner.duckdns.org 8.8.8.8`을 실행해 두 결과 모두 고정 IP가 나오는지 확인합니다. nginx가 IPv4만 받으므로 두 명령을 `nslookup -type=AAAA`로도 실행해 IPv6 주소가 없는지 확인합니다.
3. 서버에서. 우분투 기본 사이트를 빼고, 모르는 이름을 거절하는 파일과 우리 파일을 80번만 있는 모양으로 놓습니다.

```bash
sudo rm -f /etc/nginx/sites-enabled/default
sudo cp ~/smart-planner/nginx/00-reject.http-only.conf /etc/nginx/sites-available/00-reject
sudo cp ~/smart-planner/nginx/smart-planner.http-only.conf /etc/nginx/sites-available/smart-planner
sudo ln -sfn /etc/nginx/sites-available/00-reject /etc/nginx/sites-enabled/00-reject
sudo ln -sfn /etc/nginx/sites-available/smart-planner /etc/nginx/sites-enabled/smart-planner
sudo nginx -t && sudo systemctl reload nginx
sleep 3
for host in pentask.duckdns.org smart-planner.duckdns.org; do
  curl -sS -D - -o /dev/null -H "Host: $host" http://127.0.0.1/ | grep -E 'HTTP|Location'
done
curl -sS -o /dev/null -H 'Host: other.example' http://127.0.0.1/; echo "unknown host curl exit $?"
```

두 주소 모두 `301`이 나오고 `Location`의 호스트 이름은 요청과 같아야 합니다. 모르는 이름은 `curl exit 52`가 나옵니다(444, 응답 없이 연결 종료).

### 6단계. 인증서 받기

서버에서. `--agree-tos` 는 Let's Encrypt 약관에 동의한다는 뜻이라 서버 주인이 정합니다.

```bash
sudo certbot certonly --nginx --cert-name smart-planner.duckdns.org --expand \
  -d smart-planner.duckdns.org -d pentask.duckdns.org \
  --non-interactive --agree-tos --register-unsafely-without-email
sudo certbot certificates --cert-name smart-planner.duckdns.org
sudo certbot renew --cert-name smart-planner.duckdns.org --dry-run
```

`Domains`에 두 이름이 모두 있고 갱신 연습에서 `Congratulations, all simulated renewals succeeded`가 나와야 합니다. 둘 중 하나라도 실패하면 다음 단계로 넘어가지 않습니다. `certonly` 는 인증서만 받고 nginx 파일을 고치지 않습니다(받는 동안 80번 블록에 확인 주소를 잠깐 끼웠다가 뺍니다). 갱신은 `certbot.timer` 가 하루 두 번 보고 만료 30일 전부터 하며, 갱신한 뒤 nginx 를 다시 읽힙니다. 이메일 없이 등록해서 만료 알림 메일은 오지 않습니다. 대신 `uptime.yml` 이 남은 날이 14일 밑이면 실패로 알립니다.

### 7단계. nginx 443번 켜기

서버에서. 인증서가 있을 때만 443 파일로 바꾸고, 시험이 실패하면 그 자리에서 80번만 있던 파일로 되돌립니다(규칙 3).

```bash
if sudo test -s /etc/letsencrypt/live/smart-planner.duckdns.org/fullchain.pem; then
  sudo cp ~/smart-planner/nginx/00-reject.conf /etc/nginx/sites-available/00-reject
  sudo cp ~/smart-planner/nginx/smart-planner.conf /etc/nginx/sites-available/smart-planner
  if sudo nginx -t; then sudo systemctl reload nginx; echo RELOADED; else sudo cp ~/smart-planner/nginx/00-reject.http-only.conf /etc/nginx/sites-available/00-reject; sudo cp ~/smart-planner/nginx/smart-planner.http-only.conf /etc/nginx/sites-available/smart-planner; sudo nginx -t && echo "되돌림: 80번만 있는 파일로 돌아왔습니다"; fi
else
  echo "인증서가 없습니다. 6단계를 먼저 합니다"
fi
```

`RELOADED` 가 나오면 서버 안에서 확인합니다.

```bash
for host in pentask.duckdns.org smart-planner.duckdns.org; do
  echo "$host"
  RES="--resolve $host:443:127.0.0.1"
  curl -sS $RES -D - -o /dev/null "https://$host/" | grep -iE '^HTTP|strict-transport|x-frame|x-content|referrer|content-security|cache-control'
  curl -sS $RES -o /dev/null -w 'api %{http_code}\n' "https://$host/api/auth/me"
  curl -sS $RES --path-as-is -o /dev/null -w 'semicolon %{http_code}\n' "https://$host/api/auth/signup;x=1"
  curl -sS $RES -o /dev/null -w 'error-page %{http_code}\n' "https://$host/error"
done
curl -sk -o /dev/null https://127.0.0.1/; echo "ip direct curl exit $?"
```

| 확인 | 기대 |
|---|---|
| `/` | `HTTP/2 200` (HTTP/2 라서 머리글 이름이 소문자로 나옴), `strict-transport-security: max-age=31536000`, `x-frame-options: DENY`, `x-content-type-options: nosniff`, `referrer-policy: strict-origin-when-cross-origin`, `content-security-policy: default-src 'self'; ...`, `cache-control: no-cache` |
| `api` | `401` |
| `semicolon` | `400` (`;` 로 요청 수 제한을 건너뛰는 길이 막힘) |
| `error-page` | `404` |
| IP 직접 | `curl exit 35` (TLS 거절) |

### 8단계. 바깥에서 확인

1. 브라우저에서 `https://pentask.duckdns.org`와 `https://smart-planner.duckdns.org`를 각각 열어 주소가 그대로 유지되고 로그인 화면이 뜨는지 확인합니다.
2. 깃허브 Actions → `사이트 살아 있나 (10시간마다)` → Run workflow. 수동 실행은 예약과 관계없이 바로 점검합니다. ✅ 가 나오면 **수동으로 확인한 그 시점**에 첫 화면, API, DB, 인증서 검사가 통과한 것입니다.

   [예약 실행 목록](https://github.com/strawberrysusu/smart-planner/actions/workflows/uptime.yml?query=event%3Aschedule)에서 실행을 열고 `확인` 단계가 실제로 실행됐는지 보세요. 점검을 생략한 실행도 초록색으로 표시됩니다. [GitHub 예약 실행 안내](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule)에 따르면 예약이 늦어지거나 누락될 수 있습니다. 실행 자체가 없으면 해당 회차의 실패 알림도 없습니다. 지속적인 장애 알림이 필요하면 별도 외부 감시를 설정하고 실제 알림 수신까지 확인하세요.

### 9단계. 내 PC 전용 열쇠로 바꾸기

서버를 처음 만들 때의 기본 열쇠는 같은 리전의 다른 서버(VocaMaster)도 여는 열쇠입니다. 플래너 서버만 여는 열쇠를 만들어 바꾸고, 기본 열쇠는 이 서버에서 뺍니다. 내 PC 의 Git Bash 에서:

```bash
ssh-keygen -q -t ed25519 -N "" -C "planner-aws owner key" -f ~/.ssh/planner_aws
ssh planner-aws 'cat >> ~/.ssh/authorized_keys' < ~/.ssh/planner_aws.pub
```

`~/.ssh/config` 의 `Host planner-aws` 블록에서 `IdentityFile` 을 `~/.ssh/planner_aws` 로 바꾸고, **새 창에서** `ssh planner-aws "echo NEW-KEY-OK"` 가 되는 것을 본 다음에만 기본 열쇠를 뺍니다.

```bash
ssh planner-aws 'cp ~/.ssh/authorized_keys ~/.ssh/authorized_keys.bak && sed -i "/LightsailDefaultKeyPair/d" ~/.ssh/authorized_keys && ssh-keygen -lf ~/.ssh/authorized_keys'
```

`planner-aws owner key` 한 줄만 남으면 됩니다. 이 PC 를 잃어도 Lightsail 콘솔의 브라우저 SSH 로 들어올 수 있습니다(인증서 방식이라 이 파일과 상관없음). 이 열쇠는 깃허브나 채팅에 올리지 않고, 팀원에게 서버 접속이 필요하면 그 사람의 공개 열쇠를 따로 받아 더합니다.

## 새 버전 올리기

보통은 할 일이 없습니다. `main` 에 올리면 자동 배포가 합니다. Actions 의 ✅ 또는 사이트의 `/version.json` 으로 확인합니다.

깃허브가 안 되는 날처럼 손으로 올려야 할 때만, 내 PC 의 PowerShell 에서:

```powershell
.\gradlew.bat test bootJar
```

```powershell
scp build\libs\smart-planner.jar planner-aws:smart-planner/app/smart-planner.jar.new
```

`npm run dev` 가 켜져 있으면 먼저 끕니다(`npm ci` 가 파일을 다시 깔 때 Windows 가 잡고 있으면 실패합니다). 메뉴의 "단어 학습" 링크를 넣으려면 그 전에 `frontend/.env.production.local` 에 `VITE_VOCA_URL=https://단어-사이트-주소` 를 적어 둡니다(자동 배포는 저장소 설정의 변수 `VITE_VOCA_URL` 을 씁니다). 올린 jar 의 지문을 두 쪽에서 비교합니다(`(Get-FileHash build\libs\smart-planner.jar -Algorithm SHA256).Hash.ToLower()` 와 서버의 `sha256sum ~/smart-planner/app/smart-planner.jar.new`). 같으면 서버에서:

```bash
cd ~/smart-planner
sudo systemctl stop planner-autodeploy.timer
bash backup-db.sh && test -s app/smart-planner.jar.new && cp -f app/smart-planner.jar app/smart-planner.jar.prev && mv -f app/smart-planner.jar.new app/smart-planner.jar && sudo docker compose up -d --no-deps --force-recreate smart-planner \
  && for i in $(seq 1 60); do curl -fsS -o /dev/null http://127.0.0.1:8090/ && { echo UP; sha256sum app/smart-planner.jar | cut -c1-64 > state/deployed-sha; break; }; sleep 2; done
sudo systemctl start planner-autodeploy.timer
```

`BACKUP-OK` 와 `UP` 이 나오면 끝입니다. 셋째·넷째 줄은 하나로 이어져 있어서, 백업이 실패하면(`BACKUP-FAILED`) jar 를 바꾸지 않고, 상자를 새로 만들지 못하면 켜졌는지 보는 단계(와 지문 적기)를 하지 않습니다. `UP` 일 때 `state/deployed-sha` 에 이 jar 의 지문을 적어 두는 것은, 다음 자동 배포가 이 jar 를 "켜지는 것을 확인한 jar"로 알고 이전 jar 로 남기게 하려는 것입니다. 손으로 올린 jar 는 다음 `main` 빌드가 올라올 때 그것으로 바뀝니다.

## 되돌리기

새 버전이 켜지지 않으면 자동 배포가 스스로 이전 jar 로 되돌립니다(Actions 에 ❌). 켜지기는 했는데 기능이 이상할 때는:

1. **깃허브에서 되돌리기(권장)**: 문제의 커밋을 되돌리는 커밋을 `main` 에 올립니다(`git revert <커밋>` 후 push, 또는 깃허브 PR 화면의 Revert 버튼). 5~8분 뒤 사이트가 이전 동작으로 돌아가고, 기록도 남습니다.
2. **급할 때 서버에서 바로**: 바로 전 jar 로 바꿉니다.

   ```bash
   cd ~/smart-planner
   test -s app/smart-planner.jar.prev && cp app/smart-planner.jar.prev app/smart-planner.jar.new && mv -f app/smart-planner.jar.new app/smart-planner.jar && sudo docker compose up -d --no-deps --force-recreate smart-planner
   for i in $(seq 1 60); do curl -fsS -o /dev/null http://127.0.0.1:8090/ && { echo UP; break; }; sleep 2; done
   ```

   `smart-planner.jar.prev` 가 없으면 아무것도 바꾸지 않습니다. 자동 배포는 이미 처리한 빌드를 다시 올리지 않으므로, 이렇게 되돌린 상태는 다음 `main` 빌드가 올라올 때까지 그대로입니다. 그사이 `main` 도 1번처럼 고쳐 둡니다. 다시 `live` 의 빌드로 돌아가려면 "자동 배포" 표의 "지금 `live` 의 빌드를 다시 받아 올리기"를 합니다.

   여기서는 `cp` 에 `-p` 를 붙이지 않습니다. 붙이면 jar 시각이 옛날로 돌아가는데, 화면 파일의 "마지막 수정 시각"이 jar 시각을 따라가서 브라우저가 새 버전 화면을 계속 쓸 수 있습니다.

DB 는 되돌리지 않습니다. 새 버전이 표나 열을 더했어도 옛 버전은 그것을 쓰지 않을 뿐 그대로 돕니다(새 열은 NULL 허용이라는 규칙 덕분. 비울 수 없는 열을 더한 버전에서 되돌리면 옛 버전의 저장이 실패하므로 그 규칙을 꼭 지킵니다).

V2의 열 추가 후 갱신이 실패하면 `schedules.all_day`와 실패 이력이 남을 수 있습니다. 이전 jar가 켜져도 새 jar의 재시도는 이력 검증에서 막힐 수 있습니다. 쓰기를 멈추고 [스키마 변경과 복구](../deploy/README.md#운영-mysql-스키마-변경과-복구)에 따라 백업 시점 이후 변경분과 실제 열, 이력을 대조하세요. 이력을 지우거나 초기화하지 마세요.

데이터까지 되돌려야 하면 **사용자에게 먼저 묻고**(백업 뒤에 들어온 데이터는 모두 사라집니다) `restore-db.sh` 로만 되돌립니다. 먼저 `sudo systemctl stop planner-autodeploy.timer`로 자동 배포를 멈추고 진행 중인 배포가 끝난 뒤 백업에 맞는 jar를 준비합니다. 복원 잠금은 스크립트 종료 후의 재배포까지 막지 않습니다.

```bash
cd ~/smart-planner && ls -1t backups/ | head -20
```

```bash
cd ~/smart-planner && bash restore-db.sh backups/<되돌릴 파일>.sql.gz
```

`restore-db.sh` 가 하는 일과 까닭:

1. 백업 파일이 끝까지 된 것인지, `smart_planner` DB 의 백업이 맞는지(``USE `smart_planner`;`` 줄), MySQL 에 접속되는지 봅니다. 아니면 아무것도 바꾸지 않고 멈춥니다.
2. 앱을 멈춥니다(DB 상자는 켜 둠). 켜 둔 채로 되돌리면, 되돌리기 전에 만들어진 계정의 로그인이 남아서 같은 번호를 다시 받은 새 계정으로 쓰일 수 있습니다. 다시 켜면 메모리에 있던 로그인은 모두 풀립니다.
3. 지금 DB 를 먼저 백업합니다(되돌리기가 잘못이었을 때 돌아올 곳). 이 백업은 오래된 백업을 지우지 않습니다(지우면 되돌리려던 파일이 지워질 수 있었습니다). 지금 DB 에 표가 없으면(새 서버) 지킬 것이 없어서 건너뜁니다. 백업이 실패하면 아무것도 바꾸지 않고 앱을 다시 켭니다. 되돌릴 파일이 그대로 있는지 한 번 더 봅니다.
4. `smart_planner` DB 를 지우고 빈 DB 로 다시 만든 뒤 백업을 읽어 들입니다. 기존 DB 위에 그냥 읽으면 백업 뒤에 생긴 표가 남아서, 예전 회원 번호를 다시 받은 새 회원에게 남의 데이터가 붙을 수 있기 때문입니다.
5. users 표가 있는지 확인한 다음에만 앱을 켭니다. 가져오기가 실패하면 3단계 백업도 복구 후보로 확인합니다. 기동 실패 시 앱 중지를 시도합니다. 컨테이너 상태와 기동 로그, 복원한 이력과 jar 호환성을 점검하고 원인을 해결한 뒤 승인된 백업으로 다시 복원합니다. 4·5단계 동안에는 `state/db-in-progress` 를 남겨서, 그 도중에 끊기면 자동 배포가 새 버전을 올리지 않고 멈춥니다. 끝까지 성공하면 이 파일과 `state/hold` 를 지웁니다.

끝에 `RESTORE-OK`가 나오면 이력과 자료, 사이트·API 상태를 확인합니다. 실패한 빌드가 다시 배포되지 않는지 확인한 다음 `sudo systemctl start planner-autodeploy.timer`로 자동 배포를 재개합니다.

격리된 DB에서만 쓰는 `SKIP_APP=1` 연습 모드는 앱 기동을 생략합니다. 이때 `RESTORE-OK`는 DB 복원만 확인하며 기존 자동 배포 차단 상태는 유지합니다. `bash deploy/test-restore-db.sh`로 기동 실패와 성공, 연습 모드의 동작을 확인할 수 있습니다.

## 백업

| 언제 | 무엇이 |
|---|---|
| 매일 04:10 KST | `planner-backup.timer` → `check-recovery.sh` → `backup-db.sh` (서버가 꺼져 있어서 놓치면 켜진 뒤 바로) |
| 새 버전을 올리기 직전 | `auto-deploy.sh` → `backup-db.sh` (실패하면 새 버전을 올리지 않음) |
| 손으로 | 서버에서 `cd ~/smart-planner && bash backup-db.sh` |

백업은 `~/smart-planner/backups/smart_planner-날짜-시각.sql.gz` 로 쌓이고 최근 60개만 남습니다. 끝까지 된 것(마지막 줄 `Dump completed`, users 표 있음)만 정식 이름을 받습니다. 확인은 `ls -lt ~/smart-planner/backups | head` 와 `journalctl -u planner-backup.service -n 5 --no-pager`.

### 외부 백업 설정

매일 한 번 새 백업을 S3에 보내고 다시 받아 원본과 바이트 단위로 비교합니다. 네트워크와 운영 볼륨이 없는 임시 MySQL에 가져온 뒤 users, schedules, tasks 표를 읽습니다. 빈 표도 통과하며 회원별 내용까지 대조하지는 않습니다. 배포 직전과 수동 백업은 로컬에만 남습니다.

1. 독립된 비공개 S3 버킷에서 퍼블릭 액세스를 차단하고 버전 관리를 켭니다. `smart-planner/` 아래 현재 버전과 이전 버전에 각각 만료 정책을 설정합니다(예시로 현재 버전 90일, 이전 버전 전환 후 30일). 로컬 정리는 S3에 영향을 주지 않습니다.
2. 서버에 AWS CLI v2를 설치하고 ubuntu 사용자의 기본 프로필에 리전과 인증을 설정합니다. 해당 경로에만 `s3:PutObject`, `s3:GetObject`, `s3:AbortMultipartUpload` 권한을 줍니다. 삭제 권한은 주지 않습니다. 인증 파일은 권한 600으로 서버에서만 관리합니다.
3. 서버의 `~/smart-planner/backup.env`에 `BACKUP_BUCKET=버킷이름` 한 줄을 적고 권한을 600으로 둡니다. 주소나 경로는 붙이지 않습니다. 설정이 없어도 로컬 백업부터 만들고 서비스는 실패로 표시합니다.
4. 기존 서버에는 위 파일 전송 절차로 `check-recovery.sh`와 변경된 `planner-backup.service`를 함께 설치하고 `sudo systemctl daemon-reload`를 실행합니다. 첫 배포로 표가 생긴 뒤 아래처럼 확인합니다.

```bash
sudo systemctl start planner-backup.service
journalctl -u planner-backup.service -n 15 --no-pager
```

`BACKUP-OK`는 로컬 저장 성공입니다. `RECOVERY-OK`와 파일 이름까지 확인합니다. `RECOVERY-FAILED` 뒤에는 실패한 단계가 나옵니다. 원격 파일이 있어도 검증에 실패한 날짜는 복구 대상으로 삼지 않습니다. 용량과 인증 설정을 확인하고 서비스를 다시 실행합니다. 강제 종료 시에는 임시 컨테이너와 익명 볼륨이 남을 수 있습니다.

서버를 잃었다면 별도 관리 계정으로 성공 기록에 해당하는 S3 객체 버전을 새 서버의 `backups/`에 내려받습니다. 파일 권한을 600으로 두고 사용자 승인 후 위의 `restore-db.sh` 절차를 따릅니다.

### 추가 수동 사본

가끔 내 PC 로 내려받아 둡니다(내 PC 의 PowerShell, 저장소 밖의 폴더에서). 회원 이메일과 비밀번호 해시가 들어 있으므로 깃허브나 채팅에 올리지 않습니다.

```powershell
New-Item -ItemType Directory -Force "$HOME\planner-backups" | Out-Null; scp "planner-aws:smart-planner/backups/*.sql.gz" "$HOME\planner-backups\"
```

서버 디스크 전체를 하루 한 번 통째로 남기려면 Lightsail 콘솔 → `planner-prod` → Snapshots → Enable automatic snapshots 를 켭니다. 7개를 남기고, 쓰는 디스크 양만큼 요금이 붙습니다(GB 당 한 달 0.05달러, 지금 7GB 남짓). 돈이 나가는 설정이라 서버 주인이 정합니다(2026-12-11 기준 꺼 둠).

## 확인 명령

서버에서:

```bash
curl -s -o /dev/null -w 'site %{http_code}\n' --resolve pentask.duckdns.org:443:127.0.0.1 https://pentask.duckdns.org/
curl -s -o /dev/null -w 'api %{http_code}\n' http://127.0.0.1:8090/api/auth/me
curl -s -o /dev/null -w 'db %{http_code}\n' -X POST -H 'X-Requested-With: fetch' -H 'Content-Type: application/json' --data '{"email":"server-check@example.com","password":"not-a-real-password"}' http://127.0.0.1:8090/api/auth/login
curl -s http://127.0.0.1:8090/version.json; echo
sudo docker ps --format '{{.Names}}\t{{.Status}}'
sudo docker inspect -f '{{.Name}} restarts={{.RestartCount}} oom={{.State.OOMKilled}}' smart-planner smart-planner-mysql
sudo docker stats --no-stream --format '{{.Name}} {{.MemUsage}} {{.CPUPerc}}'
free -m
df -h /
systemctl list-timers 'planner-*' --no-pager
tail -n 10 ~/smart-planner/state/auto-deploy.log
sudo docker logs smart-planner 2>&1 | grep -E 'WARN|ERROR' | tail -20
sudo certbot certificates --cert-name smart-planner.duckdns.org
```

처음 세 줄은 `site 200`, `api 401`, `db 401` 이 정상입니다(세 번째는 없는 계정으로 로그인해 보는 것이라, 앱이 DB 를 찾아보고 401 을 내면 DB 도 살아 있다는 뜻입니다). 같은 이메일은 15분에 5번까지만 시도할 수 있어서, 15분 안에 여러 번 돌리면 `db 429` 가 나올 수 있습니다. 429는 요청 횟수 제한에 걸렸다는 뜻입니다. 이때는 회원 조회 전에 돌아올 수 있으므로 DB 정상 여부를 판단할 수 없습니다. 아래 서버 자체 점검에서 MySQL 결과를 확인하세요. 상자 상태에 `(healthy)` 가 붙어 있으면 앱은 8080 에서 연결을 받고 있고, DB 는 접속에 대답하고 있다는 뜻입니다. 앱 기록의 시각은 한국 시간입니다.

DB 를 읽기만 할 때:

```bash
sudo docker exec smart-planner-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -e "SHOW TABLES FROM smart_planner; SELECT COUNT(*) FROM smart_planner.users;"'
```

시험 계정 지우기 (이메일을 바꿔서, 사용자에게 묻고):

```bash
sudo docker exec -i smart-planner-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot smart_planner' <<'SQL'
START TRANSACTION;
SET @uid := (SELECT id FROM users WHERE email = 'verify-xxx@example.com');
SET @tid := (SELECT team_id FROM team_members WHERE user_id = @uid);
DELETE FROM notifications WHERE user_id = @uid;
DELETE FROM recommend_items WHERE user_id = @uid;
DELETE FROM recommend_categories WHERE user_id = @uid;
DELETE FROM interview_questions WHERE user_id = @uid;
DELETE FROM goals WHERE user_id = @uid;
DELETE FROM preset_copies WHERE user_id = @uid;
DELETE FROM schedules WHERE user_id = @uid;
DELETE FROM day_labels WHERE user_id = @uid;
DELETE FROM labels WHERE user_id = @uid;
DELETE FROM team_members WHERE user_id = @uid;
DELETE FROM teams WHERE id = @tid AND NOT EXISTS (SELECT 1 FROM team_members WHERE team_id = @tid);
DELETE FROM users WHERE id = @uid;
COMMIT;
SQL
```

### 다시 켠 뒤 확인

보안 업데이트로 새벽 5시에 스스로 다시 켜졌거나 손으로 `sudo reboot` 한 뒤, 1~2분 기다렸다가 확인 명령의 처음 일곱 줄을 봅니다. 상자 둘이 `(healthy)` 이고 `site 200`, `api 401`, `db 401` 이면 됩니다. 앱이 DB 보다 먼저 켜지면 한두 번 다시 켜질 수 있어서 `restarts=` 가 1~3 이어도 괜찮습니다. 메타데이터 차단 규칙도 다시 들어갔는지 `sudo iptables -S DOCKER-USER | grep 169.254` 로 봅니다(한 줄 나오면 됨). 2026-12-11 에 새 커널로 다시 켜서 모두 스스로 올라오는 것을 확인했습니다.

## 사이트 점검 주기와 결과 확인하기

배포가 성공해도 한 시간 뒤의 상태는 달라질 수 있습니다. 서로 다른 곳에서 아래처럼 확인합니다.

| 어디에서 | 어떻게 확인하나요? | 한계 |
| --- | --- | --- |
| 서버 자체 | 매시 00분과 30분에 [점검 스크립트](../deploy/planner-uptime.sh)가 두 공개 주소에 접속하고 DB에 `SELECT 1`을 요청합니다. 인증서가 14일 넘게 남았는지도 확인합니다. | 결과는 서버의 작업 기록에 남습니다. 서버 전원이 꺼져 있는 동안에는 검사하거나 알릴 수 없습니다. |
| GitHub | UTC 기준 짝수 시각의 13분마다 [워크플로](https://github.com/strawberrysusu/smart-planner/actions/workflows/uptime.yml)가 실행을 시도합니다. 자정을 넘어 이어지는 10시간 구간마다 첫 예약에서만 기본 주소와 기존 주소를 점검합니다. | 예약 지연이나 누락으로 실제 간격은 달라질 수 있습니다. 이전 기록을 조회하지 못하면 경고를 남기고 점검합니다. |
| 운영자가 설정한 PC | 이 프로젝트의 기기 전용 Codex 예약이 30분 간격으로 공개 사이트의 첫 화면·로그인 전 응답·배포 결과·인증서를 확인합니다. | 해당 PC와 앱이 실행돼야 합니다. 서버를 다시 설치하거나 저장소를 내려받는 것만으로 이 예약이 생기지 않습니다. |

서버 점검이 실패하면 60초 뒤에 한 번 더 실행합니다. 잠깐의 배포 중단이었는지, 계속 오류가 나는지 두 기록을 함께 확인하세요. 원격 PC 점검과 서버 점검은 별도로 실행됩니다. 24시간 외부에서 지켜보며 장애 메일을 보내는 서비스까지 설정된 상태는 아닙니다.

### 앱 오류와 응답 시간 확인하기

서버에서 최근 한 시간의 앱 기록을 확인합니다.

```bash
sudo docker logs --since 1h smart-planner 2>&1 | grep planner_monitor
```

- `api`는 1분마다 직전 집계 이후 완료된 `/api/` 요청 수, 4xx와 5xx 건수, 평균·최장 처리 시간(ms)을 기록합니다. 요청이 없으면 모두 0입니다. 앱까지 도달하지 않은 요청은 포함하지 않습니다.
- `db`는 같은 시점의 Hikari 연결 수입니다. 사용 중(active), 유휴(idle), 전체(total), 상한(max), 연결 대기 스레드(waiting)를 봅니다. 대기가 계속되면 응답 시간과 5xx 증가 여부를 함께 확인하세요. `unavailable`은 풀 통계를 읽을 수 없다는 뜻입니다.
- `job_failure`는 예약 작업에서 예외가 발생하면 작업명과 예외 종류를 기록합니다. 일정 알림과 할 일 알림은 각각 집계합니다. 개별 메일 재시도는 기존 메일 로그에서 확인하세요.

앱 재시작 시 미집계 요청은 사라집니다. 예약 작업이 밀리면 집계 간격도 길어질 수 있습니다. 이 기록은 별도 알림을 보내지 않습니다.

### 이미 설치된 서버에서 확인하기

`ssh planner-aws`로 접속한 뒤 다음 명령을 차례로 실행합니다. 첫 줄에서 `NEXT`는 다음 예약, `LAST`는 최근 예약 실행 시각입니다. 두 번째 줄에서는 실제 점검 결과를 한국 시각으로 읽습니다.

```bash
systemctl list-timers planner-uptime.timer --no-pager
sudo env TZ=Asia/Seoul journalctl -u planner-uptime.service -n 30 --no-pager
```

서버와 GitHub 모두 첫 화면은 두 주소에서 확인합니다. 앱과 인증서는 같으므로 로그인 전 API 응답과 인증서 만료일은 기본 주소에서 확인합니다. 서버 점검이 정상이면 다음과 같이 표시됩니다.

```text
OK GET / 200 (pentask.duckdns.org)
OK GET / 200 (smart-planner.duckdns.org)
OK GET /api/auth/me 401 (pentask.duckdns.org)
OK MySQL
OK TLS > 14 days
```

401은 로그인하지 않은 요청을 거절했다는 뜻입니다. MySQL의 응답은 별도로 확인합니다. 간단한 숫자 조회가 성공해도 일정 저장과 모든 화면의 동작을 보장하지 않습니다. 실패하면 `FAIL` 뒤의 항목을 확인합니다.

### 서버를 다시 만들 때만 설치하기

기존 자동 배포는 실행 파일만 전달합니다. 아래 네 파일은 저장소에서 서버의 `/home/ubuntu/smart-planner`로 따로 복사합니다. 운영자 PC의 프로젝트 최상위 폴더에서 실행합니다.

```bash
scp deploy/planner-uptime.sh deploy/test-planner-uptime.sh deploy/systemd/planner-uptime.service deploy/systemd/planner-uptime.timer planner-aws:/home/ubuntu/smart-planner/
```

이제 서버에 접속해서 실행합니다. 먼저 명령의 응답을 흉내 내서 정상과 실패 사례를 확인합니다. 그다음 한 번은 실제 사이트와 DB를 읽습니다. 두 검사가 성공하고 설정 검사에 오류가 없어야 예약을 켭니다.

```bash
cd /home/ubuntu/smart-planner
bash test-planner-uptime.sh
bash planner-uptime.sh
sudo install -D -o root -g root -m 0755 planner-uptime.sh /usr/local/libexec/planner-uptime.sh
sudo systemd-analyze verify ./planner-uptime.service ./planner-uptime.timer
sudo install -o root -g root -m 0644 planner-uptime.service planner-uptime.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl start planner-uptime.service
sudo systemctl enable --now planner-uptime.timer
systemctl list-timers planner-uptime.timer --no-pager
```

점검 예약만 멈추려면 `sudo systemctl disable --now planner-uptime.timer`를 사용합니다. 배포·백업 타이머는 그대로 둡니다.

## 잘 안 될 때

| 보이는 것 | 볼 곳 |
|---|---|
| 브라우저에 502 | 앱 상자가 꺼졌거나 켜지는 중. `sudo docker ps` 와 `sudo docker logs --tail 100 smart-planner`. 자동 배포 중이면 20초쯤 뒤 돌아옴 |
| Actions 의 `3. 사이트 확인` ❌ "올라가지 않았습니다" | 새 버전이 켜지지 않아 서버가 되돌린 것. 서버의 `~/smart-planner/state/failed-start.log` 에 켜지지 않은 버전의 마지막 로그가 있음. 고친 커밋을 `main` 에 올림 |
| Actions 의 `3. 사이트 확인` ❌ "사이트를 멈춰 두었습니다" | 멈춤(hold). DB 를 지우기 전으로 되돌리지 못했거나 DB 를 바꾸는 도중에 끊긴 것. `tail -n 20 ~/smart-planner/state/auto-deploy.log` 끝에 적힌 대로 `bash restore-db.sh <백업 파일>` |
| Actions 의 `3. 사이트 확인` ❌ "서버가 적는 결과를 확인하지 못했습니다" | 사이트는 새 빌드인데 `/deploy-status.json` 이 이번 빌드의 `ok` 가 아님. `curl -s https://pentask.duckdns.org/deploy-status.json`, `ls -ld /var/www/planner-status`(ubuntu 가 쓸 수 있어야 함), `tail -n 30 ~/smart-planner/state/auto-deploy.log` |
| Actions 의 `3. 사이트 확인` ❌ "12분을 기다렸지만" | 자동 배포가 멈췄을 수 있음. `systemctl list-timers 'planner-*' --no-pager`, `journalctl -u planner-autodeploy.service -n 30 --no-pager`, `tail -n 30 ~/smart-planner/state/auto-deploy.log` |
| 앱 기록에 `Communications link failure` | DB 상자. `sudo docker ps` 에서 `smart-planner-mysql` 이 `(healthy)` 인지, 아니면 `sudo docker logs --tail 50 smart-planner-mysql` 을 보고 `cd ~/smart-planner && sudo docker compose up -d mysql` |
| 앱 기록에 `Access denied for user 'planner'` | `planner.env` 의 비밀번호와 DB 계정이 다름 → `bash create-db.sh` 를 다시 실행하고 `cd ~/smart-planner && sudo docker compose up -d --no-deps --force-recreate smart-planner` |
| 앱이 계속 다시 켜짐, `OOMKilled` | `sudo docker inspect -f '{{.State.OOMKilled}} {{.RestartCount}}' smart-planner`. 메모리 상한(512MB)에 걸린 것 → 사용자에게 알림. 상한만 올리면 DB 가 스왑으로 밀려나므로, 되풀이되면 서버를 2GB 로 키우는 것을 의논 |
| 로그인이 바로 풀림 | https 가 아닌 주소로 열었는지 확인. 운영에서는 쿠키에 `Secure` 가 있어서 http 로는 로그인이 유지되지 않습니다 |
| "로그인 시도가 너무 많습니다" | 앱: 같은 이메일로 5번 또는 같은 IP 에서 100번 틀림(15분 안, `LoginAttemptLimiter`). nginx: 같은 IP 에서 가입·로그인 요청이 1분에 60번(한꺼번에 30번 더)을 넘음(이때는 화면에 "요청을 처리하지 못했습니다"). 15분(nginx 는 1분) 기다리거나, 앱의 기록은 급하면 `cd ~/smart-planner && sudo docker compose restart smart-planner` 로 지워집니다(메모리에만 있음) |
| 메일 "사이트 살아 있나" 실패 | 그 실행을 열어 어느 줄이 실패했는지 봄. 첫 화면·API → 위 502 줄, DB → `Communications link failure` 줄, 인증서 → `sudo certbot renew --cert-name smart-planner.duckdns.org --dry-run` 과 `journalctl -u certbot.service -n 30 --no-pager` |
| 디스크가 참 | `df -h /`, `sudo du -sh /var/lib/docker ~/smart-planner/backups`. 쓰지 않는 이미지만 `sudo docker image prune` (볼륨은 건드리지 않음, 규칙 2) |
| 서버에 ssh 가 안 됨 | Lightsail 콘솔의 "Connect using SSH"(브라우저)로 들어가서 `~/.ssh/authorized_keys` 를 봄 |

## 옛 서버(vocamaster-aws) 정리 (2026-12-11 끝남)

2026-12-11 03:34 KST 에 옮긴 뒤, 같은 날 04:41~04:42 KST 에 서버 주인의 허락을 받고 옛 서버에 남아 있던 플래너의 것을 모두 지웠습니다. VocaMaster 백업 시간(04:30) 앞뒤 10분을 피했고, VocaMaster 의 규칙(nginx 는 백업 + `nginx -t` + reload 만, VocaMaster 상자는 다시 켜거나 멈추지 않기)을 따랐습니다.

| 지운 것 | 어떻게 |
|---|---|
| 멈춰 있던 `smart-planner` 상자 | `docker rm` (`-f` 없이). `prune` 은 쓰지 않음 |
| nginx `smart-planner` 사이트 | `sites-enabled` 링크를 지우고 `nginx -t` 통과 뒤 reload, 그다음 `sites-available` 파일도 지움. 지우기 전 파일은 옛 서버의 `/home/ubuntu/nginx-backup/smart-planner.<시각>.removed` |
| 인증서 `smart-planner.duckdns.org` | nginx 사이트를 지운 뒤에 `certbot delete` (먼저 지우면 사이트 파일이 없는 인증서를 가리켜 `nginx -t` 가 실패하므로 이 순서) |
| VocaMaster MySQL 안의 `smart_planner` DB 와 `planner` 계정 | `DROP DATABASE`, `DROP USER`. 앞뒤로 `vocamaster` DB 의 표 수(18개)가 같은 것을 확인 |
| `/home/ubuntu/smart-planner` 폴더 | 그 안의 백업 네 개(12/9 둘, 12/11 둘)는 먼저 새 서버의 `backups/` 로 옮기고 지문을 맞춰 봄 |

옛 DB 의 마지막 모습(03:34)은 새 서버의 `backups/smart_planner-20261211-033411.sql.gz` 입니다. 정리한 뒤 옛 서버에는 VocaMaster 상자 셋, nginx 사이트 `vocamaster` 하나(파일 지문 그대로), 인증서 `vocamaster-app.duckdns.org` 하나만 있고, nginx·cron·systemd 어디에도 플래너 이름이 남아 있지 않습니다. VocaMaster 주소는 단계마다 200 이었습니다. 옛 서버에 남긴 것은 nginx 백업 파일 하나와 이미지 `eclipse-temurin:17-jre`(쓰는 상자 없음, 지워도 됨) 뿐입니다.

## 완전히 내리기 (플래너 서버를 없앨 때)

1. 마지막 백업을 내 PC 로 내려받습니다(위 "백업").
2. Google 로그인을 사용했다면 승인된 JavaScript 원본에서 두 주소를 먼저 제거합니다. DuckDNS에서 `pentask`와 `smart-planner`를 정리합니다.
3. Lightsail 콘솔에서 인스턴스 `planner-prod` 를 지우고, **고정 IP `planner-ip` 도 Release** 합니다. 서버에 붙어 있지 않은 고정 IP 는 요금이 나갑니다.
4. 깃허브의 `.github/workflows/uptime.yml` 을 지웁니다(그대로 두면 예약 실행 때 실패 알림이 올 수 있습니다). `deploy.yml` 의 3단계도 계속 ❌ 가 되므로 지우거나 고칩니다. 릴리스 `live` 도 지웁니다.

## 기록

- 2026-12-09: 처음 배포. VocaMaster 서버(Lightsail 2GB)에 같이 올리고, VocaMaster 의 MySQL 안에 `smart_planner` DB 를 만들어 썼습니다.
- 2026-12-11: 플래너 전용 서버로 옮김. 옛 서버의 플래너를 멈추고 마지막 백업을 새 서버에 되돌려, 표 15개의 내용 지문(`CHECKSUM TABLE`)이 두 서버에서 모두 같은 것을 확인했습니다. 독립 점검 다섯 갈래(바깥에 열린 것, 서버 잠금, VocaMaster 와의 분리, 오래 굴릴 때, 문서)에서 나온 것을 고쳤습니다: `;` 로 요청 수 제한을 건너뛰던 것, 매일 백업이 없던 것, `restore-db.sh` 가 되돌릴 파일을 지울 수 있던 것, MySQL 상자의 제한, 밀린 커널 업데이트와 자동 재시작, VocaMaster 와 같은 ssh 열쇠, 컨테이너의 메타데이터 주소, 인증서 갱신 연습. 새 커널로 다시 켜서 상자 둘·nginx·차단 규칙이 스스로 올라오는 것, 망가진 jar 를 넣으면 22초 만에 이전 버전으로 돌아오는 것, 첫 자동 배포(`079303d`, 합친 뒤 약 6분)를 확인했습니다. 같은 날 04:41~04:42 에 옛 서버의 플래너 흔적(상자·nginx 사이트·인증서·DB 와 계정·폴더)을 모두 지웠습니다(위 "옛 서버 정리"). 이어서 PR 테스트에 화면 빌드 확인을 더했고(#10), 깃허브에 main 강제 덮어쓰기·삭제 막는 규칙과 비밀값 푸시 막기를 켰습니다. 팀원이 표의 구조까지 스스로 바꿀 수 있게 "DB 새로 만들기" 스위치를 더했습니다(#11): 망가진 빌드에 스위치를 걸어 보니 24초 만에 이전 버전과 이전 데이터(표 15개의 내용 지문이 모두 같음)로 돌아왔습니다.
