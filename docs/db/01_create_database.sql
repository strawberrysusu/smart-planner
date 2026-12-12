-- ====================================================================================
-- 이 파일 한눈에 보기: 01_create_database.sql
-- ====================================================================================
-- [한마디로]
-- MySQL 안에 우리 프로젝트의 DB(창고)와, 그 창고만 열 수 있는 전용 계정(열쇠)을 만드는 글이에요.
--
-- [MySQL 이 뭐예요]
-- 일정과 회원 정보를 오래 보관하는 DB 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
-- 이 PC 에 MySQL 을 설치하면 "빈 건물"만 생겨요. 우리 창고(smart_planner)는 아직 없어요.
--
-- [왜 손으로 먼저 만들어야 하나요]
-- 코드를 받아도 DB 는 따라오지 않아요. DB 는 코드와 따로 각자 컴퓨터 안의 MySQL 에 있어요.
-- 서버가 켜지면 표(table)는 스프링이 알아서 만들어 주지만, DB 와 계정은 스프링이 만들 수 없어서
-- 사람이 한 번 만들어 줘야 해요.
-- 안 만들면 서버를 켤 때 이런 오류가 나요.
-- - Unknown database 'smart_planner': DB 를 아직 안 만들었어요.
-- - Access denied: 계정이 없거나 비밀번호가 달라요.
-- - Communications link failure: MySQL 프로그램이 꺼져 있어요.
--
-- [어디에 붙여 넣어 실행하나요] (README 3번 "DB 만들기"와 같아요)
-- 1) MySQL Workbench 를 켜고 Local instance 를 눌러 root 비밀번호로 접속해요.
-- 2) File > Open SQL Script 로 이 파일을 열어요. (따로 붙여 넣지 않고 파일을 그대로 열어요)
-- 3) CREATE USER 아래 IDENTIFIED BY 줄의 작은따옴표 안에 있는 your-password 만 바꿔요. 이 설명 줄은 실행되지 않아요.
-- 4) 번개 모양 단추를 눌러 실행해요. Output 에 초록색 체크가 나오면 돼요.
-- 5) 닫을 때 저장하겠냐고 물으면 Don't Save 를 눌러요.
-- 그다음 config/secret.properties 에 같은 비밀번호를 적어요. (README 4번)
--
-- [이 파일에 나오는 낯선 말]
-- - SQL: DB 에 "만들어 줘", "꺼내 줘"라고 말할 때 쓰는 언어예요. 이 파일 전체가 SQL 이에요.
-- - MySQL Workbench: MySQL 을 눈으로 보며 다루는 프로그램이에요.
-- - root: MySQL 의 모든 일을 할 수 있는 최고 관리자 계정이에요.
-- - 계정과 권한: 누가 어느 DB 를 열 수 있는지를 정해 둔 열쇠예요.
-- ====================================================================================

-- 스마트 플래너: DB와 전용 계정 만들기
--
-- MySQL Workbench 에서 root 로 접속한 뒤 한 번만 실행한다.
-- 실행하기 전에 아래 'your-password' 를 진짜 비밀번호로 바꾼다.
-- 바꾼 채로 이 파일을 저장하지 않는다. 비밀번호가 깃허브에 올라가면 안 된다.
-- 같은 비밀번호를 config/secret.properties 에도 적는다. (견본: config/secret.properties.example)
-- 두 번 실행하면 아래 계정 만들기 줄에서 "이미 있다"는 오류가 나요. 처음 한 번만 실행해요.

-- 1) 표를 담을 DB. 한글과 이모지가 깨지지 않게 utf8mb4 로 만든다.
-- IF NOT EXISTS 는 "이미 있으면 그냥 넘어가라"는 뜻이에요.
-- CHARACTER SET 은 글자를 저장하는 방식(문자 집합)이에요. utf8mb4 는 한글과 이모지를 다 담아요.
-- COLLATE 는 글자를 비교하고 정렬하는 규칙이에요. 이 값은 대소문자와 악센트를 구분하지 않아요.
CREATE DATABASE IF NOT EXISTS smart_planner
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

-- 2) 이 프로젝트 전용 계정. 이 PC(localhost)에서만 접속할 수 있다.
-- planner 가 계정 이름이고 application.properties 의 username 과 같아야 해요.
-- @'localhost' 는 "이 컴퓨터 안에서 오는 접속만 허용"이라는 뜻이라 밖에서는 이 계정으로 못 들어와요.
-- 아래 글자 'your-password' 가 비밀번호예요. 따옴표는 지우지 말고 안의 글자만 바꿔요.
CREATE USER 'planner'@'localhost'
  IDENTIFIED BY 'your-password';

-- 3) 전용 계정에게 smart_planner DB 안에서만 일할 권한을 준다.
-- GRANT 는 권한을 준다는 말이에요. ALL 은 그 DB 안의 모든 일(표 만들기, 넣기, 지우기)이에요.
-- smart_planner.* 는 "smart_planner 안의 모든 표"라서 다른 DB 는 건드릴 수 없어요.
GRANT ALL
  ON smart_planner.*
  TO 'planner'@'localhost';

-- 4) 확인. 두 줄이 나오면 된다. (USAGE 줄과 smart_planner.* 줄)
-- 방금 준 권한이 제대로 들어갔는지 보여 달라는 명령이에요.
SHOW GRANTS FOR 'planner'@'localhost';
