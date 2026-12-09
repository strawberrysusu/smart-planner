# 배포 순서서 (smart-planner.duckdns.org)

스마트 플래너를 VocaMaster가 돌고 있는 운영 서버(AWS Lightsail, 2GB) 한 대에 같이 올리는 순서입니다. 명령은 그대로 복사해서 씁니다. 왜 이렇게 했는지는 [팀원용 설명 07번](explain/07-deploy.md)에 있습니다.

## 한눈에

```
브라우저 ──https──▶ nginx (서버에 직접 설치, 80·443)
                     ├─ vocamaster-app.duckdns.org ──▶ 127.0.0.1:8080  VocaMaster 앱 컨테이너 (그대로)
                     ├─ smart-planner.duckdns.org ───▶ 127.0.0.1:8090  smart-planner 컨테이너 (새로)
                     └─ 그 밖의 이름·IP 직접 접속 ──▶ 거절 (VocaMaster 파일의 기본 블록, 그대로)

smart-planner 컨테이너 ──도커 네트워크 vocamaster-aws_default──▶ vocamaster-aws-mysql-1 안의 smart_planner DB (새로)
```

| 무엇 | 어디 |
|---|---|
| 서버 접속 | 내 PC에서 `ssh vocamaster-aws` |
| 플래너 폴더 | `/home/ubuntu/smart-planner` (`compose.yml`, `planner.env`, `create-db.sh`, `backup-db.sh`, `restore-db.sh`, `app/`, `backups/`, `nginx/`) |
| DB 백업·되돌리기 | `bash backup-db.sh` (끝까지 된 것만 `backups/`에 최근 10개), `bash restore-db.sh <파일>` (사용자에게 묻고 나서만) |
| 실행 중인 jar | `/home/ubuntu/smart-planner/app/smart-planner.jar` (바로 전 것은 `smart-planner.jar.prev`) |
| 비밀값 | `/home/ubuntu/smart-planner/planner.env` (chmod 600, 서버에만) |
| 컨테이너 | `smart-planner` (이미지 `eclipse-temurin:17-jre`, 메모리 상한 512MB, 127.0.0.1:8090) |
| DB | VocaMaster MySQL 컨테이너 안의 `smart_planner` DB, 계정 `planner` |
| nginx 파일 | `/etc/nginx/sites-available/smart-planner` (→ `sites-enabled`에 링크) |
| 인증서 | `/etc/letsencrypt/live/smart-planner.duckdns.org/` (certbot, nginx 방식, 갱신 때 nginx reload) |

## VocaMaster를 지키는 규칙

이 문서의 명령은 VocaMaster를 멈추지 않습니다. 아래를 지킵니다.

1. `docker compose`는 `/home/ubuntu/smart-planner` 폴더 안에서만 실행합니다. 이 폴더의 compose는 이름이 `smart-planner`라서 VocaMaster 컨테이너를 건드리지 않습니다. `/home/ubuntu/vocamaster-aws`에서는 아무것도 실행하지 않습니다.
2. VocaMaster 컨테이너(`vocamaster-aws-app-1`, `vocamaster-aws-mysql-1`, `vocamaster-aws-redis-1`)를 다시 켜거나 멈추지 않습니다. MySQL 컨테이너에는 `exec`로 SQL만 넣습니다.
3. nginx는 바꾸기 전에 백업하고, `sudo nginx -t`가 경고 없이 통과할 때만 `sudo systemctl reload nginx`를 합니다. `restart`는 쓰지 않습니다. 사람이 VocaMaster 파일(`/etc/nginx/sites-enabled/vocamaster`)과 `/etc/nginx/nginx.conf`를 고치지 않습니다(certbot이 인증서를 받거나 갱신하는 동안 확인용 줄을 잠깐 넣었다가 스스로 되돌리는 것은 예외). **`nginx -t`가 실패한 채로 서버를 떠나지 않습니다.** 그 상태로 두면 VocaMaster 인증서 갱신과 다음 nginx 재시작이 실패합니다.
4. certbot은 언제나 `-d smart-planner.duckdns.org` 또는 `--cert-name smart-planner.duckdns.org`를 붙여서 씁니다. 이름 없는 `certbot --nginx`는 VocaMaster 파일까지 고칠 수 있으므로 쓰지 않습니다.
5. 무언가를 바꾼 뒤에는 VocaMaster 주소가 그대로 200인지 봅니다(아래 "VocaMaster 확인").
6. 플래너 컨테이너에는 상한이 걸려 있습니다(`deploy/compose.yml`): CPU 코어 반 개, 메모리 512MB(스왑 없음), 서버 메모리가 모자라면 VocaMaster보다 먼저 꺼짐, 읽기 전용 파일. nginx는 가입·로그인 요청을 주소마다 1분에 60번(한꺼번에 30번 더)까지만 넘깁니다. 그래도 `free -m`의 available이 250MB 밑으로 떨어지면 플래너를 멈추고(`cd ~/smart-planner && sudo -n docker compose stop`) 상황을 알립니다.
7. VocaMaster 백업이 도는 04:30 KST 앞뒤 10분과, 사용자의 면접 당일·직전에는 배포하지 않습니다.
8. 비밀번호·IP·백업 내용은 채팅에 출력하지 않습니다. 아래 명령은 비밀값을 화면에 내지 않게 짜여 있습니다.

