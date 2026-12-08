-- 스마트 플래너: DB와 전용 계정 만들기
--
-- MySQL Workbench 에서 root 로 접속한 뒤 한 번만 실행한다.
-- 실행하기 전에 아래 'change-this-password' 를 진짜 비밀번호로 바꾼다.
-- 바꾼 채로 이 파일을 저장하지 않는다. 비밀번호가 깃허브에 올라가면 안 된다.
-- 같은 비밀번호를 config/secret.properties 에도 적는다. (견본: config/secret.properties.example)

-- 1) 표를 담을 DB. 한글과 이모지가 깨지지 않게 utf8mb4 로 만든다.
CREATE DATABASE IF NOT EXISTS smart_planner
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

-- 2) 이 프로젝트 전용 계정. 이 PC(localhost)에서만 접속할 수 있다.
CREATE USER 'planner'@'localhost'
  IDENTIFIED BY 'change-this-password';

-- 3) 전용 계정에게 smart_planner DB 안에서만 일할 권한을 준다.
GRANT ALL
  ON smart_planner.*
  TO 'planner'@'localhost';

-- 4) 확인. 두 줄이 나오면 된다. (USAGE 줄과 smart_planner.* 줄)
SHOW GRANTS FOR 'planner'@'localhost';
