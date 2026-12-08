# deploy 폴더

운영 서버(VocaMaster와 같은 AWS Lightsail 서버)에 스마트 플래너를 올릴 때 쓰는 파일입니다. 순서와 명령은 [docs/deploy.md](../docs/deploy.md)에 있습니다.

| 파일 | 서버에 놓는 곳 | 하는 일 |
|---|---|---|
| `compose.yml` | `/home/ubuntu/smart-planner/compose.yml` | 플래너 컨테이너 하나 (자바 실행기 이미지 + 내 PC에서 만든 jar, 127.0.0.1:8090, 메모리 512MB) |
| `planner.env.example` | `/home/ubuntu/smart-planner/planner.env` 로 복사해서 채움 (chmod 600) | DB 주소·계정·비밀번호, 운영 설정 켜기, 메일 설정 |
| `create-db.sh` | `/home/ubuntu/smart-planner/create-db.sh` | VocaMaster의 MySQL 컨테이너 안에 `smart_planner` DB와 `planner` 계정 만들기 (처음 한 번) |
| `nginx/smart-planner.http-only.conf` | `/etc/nginx/sites-available/smart-planner` (인증서 받기 전에만) | 80번만 열어 인증서를 받게 하기 |
| `nginx/smart-planner.conf` | `/etc/nginx/sites-available/smart-planner` (인증서 받은 뒤) | 80번은 https로 보내고, 443번은 127.0.0.1:8090으로 넘기기 |

여기 있는 값은 모두 견본입니다. 진짜 비밀번호는 서버의 `planner.env`에만 둡니다.