VocaMaster 확인 (서버 안에서, 바꾼 뒤마다):

```bash
curl -sS -o /dev/null -w 'vocamaster %{http_code}\n' --resolve vocamaster-app.duckdns.org:443:127.0.0.1 https://vocamaster-app.duckdns.org/app/
```

`vocamaster 200`이 나오면 됩니다. 서버 안에서 `https://127.0.0.1`로 직접 부르면 VocaMaster의 "모르는 이름 거절" 규칙 때문에 실패하는 것이 정상이라 `--resolve`를 씁니다.

## 처음 한 번

### 0단계. 점검 (읽기만 함)

서버에서:

```bash
free -m
df -h /
sudo -n docker ps --format '{{.Names}}\t{{.Status}}'
sudo -n docker network ls --format '{{.Name}}' | grep vocamaster
sudo ss -ltnH '( sport = :8090 )'
sudo -n docker exec vocamaster-aws-mysql-1 sh -c 'env | cut -d= -f1 | sort' | grep -i mysql
getent ahosts smart-planner.duckdns.org
ls -l /etc/nginx/sites-enabled/
sudo grep -n -E 'listen|server_name|ssl_reject_handshake|include' /etc/nginx/sites-enabled/vocamaster
grep -n -E 'sites-enabled|conf.d|server_tokens' /etc/nginx/nginx.conf
ls -l /etc/letsencrypt/options-ssl-nginx.conf /etc/letsencrypt/ssl-dhparams.pem
nginx -v
```

이렇게 나와야 다음으로 갑니다.

| 확인 | 기대 |
|---|---|
| `free -m` | available 700MB 이상 (플래너가 260MB쯤 씁니다) |
| `df -h /` | 남은 공간 5GB 이상. VocaMaster의 매일 백업과 자동 배포는 남은 공간이 2GB 밑이면 멈추므로, 플래너(이미지 약 430MB, jar 여러 벌, 백업)를 더해도 2GB 위에 넉넉히 남아야 합니다 |
| 도커 네트워크 | `vocamaster-aws_default` 가 있음 |
| `ss ... :8090` | 아무것도 안 나옴 (8090이 비어 있음) |
| MySQL 환경변수 이름 | `MYSQL_ROOT_PASSWORD` 가 있음 (값은 안 나옵니다). 이름이 다르면 `create-db.sh`의 그 이름을 바꿉니다 |
| `getent ahosts` | 이 서버의 고정 IPv4만 나옴. IPv6 주소가 같이 나오면 `smart-planner.conf`의 `[::]` 줄을 VocaMaster 파일의 listen 줄 모양에 맞춰 풉니다 |
| VocaMaster 파일의 listen | 443은 `listen 443 ssl http2 default_server;`와 `listen 443 ssl http2;`, 80은 `listen 80 default_server;`와 `listen 80;`. 443 줄 모양이 다르면 `smart-planner.conf`의 `listen 443 ssl http2;`를 그 모양(default_server 빼고)에 맞춥니다 |
| `nginx.conf` | `include /etc/nginx/sites-enabled/*;` 가 있음 |
| letsencrypt 파일 두 개 | 둘 다 있음 (VocaMaster 인증서 때 certbot이 만든 것) |
| `nginx -v` | 1.24.x (1.25.1 이상이면 `listen ... http2` 대신 `http2 on;`을 쓰도록 바꿔야 합니다) |

그리고 VocaMaster 확인을 한 번 해서 지금 200인지 봐 둡니다.

### 1단계. 폴더

서버에서:

```bash
mkdir -p ~/smart-planner/app ~/smart-planner/backups ~/smart-planner/nginx
chmod 700 ~/smart-planner
```

### 2단계. 파일 올리기와 환경변수 파일

내 PC의 PowerShell에서 (저장소 폴더 `C:\Dev\smart-planner`):

