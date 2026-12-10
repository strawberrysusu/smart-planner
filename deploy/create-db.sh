#!/usr/bin/env bash
# 플래너 전용 MySQL 컨테이너(smart-planner-mysql) 안에 DB(smart_planner)와 앱이 쓰는 계정(planner)을 만든다.
# 처음 한 번만 실행한다. 다시 실행해도 있는 DB·표는 지우지 않고, 계정 비밀번호만 planner.env 의 값으로 다시 맞춘다.
#
# 쓰는 법 (서버의 /home/ubuntu/smart-planner 에서):
#   bash create-db.sh
#
# 비밀번호는 화면에 나오지 않는다.
# - MySQL 관리자(root) 비밀번호: MySQL 컨테이너 안의 환경변수 MYSQL_ROOT_PASSWORD 를 컨테이너 안에서 바로 쓴다
#   (작은따옴표 안의 $MYSQL_ROOT_PASSWORD 는 서버가 아니라 컨테이너 안의 sh 가 읽는다)
# - planner 계정 비밀번호: planner.env 의 SPRING_DATASOURCE_PASSWORD 를 읽어서 SQL 에 넣고, 파이프로 MySQL 에 넘긴다
#
# 이 스크립트는 MySQL 컨테이너를 다시 켜거나 설정을 바꾸지 않는다. MySQL 컨테이너가 켜져 있어야 한다 (docker compose up -d mysql).
set -euo pipefail

# 내 PC 에서 연습할 때는 DOCKER=docker, MYSQL_CONTAINER=다른이름 처럼 바꿔서 실행할 수 있다
DOCKER="${DOCKER:-sudo -n docker}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"
ENV_FILE="${ENV_FILE:-./planner.env}"

if [ ! -f "$ENV_FILE" ]; then
  echo "planner.env 가 없습니다. docs/deploy.md 2단계를 먼저 하세요." >&2
  exit 1
fi

# source 로 읽지 않고 그 줄만 꺼낸다 (파일 안의 다른 내용이 명령으로 실행되지 않게)
PLANNER_PASSWORD="$(grep '^SPRING_DATASOURCE_PASSWORD=' "$ENV_FILE" | head -n 1 | cut -d= -f2-)"

# 견본 그대로이거나 비어 있으면 멈춘다. 따옴표·역슬래시가 있으면 SQL 이 깨지므로 영문·숫자만 받는다
if [ -z "$PLANNER_PASSWORD" ] || [ "$PLANNER_PASSWORD" = "write-the-generated-password-here" ]; then
  echo "planner.env 의 SPRING_DATASOURCE_PASSWORD 를 먼저 채우세요 (docs/deploy.md 2단계)." >&2
  exit 1
fi
if ! printf '%s' "$PLANNER_PASSWORD" | grep -Eq '^[A-Za-z0-9]{20,}$'; then
  echo "SPRING_DATASOURCE_PASSWORD 는 영문·숫자 20자 이상이어야 합니다 (openssl rand -hex 24 로 만든 값)." >&2
  exit 1
fi

# MySQL 컨테이너에 관리자 비밀번호 환경변수가 있는지 이름만 확인한다 (값은 보지 않는다)
if ! $DOCKER exec "$MYSQL_CONTAINER" sh -c 'test -n "$MYSQL_ROOT_PASSWORD"'; then
  echo "$MYSQL_CONTAINER 안에 MYSQL_ROOT_PASSWORD 가 없습니다. mysql.env 가 있는지, MySQL 컨테이너가 켜져 있는지 보세요 (docs/deploy.md 2·3단계)." >&2
  exit 1
fi

# 계정 호스트 '%' = 어느 컨테이너에서든. MySQL 의 문(3306)은 서버 바깥에 열려 있지 않아서
# 실제로는 같은 묶음(compose.yml)의 앱 컨테이너만 접속할 수 있다.
# 권한은 smart_planner DB 안에서 표를 만들고(CREATE) 열·키를 더하고(ALTER, INDEX) 줄을 읽고 쓰는 것만.
# 표를 통째로 지우는 DROP 은 주지 않는다 (앱은 표를 지우지 않는다).
$DOCKER exec -i "$MYSQL_CONTAINER" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --default-character-set=utf8mb4' <<SQL
CREATE DATABASE IF NOT EXISTS smart_planner
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'planner'@'%' IDENTIFIED BY '${PLANNER_PASSWORD}';
ALTER USER 'planner'@'%' IDENTIFIED BY '${PLANNER_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON smart_planner.*
  TO 'planner'@'%';
SELECT CONCAT('DB 있음: ', SCHEMA_NAME, ' / ', DEFAULT_CHARACTER_SET_NAME, ' / ', DEFAULT_COLLATION_NAME) AS result
  FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = 'smart_planner';
SHOW GRANTS FOR 'planner'@'%';
SQL

unset PLANNER_PASSWORD
echo "끝: smart_planner DB 와 planner 계정을 확인했습니다."
