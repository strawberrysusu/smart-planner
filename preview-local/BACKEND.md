# 백엔드 로컬 프리뷰 (macOS)

프로젝트 루트에서 실행합니다. AI나 인터넷, Docker, MySQL, SMTP는 필요하지 않습니다.

```sh
./preview-local/backend.sh start
./preview-local/backend.sh status
./preview-local/backend.sh stop
```

`start`는 원본 Java를 프로젝트에 이미 캐시된 Gradle로 오프라인 빌드합니다. UI는 빌드하지 않습니다. JVM은 터미널이 닫혀도 실행됩니다. 이미 준비된 상태에서 다시 `start`해도 서버가 중복 실행되거나 데이터가 초기화되지 않습니다. 재부팅 후에는 `start`를 다시 실행하세요. 출시용 스크립트와는 독립입니다.

- 백엔드: `http://127.0.0.1:18349`. `GET /api/auth/me`에 세션 없이 `401`과 `로그인이 필요합니다.`가 오면 정상입니다. 화면은 별도 프런트엔드에서 여세요.
- DB: `~/.local/state/smart-planner-pentask/backend/db/planner.mv.db` (프로젝트의 테스트 의존성 H2). `stop`할 때 DB는 보존됩니다. 브라우저 세션은 메모리에 있으므로 재시작 후 다시 로그인합니다. 다른 로컬 앱과 쿠키가 겹치지 않도록 `PENTASK_PREVIEW_SESSION`을 사용합니다.
- 로그: 같은 `backend/` 폴더의 `backend.log`, `backend.err`. 전용 설정만 읽고 실행 환경을 초기화하므로 프로젝트의 비밀 파일, 운영 DB와 SMTP 설정은 사용하지 않습니다. 앱 내 알림은 켜져 있지만 이메일은 꺼져 있습니다.
- 이슬 잔액은 무한(`planner.spoons.unlimited=true`)이라 상점의 모든 물건을 사고 써 보며 상점 기능을 시험할 수 있습니다.
- 이 Mac에는 원본 프로젝트가 요구하는 JDK 17과 Gradle 실행용 JDK 21, Gradle 배포본·의존성 캐시가 준비돼 있습니다. 다른 Mac은 같은 도구와 캐시를 미리 준비해야 합니다. 별도 JDK 경로는 `PREVIEW_JDK17_HOME`, `PREVIEW_GRADLE_JAVA_HOME`으로 지정할 수 있습니다. 필요한 항목이 없으면 내려받지 않고 실패합니다.
- 세션 상태 확인은 PID 파일만 신뢰하지 않습니다. 프로세스 작업 폴더, 전용 로그, 포트의 루프백 주소, 비로그인 API 응답을 함께 확인합니다. 이미 사용 중인 다른 포트 소유자는 중지하지 않습니다.