```powershell
scp deploy\compose.yml deploy\planner.env.example deploy\create-db.sh deploy\backup-db.sh deploy\restore-db.sh vocamaster-aws:smart-planner/
```

```powershell
scp deploy\nginx\smart-planner.http-only.conf deploy\nginx\smart-planner.conf vocamaster-aws:smart-planner/nginx/
```

서버에서 환경변수 파일을 만들고, DB 비밀번호를 새로 만들어 바로 파일에 넣습니다. 비밀번호는 화면에 나오지 않습니다.

```bash
cd ~/smart-planner
if [ -e planner.env ]; then
  echo "planner.env 가 이미 있습니다. 비밀번호를 바꾸지 않고 그대로 둡니다."
else
  cp planner.env.example planner.env
  chmod 600 planner.env
  sed -i "s/^SPRING_DATASOURCE_PASSWORD=.*/SPRING_DATASOURCE_PASSWORD=$(openssl rand -hex 24)/" planner.env
fi
grep -c '^SPRING_DATASOURCE_PASSWORD=[0-9a-f]\{48\}$' planner.env
ls -l planner.env
```

`1`과 `-rw-------`가 나오면 됩니다. 이 단계를 다시 해도 이미 있는 `planner.env`는 덮어쓰지 않습니다(비밀번호가 바뀌면 DB 계정과 달라져서 앱이 켜지지 못합니다). 메일 알림을 켤 때만 `nano planner.env`로 아래쪽 메일 줄을 채웁니다(지금은 꺼 둔 채로 시작). `planner.env`를 고친 뒤에는 `cd ~/smart-planner && sudo -n docker compose up -d`로 컨테이너를 새로 만들어야 새 값이 들어갑니다(`restart`는 예전 값을 그대로 씁니다).

메일을 켜기 전에 알아 둘 것: 가입할 때 이메일이 정말 그 사람 것인지 확인하지 않습니다. 누가 남의 주소로 가입하고 설정에서 이메일 알림을 켜면, 그 주소로 일정 제목과 시간이 갑니다. 그래서 메일 보내기(`PLANNER_MAIL_ENABLED=true`)는 팀이 직접 관리하는 주소로 가입한 계정만 쓰는 동안(발표·시연)만 켜고, 처음 보는 사람이 가입할 수 있게 공개할 때는 끄거나 이메일 확인 기능을 먼저 만듭니다.

### 3단계. DB와 전용 계정

서버에서:

```bash
cd ~/smart-planner
bash create-db.sh
```

기대하는 출력:

```
DB 있음: smart_planner / utf8mb4 / utf8mb4_0900_ai_ci
GRANT USAGE ON *.* TO `planner`@`%`
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, REFERENCES, INDEX, ALTER ON `smart_planner`.* TO `planner`@`%`
끝: smart_planner DB 와 planner 계정을 확인했습니다.
```

MySQL 관리자 비밀번호는 MySQL 컨테이너 안의 환경변수를 컨테이너 안에서 바로 쓰고, planner 비밀번호는 `planner.env`에서 읽어 파이프로 넘깁니다. 다시 실행해도 표는 지우지 않고 계정 비밀번호만 `planner.env` 값으로 다시 맞춥니다. VocaMaster DB(`vocamaster`)는 건드리지 않습니다.

### 4단계. jar 만들어 올리기

내 PC의 PowerShell에서. `npm run dev`가 켜져 있으면 먼저 끕니다(`npm ci`가 `node_modules`를 다시 깔 때 Windows가 파일을 잡고 있으면 실패합니다). 먼저 `git status --short`가 비어 있는지 봅니다. 커밋하지 않은 변경이 있으면 그것까지 jar에 들어갑니다.

```powershell
git status --short; git log --oneline -1
```

```powershell
.\gradlew.bat test bootJar
```

메뉴의 "단어 학습" 링크를 보이게 하려면 이 명령 전에 `frontend/.env.production.local`에 `VITE_VOCA_URL=https://단어-사이트-주소` 한 줄을 적어 둡니다(깃허브에 올라가지 않는 파일). 없으면 링크 없이 빌드됩니다. 자세한 것은 `docs/explain/11-goals.md`.

```powershell
scp build\libs\smart-planner.jar vocamaster-aws:smart-planner/app/smart-planner.jar
```

`build\libs\smart-planner.jar` 하나에 화면까지 들어 있습니다(약 54MB). 올라간 파일이 깨지지 않았는지 두 쪽의 지문(sha256)을 비교합니다.

```powershell
(Get-FileHash build\libs\smart-planner.jar -Algorithm SHA256).Hash.ToLower()
```

```bash
sha256sum ~/smart-planner/app/smart-planner.jar
```

