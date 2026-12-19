#!/usr/bin/env bash
# MySQL 컨테이너 안에 smart_planner DB 와 앱 계정 planner 를 만든다. 쓰는 법: bash create-db.sh
# 다시 실행해도 DB·표는 지우지 않고 계정 비밀번호만 planner.env 값으로 맞춘다. MySQL 컨테이너가 켜져 있어야 한다.
set -euo pipefail

# 연습할 때는 DOCKER=docker, MYSQL_CONTAINER=다른이름
DOCKER="${DOCKER:-sudo -n docker}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"
ENV_FILE="${ENV_FILE:-./planner.env}"

if [ ! -f "$ENV_FILE" ]; then
  echo "planner.env 가 없습니다. docs/deploy.md 2단계를 먼저 하세요." >&2
  exit 1
fi

# source 하지 않는다. 파일의 다른 내용이 명령으로 실행되면 안 된다
PLANNER_PASSWORD="$(grep '^SPRING_DATASOURCE_PASSWORD=' "$ENV_FILE" | head -n 1 | cut -d= -f2-)"

# 값을 SQL 에 그대로 넣으므로 영문·숫자만 받는다
if [ -z "$PLANNER_PASSWORD" ] || [ "$PLANNER_PASSWORD" = "write-the-generated-password-here" ]; then
  echo "planner.env 의 SPRING_DATASOURCE_PASSWORD 를 먼저 채우세요 (docs/deploy.md 2단계)." >&2
  exit 1
fi
if ! printf '%s' "$PLANNER_PASSWORD" | grep -Eq '^[A-Za-z0-9]{20,}$'; then
  echo "SPRING_DATASOURCE_PASSWORD 는 영문·숫자 20자 이상이어야 합니다 (openssl rand -hex 24 로 만든 값)." >&2
  exit 1
fi

if ! $DOCKER exec "$MYSQL_CONTAINER" sh -c 'test -n "$MYSQL_ROOT_PASSWORD"'; then
  echo "$MYSQL_CONTAINER 안에 MYSQL_ROOT_PASSWORD 가 없습니다. mysql.env 가 있는지, MySQL 컨테이너가 켜져 있는지 보세요 (docs/deploy.md 2·3단계)." >&2
  exit 1
fi

# '%' 여도 3306 을 밖에 열지 않아 같은 compose 묶음에서만 접속된다. 앱은 표를 지우지 않으므로 DROP 은 주지 않는다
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
