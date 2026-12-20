# deploy 폴더

플래너 전용 운영 서버(AWS Lightsail 인스턴스 `planner-prod`, 내 PC 의 ssh 별칭 `planner-aws`)에 놓는 파일입니다. 순서와 명령은 [docs/deploy.md](../docs/deploy.md)에 있습니다. 2026-12-11 에 VocaMaster 서버에서 이 전용 서버로 옮겼고, 지금은 VocaMaster 와 아무것도 같이 쓰지 않습니다.

서버에서는 모두 `/home/ubuntu/smart-planner` 에 둡니다(`nginx/`, `systemd/` 폴더 포함). 자동 배포는 jar 만 바꿉니다. 이 폴더의 파일이 바뀌면 서버 관리자가 손으로 올립니다(docs/deploy.md "deploy 파일을 고쳤을 때").

| 파일 | 서버에서 쓰는 곳 | 하는 일 |
|---|---|---|
| `setup-server.sh` | 처음 한 번 실행 (다시 해도 됨) | 스왑, 업데이트, 도커·nginx·certbot 설치, 필요 없는 상주 프로그램 끄기, 새벽 자동 업데이트·재시작, ssh 조이기, 컨테이너의 메타데이터 주소 막기 |
| `compose.yml` | `docker compose` 가 읽음 | 컨테이너 둘: 앱 `smart-planner`(512MB, CPU 1.5, 127.0.0.1:8090) + 전용 MySQL `smart-planner-mysql`(384MB, CPU 1, 도커 볼륨 `mysql-data`) |
| `planner.env.example` | `planner.env` 로 복사해서 채움 (chmod 600) | 앱의 DB 주소·계정·비밀번호, 운영 설정, 메일, 선택 `GOOGLE_CLIENT_ID`([적용 확인](../docs/google-login.md)) |
| `mysql.env.example` | `mysql.env` 로 만듦 (chmod 600) | MySQL 관리자(root) 비밀번호 |
| `create-db.sh` | 처음 한 번 | 전용 MySQL 안에 `smart_planner` DB 와 앱 계정 `planner` 만들기 |
| `check-recovery.sh` | 매일 04:10 KST | [S3 사본 설정](../docs/deploy.md#외부-백업-설정) 후 내려받아 임시 MySQL에서 복원 검사 |
| `backup-db.sh` | 매일 04:10 KST, 자동 배포 직전, 손으로 | DB 를 `backups/` 에 백업 (끝까지 된 것만, 최근 60개) |
| `restore-db.sh` | 손으로만 (사용자에게 묻고 나서) | 백업 파일로 DB 를 통째로 되돌리기 |
| `auto-deploy.sh` | 1분마다 (`planner-autodeploy.timer`) | 깃허브 릴리스 `live` 에 새 빌드가 있으면 받아서 바꿔 끼우고, 안 켜지면 이전 버전으로 되돌리기 |
| `systemd/planner-autodeploy.service`, `.timer` | `/etc/systemd/system/` | 자동 배포를 1분마다 부르기 |
| `systemd/planner-backup.service`, `.timer` | `/etc/systemd/system/` | 매일 04:10 KST 백업 |
| `systemd/planner-block-imds.service` | `/etc/systemd/system/` | 컨테이너가 메타데이터 주소(169.254.169.254)에 닿지 못하게 막기 |
| `nginx/00-reject.http-only.conf` | `/etc/nginx/sites-available/00-reject` (인증서 받기 전에만) | 모르는 이름·IP 직접 접속 거절 (80번만) |
| `nginx/00-reject.conf` | `/etc/nginx/sites-available/00-reject` (인증서 받은 뒤) | 모르는 이름·IP 직접 접속 거절 (80번 444, 443번 TLS 거절) |
| `nginx/smart-planner.http-only.conf` | `/etc/nginx/sites-available/smart-planner` (인증서 받기 전에만) | 80번만 열어 인증서를 받게 하기 |
| `nginx/smart-planner.conf` | `/etc/nginx/sites-available/smart-planner` (인증서 받은 뒤) | 80번은 https 로 보내고, 443번은 127.0.0.1:8090 으로 넘기기. 가입·로그인 요청 수 제한, `/deploy-status.json` |

여기 있는 값은 모두 견본입니다. 진짜 비밀번호는 서버의 `planner.env` 와 `mysql.env` 에만 둡니다.

백업 검사는 저장소 루트에서 `bash deploy/test-check-recovery.sh`로 실행합니다.
Docker를 쓸 수 있으면 끝에 `--mysql`을 붙여 가상 자료로 MySQL 복원까지 확인합니다.
두 경우 모두 S3 전송은 로컬 파일 복사로 대신합니다.

## 운영 MySQL 스키마 변경과 복구

`prod`에서는 앱 시작 시 Flyway가 `src/main/resources/db/migration`을 적용한 뒤 Hibernate가 표와 열을 검증합니다. 개발 기본 설정과 H2 미리보기에서는 Flyway를 끕니다.

- `create-db.sh`가 만든 빈 DB와 별도로 승인된 초기화 후의 빈 DB에는 V1부터 실행합니다. 평소 배포에는 초기화나 추가 권한이 필요 없습니다.
- 이력이 없는 기존 DB는 **내용을 비교하지 않고** V1로 표시합니다. 첫 전환 전 대상 DB와 배포 직전 백업을 확인하고, 복원한 사본에서 현재 main의 표 31개와 열·키가 갖춰졌는지 확인하세요. 일부 표만 있는 DB에 V1을 다시 실행하지 않습니다.
- `backup-db.sh`는 `flyway_schema_history`까지 함께 백업합니다. `restore-db.sh`로 전체를 복원하면 앱이 이력 이후의 변경만 적용합니다. 도입 전 백업은 위의 기존 DB 경로를 따릅니다.
- 시작 로그에서 Flyway 버전과 `DB 모양 확인` 결과를 확인하세요. Hibernate 검증 실패는 기동을 막지만 SchemaCheck의 색인·중복 금지 키 누락은 로그만 남깁니다. Google 계정 연결 표의 제약 검사는 별도로 기동을 막습니다.
- 이미 적용한 SQL은 고치지 말고 다음 번호의 파일을 추가하세요. MySQL DDL은 중간에 실패해도 앞선 변경이 남을 수 있고 이전 jar로 돌아가도 DB는 돌아가지 않습니다. 배포 전 이전 버전 호환성을 확인하고, 실패하면 재시도 전에 실제 표와 이력, 백업을 대조하세요. 이력 삭제나 DB 초기화로 오류를 넘기지 마세요.

### 기존 DB와 V1 신규 설치 비교

MySQL 8.0.46에서 첫 배포 준비(`11f2e24`)부터 자동 배포 도입(`079303d`)과 주요 엔티티 변경을 거쳐 `6ef0c18`까지 24개 버전을 같은 로컬 DB에 순서대로 기동했다. 운영 서버의 실제 배포 이력이나 수동 변경은 확인하지 않았다. 아래는 이력 표를 제외하고 `SHOW CREATE TABLE`에서 다음 자동 증가 값과 정의 나열 순서를 구분해 비교한 결과다.

| 비교 항목 | 누적 DB → V1 등록 | 빈 DB → V1 실행 |
| --- | --- | --- |
| Flyway 버전 1 | BASELINE, 기존 정의 유지 | SQL, V1로 생성 |
| 표 / 열 / 색인(기본·고유 키 포함) / 외래 키 | 31 / 210 / 91 / 11 | 31 / 210 / 91 / 11 |
| 열 자료형·기본값·NULL 허용, 키 이름·구성 열 순서, 엔진·문자 정렬 | 신규와 동일 | 누적과 동일 |
| `day_labels`, `labels`, `notifications`, `schedules`, `tasks`, `users`의 열 순서 | 이전 열 뒤에 새 열 추가 | V1 선언 순서 |
| `notifications`, `schedules`의 색인 나열 순서 | 추가된 순서 | V1 선언 순서 |

열의 물리적 순서에 의존하는 가져오기는 피하고 열 이름을 명시한다. 운영 구조도 첫 전환 전에 따로 비교한다. 일반 배포는 `users`가 있으면 백업 성공을 확인한 뒤 jar를 교체한다. 앱이 동작하는 중에 백업하므로 그 뒤의 쓰기는 백업에 없다. 기동 실패로 이전 jar를 다시 켜더라도 적용된 스키마와 이력은 남는다.

전체 복원은 백업 이후의 변경을 잃으므로 사용자 승인 후에만 진행한다. 자동 배포를 멈추고 복원 시점에 맞는 jar와 백업을 고른 뒤 서버의 배포 폴더에서 `bash restore-db.sh backups/<파일명>.sql.gz`를 실행한다. 스크립트가 앱을 멈추고 현재 DB를 별도로 백업한 뒤 복원한다. 다시 켤 때 선택한 jar의 미적용 SQL도 실행될 수 있다. 기동 후 이력, 로그, 자료와 서비스 상태를 확인하고 실패한 빌드가 다시 올라가지 않는지 확인한 뒤 자동 배포를 재개한다.