두 값이 같아야 다음으로 갑니다. 어느 커밋을 올렸는지(`git log --oneline -1`의 앞 7자리)도 적어 둡니다.

### 5단계. 컨테이너 켜기

서버에서:

```bash
cd ~/smart-planner
sudo -n docker compose config --quiet && echo config-ok
sudo -n docker compose pull
sudo -n docker compose up -d
for i in $(seq 1 60); do curl -fsS -o /dev/null http://127.0.0.1:8090/ && { echo UP; break; }; sleep 2; done
curl -fsS -o /dev/null http://127.0.0.1:8090/ || echo "NOT UP: sudo -n docker logs --tail 100 smart-planner 를 보세요"
sudo -n docker logs smart-planner 2>&1 | grep -E 'profile is active|JVM 기본 시간대|DB 모양 확인|Started|WARN|ERROR'
sudo -n docker exec smart-planner getent hosts mysql
sudo -n docker inspect smart-planner --format 'cpu={{.HostConfig.NanoCpus}} mem={{.HostConfig.Memory}} swap={{.HostConfig.MemorySwap}} oom={{.HostConfig.OomScoreAdj}} readonly={{.HostConfig.ReadonlyRootfs}}'
sudo -n docker stats --no-stream --format '{{.Name}} {{.MemUsage}}' smart-planner vocamaster-aws-app-1 vocamaster-aws-mysql-1
free -m
```

기대: `config-ok`, `UP`(CPU를 반 개만 쓰므로 30~60초쯤), 로그에 `"prod"`, `JVM 기본 시간대: Asia/Seoul`, `DB 모양 확인: ... 모두 있습니다.`(ERROR 로 "DB 에 없는 것"이 나오면 멈추고 그 이름을 봅니다. ddl-auto 가 표·열·색인을 만들지 못한 것입니다), `Started SmartPlannerApplication`, 상한 줄은 `cpu=500000000 mem=536870912 swap=536870912 oom=1000 readonly=true`. `NOT UP`이 나오면 멈추고 로그를 봅니다. `WARN`은 톰캣의 `Creation of SecureRandom instance ... took [...] milliseconds` 한 줄이 첫 로그인 때 나올 수 있고 괜찮습니다. 그 밖의 `WARN`·`ERROR`가 있으면 멈추고 봅니다. `getent hosts mysql`은 MySQL 컨테이너 주소 한 줄, 메모리는 300MB 안팎. 이어서 VocaMaster 확인.

화면·API·머리글을 서버 안에서 봅니다.

```bash
curl -sS -D - -o /dev/null http://127.0.0.1:8090/ | grep -iE '^HTTP|x-frame|content-security|cache-control'
curl -sS http://127.0.0.1:8090/api/auth/me; echo
```

`HTTP/1.1 200`, `X-Frame-Options: DENY`, `Content-Security-Policy: ...`, `Cache-Control: no-cache`, 그리고 `{"message":"로그인이 필요합니다."}`가 나오면 됩니다.

### 6단계. nginx 80번 열기 (인증서 받기 전)

서버에서. 먼저 지금 nginx 설정을 백업합니다.

```bash
sudo mkdir -p /home/ubuntu/nginx-backup
STAMP=$(TZ=Asia/Seoul date +%Y%m%d-%H%M%S)
sudo cp -pL /etc/nginx/sites-enabled/vocamaster /home/ubuntu/nginx-backup/vocamaster.$STAMP.before-smart-planner
sudo sha256sum /etc/nginx/sites-enabled/vocamaster
```

해시를 적어 둡니다(끝까지 같아야 합니다). 그리고 80번만 있는 파일을 놓습니다.

```bash
sudo cp ~/smart-planner/nginx/smart-planner.http-only.conf /etc/nginx/sites-available/smart-planner
sudo ln -s /etc/nginx/sites-available/smart-planner /etc/nginx/sites-enabled/smart-planner
sudo nginx -t
```

`syntax is ok`와 `test is successful`이 나오고 `[warn]`이 없을 때만:

```bash
sudo systemctl reload nginx
sleep 3
curl -sS -D - -o /dev/null -H 'Host: smart-planner.duckdns.org' http://127.0.0.1/ | grep -E 'HTTP|Location'
curl -sS -o /dev/null -H 'Host: other.example' http://127.0.0.1/; echo "unknown host curl exit $?"
```

기대: `301`과 `Location: https://smart-planner.duckdns.org/`, 모르는 이름은 `curl exit 52`(VocaMaster 기본 블록의 444, 그대로). 이어서 VocaMaster 확인.

