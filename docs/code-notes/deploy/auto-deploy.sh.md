# deploy/auto-deploy.sh

흐름, 되돌리기, 멈춤(hold) 푸는 법은 [배포 순서서](../../deploy.md)의 "자동 배포"에 있습니다. 여기에는 스크립트를 고칠 때 필요한 배경만 둡니다.

타이머를 기다리지 않고 한 번 실행하려면 서버에서 `sudo systemctl start planner-autodeploy.service`를 사용합니다. 실행 기록은 `state/auto-deploy.log`에 남습니다.

## state/ 파일

| 파일 | 뜻 |
| --- | --- |
| `auto-deploy.lock` | 자동 배포·백업·되돌리기가 함께 쓰는 잠금 |
| `last-handled` | 끝까지 처리한 `build-info.json` 의 지문 |
| `tries` | 잠깐 생긴 실패의 횟수(지문, 횟수) |
| `deployed-commit`, `deployed-run`, `deployed-sha` | 켜지는 것을 확인한 빌드 |
| `last-reset-run` | DB 를 끝까지 지웠거나, 끊긴 뒤 복구해서 다시 지우면 안 되는 실행 번호. 다른 상태 파일을 지워 다시 시도해도 또 지우지 않게 합니다 |
| `db-in-progress` | DB 를 지우거나 되돌리는 중. 백업 파일, 실행 번호, 커밋, 지문의 네 줄. `restore-db.sh` 도 씁니다 |
| `hold` | 사람이 봐야 해서 자동 배포를 쉬는 표시 |

## DB 구조 변경

일반 배포는 기존 DB를 유지하고 새 jar 안의 Flyway SQL을 실행합니다. 기동 실패 시 이전 jar로 돌아가도 이미 적용한 DDL은 남습니다. [전환 전 점검](../../../deploy/README.md)에서 이전 버전과의 호환성을 확인하세요. 별도로 ‘DB 새로 만들기’를 선택하면 기존 데이터를 지우고 새 스키마를 만듭니다.
