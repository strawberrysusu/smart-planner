# deploy/compose.yml

서버(2코어, 메모리 1GB)를 앱과 MySQL 이 나눠 쓰도록 맞춘 값입니다.

- MySQL: `performance-schema` 끔, 버퍼 96MB, 동시 접속 30, 상한 384MB.
- 앱: 힙 256MB, 메타스페이스 192MB, 코드 캐시 64MB, 컨테이너 상한 512MB. 2026-12 기준 250MB 안팎을 씁니다.
- CPU 상한(DB 1, 앱 1.5)은 무거운 쿼리가 몰려도 nginx 와 ssh 가 쓸 몫을 남깁니다.
- 앱 healthcheck 는 8080 연결만 봅니다. 요청이 처리되는지는 자동 배포와 GitHub 의 사이트 확인이 봅니다.

이미지는 서버에서 만들지 않습니다. 공식 JRE 이미지에 `./app/smart-planner.jar` 를 끼워 실행합니다.