`nginx -t`가 실패하면 링크를 지우고(`sudo rm /etc/nginx/sites-enabled/smart-planner`) 다시 `sudo nginx -t`로 원래대로 돌아왔는지 봅니다. reload 전이라 VocaMaster는 영향이 없습니다.

### 7단계. 인증서 받기

서버에서:

```bash
sudo certbot certonly --nginx -d smart-planner.duckdns.org --deploy-hook "systemctl reload nginx" --non-interactive
sudo certbot certificates --cert-name smart-planner.duckdns.org
sudo grep -E 'authenticator|installer|renew_hook' /etc/letsencrypt/renewal/smart-planner.duckdns.org.conf
sudo certbot renew --cert-name smart-planner.duckdns.org --dry-run
```

`certonly`는 인증서만 받고 nginx 파일을 고치지 않습니다. 받는 동안 certbot이 6단계의 80번 블록에 확인 주소를 잠깐 끼웠다가 뺍니다(그때 nginx reload가 두 번 일어납니다). 기대: `Successfully received certificate`, 만료일이 약 90일 뒤, 갱신 설정에 `authenticator = nginx`, `renew_hook = systemctl reload nginx`, dry-run이 `Congratulations, all simulated renewals succeeded`. 갱신 때 nginx를 reload해야 새 인증서가 쓰이므로 `--deploy-hook`을 꼭 붙입니다.

`--non-interactive`라서 certbot은 무엇을 묻지 않고, 할 수 없으면 실패로 끝납니다. 첫 줄의 certbot이 0이 아닌 값으로 끝나면(바로 뒤에 `echo $?`) 더 하지 말고 8단계로 가지 않습니다. 이메일·약관 때문에 실패했다면(이 서버의 certbot 계정이 없다는 뜻) 사용자에게 묻습니다. 약관 동의는 사용자가 정합니다.

### 8단계. nginx 443번 켜기

서버에서. 먼저 7단계의 인증서가 정말 있는지 봅니다. `cert-ok`가 나올 때만 다음으로 갑니다.

```bash
sudo test -s /etc/letsencrypt/live/smart-planner.duckdns.org/fullchain.pem && echo cert-ok
```

443 파일로 바꾸고 바로 시험합니다. 시험이 실패하면 그 자리에서 80번만 있던 파일로 되돌리고 다시 시험합니다(실패한 파일을 남겨 두지 않습니다, 규칙 3).

```bash
sudo cp ~/smart-planner/nginx/smart-planner.conf /etc/nginx/sites-available/smart-planner
if sudo nginx -t; then echo TEST-OK; else sudo cp ~/smart-planner/nginx/smart-planner.http-only.conf /etc/nginx/sites-available/smart-planner; sudo nginx -t && echo "되돌림: 80번만 있는 파일로 돌아왔습니다"; fi
```

`TEST-OK`가 나오고 `[warn]`이 없으면:

```bash
sudo systemctl reload nginx
sleep 3
RES="--resolve smart-planner.duckdns.org:443:127.0.0.1"
curl -sS $RES -D - -o /dev/null https://smart-planner.duckdns.org/ | grep -iE '^HTTP|strict-transport|x-frame|x-content|referrer|content-security|cache-control'
curl -sS $RES https://smart-planner.duckdns.org/api/auth/me; echo
curl -sS $RES -D - -o /dev/null https://smart-planner.duckdns.org/api/auth/me | cut -d: -f1 | sort | uniq -c | grep -iE 'strict|frame|content-type-options|referrer|security-policy'
curl -sS -D - -o /dev/null -H 'Host: smart-planner.duckdns.org' http://127.0.0.1/abc?x=1 | grep -E 'HTTP|Location'
curl -sk -o /dev/null https://127.0.0.1/; echo "ip direct curl exit $?"
for i in $(seq 1 40); do curl -sS $RES -o /dev/null -w '%{http_code}\n' -X POST -H 'X-Requested-With: fetch' -H 'Content-Type: application/json' -d '{}' https://smart-planner.duckdns.org/api/auth/signup; done | sort | uniq -c
sudo sha256sum /etc/nginx/sites-enabled/vocamaster
```

기대:

| 확인 | 기대 |
|---|---|
| `/` | `HTTP/2 200` (또는 1.1), `Strict-Transport-Security: max-age=31536000`, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `Content-Security-Policy: default-src 'self'; ...`, `Cache-Control: no-cache` |
| `/api/auth/me` | `{"message":"로그인이 필요합니다."}` |
| 머리글 줄 수 | 다섯 가지 모두 `1` (두 줄이면 nginx 어딘가의 `add_header`가 겹친 것) |
| 80번 | `301`, `Location: https://smart-planner.duckdns.org/abc?x=1` |
| IP 직접 | `curl exit 35` (TLS 거절, 그대로) |
| 가입 40번 연속 | `400`이 31번쯤, 나머지는 `429` (nginx의 요청 수 제한. 빈 내용이라 계정은 생기지 않고 비밀번호 계산도 없습니다) |
| VocaMaster 파일 해시 | 6단계에서 적은 값과 같음 |

이어서 VocaMaster 확인. 마지막으로 내 PC 브라우저에서 `https://smart-planner.duckdns.org`를 열어 로그인 화면이 뜨는지 봅니다(이 PC는 보안 프로그램이 80번을 가로채므로 80번 확인은 서버 안에서 한 것을 믿습니다).

### 9단계. 첫 사용

사용자가 브라우저에서 가입 → 설문 → 캘린더를 해 봅니다. 시험 계정을 만들었으면 끝나고 지웁니다(아래 "시험 계정 지우기").

## 새 버전 올리기

내 PC의 PowerShell에서:

```powershell
.\gradlew.bat test bootJar
```

```powershell
scp build\libs\smart-planner.jar vocamaster-aws:smart-planner/app/smart-planner.jar.new
```

올린 파일의 지문을 4단계처럼 비교합니다(PC `Get-FileHash`, 서버 `sha256sum ~/smart-planner/app/smart-planner.jar.new`). 같을 때만 다음으로 갑니다.

서버에서 DB를 백업하고, 백업이 끝까지 됐는지 확인한 다음에만 jar를 바꾸고 컨테이너를 다시 켭니다. 다시 켜는 30~60초는 플래너만 502가 납니다(VocaMaster는 그대로).

```bash
cd ~/smart-planner && bash backup-db.sh
```

`BACKUP-OK backups/smart_planner-….sql.gz`가 나와야 다음으로 갑니다(`BACKUP-FAILED`면 jar를 바꾸지 않습니다). `backup-db.sh`는 백업을 `.part` 이름으로 쓰고, 끝까지 됐는지(마지막 줄 `Dump completed`, users 표) 검사를 통과해야 정식 이름을 붙입니다. 실패한 백업은 남기지 않고, 정식 이름의 백업만 최근 10개를 남깁니다.

```bash
cd ~/smart-planner/app && cp -p smart-planner.jar smart-planner.jar.prev && mv smart-planner.jar.new smart-planner.jar && cd ..
sudo -n docker compose restart smart-planner
sleep 5
for i in $(seq 1 60); do curl -fsS -o /dev/null http://127.0.0.1:8090/ && { echo UP; break; }; sleep 2; done
curl -fsS -o /dev/null http://127.0.0.1:8090/ || echo "NOT UP: 아래 되돌리기를 하세요"
sudo -n docker logs --since 3m smart-planner 2>&1 | grep -E 'JVM 기본 시간대|DB 모양 확인|Started|WARN|ERROR'
```

`mv`는 파일 이름만 바꾸므로, 다시 켜기 전까지 돌고 있는 프로그램은 옛 파일을 그대로 씁니다. `UP`과 `Started`가 나오면 끝입니다. 이어서 VocaMaster 확인.

`deploy/` 안의 스크립트(`backup-db.sh`, `restore-db.sh`, `create-db.sh`)나 `compose.yml`을 고친 버전이면 jar와 함께 서버로 다시 올립니다(2단계의 `scp` 줄). `compose.yml`이 바뀌었으면 `restart` 대신 `sudo -n docker compose up -d`로 컨테이너를 새로 만듭니다.

## 되돌리기

새 버전이 이상하면 바로 전 jar로 돌아갑니다.

```bash
cd ~/smart-planner/app
mv smart-planner.jar smart-planner.jar.bad
cp smart-planner.jar.prev smart-planner.jar
cd ..
sudo -n docker compose restart smart-planner
sleep 5
for i in $(seq 1 60); do curl -fsS -o /dev/null http://127.0.0.1:8090/ && { echo UP; break; }; sleep 2; done
curl -fsS -o /dev/null http://127.0.0.1:8090/ || echo "NOT UP"
```

여기서는 `cp`에 `-p`를 붙이지 않습니다. 붙이면 jar 시각이 옛날로 돌아가는데, 화면 파일의 "마지막 수정 시각"이 jar 시각을 따라가서 브라우저가 새 버전 화면을 계속 쓸 수 있습니다.

DB는 되돌리지 않습니다. 새 버전이 표나 열을 더했어도 옛 버전은 그것을 쓰지 않을 뿐 그대로 돕니다(새 열은 NULL 허용으로 만든다는 규칙 덕분. NOT NULL 열을 더한 버전에서 되돌리면 옛 버전의 저장이 실패하므로 그 규칙을 꼭 지킵니다).

데이터까지 되돌려야 하면 **사용자에게 먼저 묻고**(백업 뒤에 들어온 데이터는 모두 사라집니다) `restore-db.sh`로만 되돌립니다.

```bash
cd ~/smart-planner && ls -1t backups/
```

```bash
cd ~/smart-planner && bash restore-db.sh backups/<되돌릴 파일>.sql.gz
```

`restore-db.sh`가 하는 일과 까닭:

1. 백업 파일이 끝까지 된 것인지 봅니다. 아니면 아무것도 바꾸지 않고 멈춥니다.
2. 플래너를 멈춥니다. 켜 둔 채로 되돌리면, 되돌리기 전에 만들어진 계정의 로그인이 남아서 같은 번호를 다시 받은 새 계정으로 쓰일 수 있습니다. 다시 켜면 메모리에 있던 로그인은 모두 풀립니다.
3. 지금 DB를 먼저 백업합니다(되돌리기가 잘못이었을 때 돌아올 곳). 이 백업이 실패하면 아무것도 바꾸지 않고 플래너를 다시 켭니다.
4. `smart_planner` DB를 지우고 빈 DB로 다시 만든 뒤 백업을 읽어 들입니다. 기존 DB 위에 그냥 읽으면 백업 뒤에 생긴 표(목표·면접 등)가 남아서, 예전 회원 번호를 다시 받은 새 회원에게 남의 데이터가 붙을 수 있기 때문입니다.
5. users 표가 있는지 확인한 다음에만 플래너를 켭니다. 4·5단계에서 실패하면 플래너는 멈춘 채로 두고 까닭을 찍습니다. 그때는 3단계에서 만든 백업으로 같은 명령을 다시 실행합니다.

끝에 `RESTORE-OK`가 나오면 됩니다. 이어서 VocaMaster 확인. (내 PC의 MySQL 8.0.46 컨테이너에서 연습함: 백업 뒤 만든 표·회원이 사라짐, 잘린 파일·없는 파일은 거절, 30만 줄 백업도 통과, planner 계정 권한 그대로)

nginx를 되돌릴 때는 링크만 지우면 VocaMaster만 있던 때와 같아집니다.

```bash
sudo rm /etc/nginx/sites-enabled/smart-planner
sudo nginx -t && sudo systemctl reload nginx
```

이렇게 링크만 지운 채로 오래 둘 거라면, 사용자에게 물은 뒤 인증서도 지웁니다(`sudo certbot delete --cert-name smart-planner.duckdns.org`). 남겨 두면 두 달마다 갱신할 때 certbot이 우리 블록을 못 찾아 VocaMaster 기본 블록을 잠깐 고쳐서 확인합니다.

## 확인 명령

```bash
sudo -n docker ps --filter name=smart-planner --format '{{.Names}}\t{{.Status}}'
sudo -n docker logs --tail 100 smart-planner
sudo -n docker logs smart-planner 2>&1 | grep -E 'WARN|ERROR' | tail -20
sudo -n docker stats --no-stream --format '{{.Name}} {{.MemUsage}} {{.CPUPerc}}' smart-planner vocamaster-aws-app-1 vocamaster-aws-mysql-1 vocamaster-aws-redis-1
free -m
sudo -n docker exec vocamaster-aws-mysql-1 sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -e "SHOW TABLES FROM smart_planner; SELECT COUNT(*) FROM smart_planner.users;"'
sudo certbot certificates --cert-name smart-planner.duckdns.org
```

컨테이너 상태에 `(healthy)`가 붙어 있으면 8080에서 연결을 받고 있다는 뜻입니다. 로그 시각은 한국 시간입니다.

시험 계정 지우기 (이메일을 바꿔서):

```bash
sudo -n docker exec -i vocamaster-aws-mysql-1 sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot smart_planner' <<'SQL'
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

## 잘 안 될 때

| 보이는 것 | 볼 곳 |
|---|---|
| 브라우저에 502 | 컨테이너가 꺼졌거나 켜지는 중. `sudo -n docker ps`와 `sudo -n docker logs --tail 100 smart-planner` |
| 로그에 `Communications link failure` | DB 주소. `sudo -n docker exec smart-planner getent hosts mysql`이 비면 컨테이너가 VocaMaster 네트워크에 없는 것 → `cd ~/smart-planner && sudo -n docker compose up -d --force-recreate` |
| 로그에 `Access denied for user 'planner'` | `planner.env`의 비밀번호와 DB 계정이 다름 → `bash create-db.sh`를 다시 실행하고(DB 계정을 `planner.env` 값으로 맞춤) `cd ~/smart-planner && sudo -n docker compose up -d --force-recreate smart-planner`(컨테이너를 새로 만들어야 `planner.env`의 지금 값을 읽습니다. `restart`는 만들 때의 예전 값을 그대로 씁니다) |
| 컨테이너가 계속 다시 켜짐, `OOMKilled` | `sudo -n docker inspect smart-planner --format '{{.State.OOMKilled}}'`. 메모리 상한(512m)에 걸린 것 → 사용자에게 알리고 상한을 정함. 다시 켜지기를 되풀이하면 먼저 `sudo -n docker compose stop`(CPU는 반 개로 묶여 있지만 계속 쓰므로) |
| 로그인이 바로 풀림 | https가 아닌 주소로 열었는지 확인. 운영에서는 쿠키에 `Secure`가 있어서 http로는 로그인이 유지되지 않습니다 |
| "로그인 시도가 너무 많습니다" | 앱: 같은 이메일로 5번 또는 같은 IP에서 100번 틀림(15분 안, `LoginAttemptLimiter`). nginx: 같은 IP에서 가입·로그인 요청이 1분에 60번(한꺼번에 30번 더)을 넘음(이때는 화면에 "요청을 처리하지 못했습니다"). 15분(nginx는 1분) 기다리거나, 앱의 기록은 급하면 `sudo -n docker compose restart smart-planner`로 지워집니다(메모리에만 있음). 학원처럼 한 IP를 여럿이 쓰는데 자주 걸리면 숫자를 바꾸기 전에 사용자에게 알립니다 |

VocaMaster 쪽에서 `docker compose down`을 해야 하는 날이 와도 플래너를 먼저 멈추지 않습니다. 플래너가 붙어 있는 동안에는 네트워크가 지워지지 않고 그대로 남아서, VocaMaster를 다시 올리면 같은 네트워크에 다시 붙습니다. 혹시 네트워크가 새로 만들어져서 플래너가 켜지지 않으면(`network ... not found`) `cd ~/smart-planner && sudo -n docker compose up -d --force-recreate`로 컨테이너를 새 네트워크에 다시 만듭니다.

## 완전히 내리기

```bash
cd ~/smart-planner && sudo -n docker compose down
sudo rm /etc/nginx/sites-enabled/smart-planner
sudo nginx -t && sudo systemctl reload nginx
```

`compose down`은 플래너 컨테이너만 지우고, 빌려 쓴 네트워크(`external`)는 지우지 않습니다. DB와 인증서는 남습니다. 지우려면 사용자에게 묻고 `DROP DATABASE smart_planner; DROP USER 'planner'@'%';`와 `sudo certbot delete --cert-name smart-planner.duckdns.org`.

## 이 문서가 가정한 것

이 문서는 처음에 서버에 접속하지 않고, 서버를 똑같이 흉내 낸 내 PC의 Docker(MySQL 8.0.46, 같은 이름의 네트워크와 컨테이너, nginx 1.24 + VocaMaster v3의 거절 규칙을 옮겨 적은 블록)에서 0·3·5·6·8단계와 새 버전·되돌리기·백업을 실제로 돌려 보고 썼습니다. 아래 가정은 2026-12-09 새벽 첫 배포의 0단계에서 서버에서 확인했습니다(모두 맞았음: MySQL 컨테이너 이름·`MYSQL_ROOT_PASSWORD`·별칭 `mysql`, listen 줄 모양, letsencrypt 파일 두 개와 certbot 계정·nginx 플러그인, IPv4만, ubuntu 사용자 번호 1000, nginx 1.24.0, `max_connections` 50).

- MySQL 컨테이너 이름 `vocamaster-aws-mysql-1`, 관리자 비밀번호 환경변수 `MYSQL_ROOT_PASSWORD`, 네트워크 안 이름 `mysql` (저장소의 공개 compose 사본 기준)
- VocaMaster nginx 파일의 listen 줄 모양 (11/9 기록 기준 `listen 443 ssl http2 default_server;`)
- `options-ssl-nginx.conf`, `ssl-dhparams.pem`이 있음, certbot nginx 플러그인이 있음, certbot 계정이 이미 있음
- `smart-planner.duckdns.org`가 서버 IPv4만 가리킴
- 이미지 `eclipse-temurin:17-jre`를 받을 수 있음 (도커 허브), 서버의 ubuntu 사용자 번호가 1000
- MySQL `max-connections=50` 안에서 플래너가 5개를 더 씀
