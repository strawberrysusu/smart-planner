# deploy/auto-deploy.sh

흐름, 되돌리기, 멈춤(hold) 푸는 법은 [배포 순서서](../../deploy.md)의 "자동 배포"에 있습니다. 여기에는 스크립트를 고칠 때 필요한 배경만 둡니다.

## state/ 파일

| 파일 | 뜻 |
| --- | --- |
| `auto-deploy.lock` | 자동 배포·백업·되돌리기가 함께 쓰는 잠금 |
| `last-handled` | 끝까지 처리한 `build-info.json` 의 지문 |
| `tries` | 잠깐 생긴 실패의 횟수(지문, 횟수) |
| `deployed-commit`, `deployed-run`, `deployed-sha` | 켜지는 것을 확인한 빌드 |
| `last-reset-run` | DB 를 끝까지 지운 실행 번호. 다른 상태 파일을 지워 다시 시도해도 또 지우지 않게 합니다 |
| `db-in-progress` | DB 를 지우거나 되돌리는 중. 백업 파일, 실행 번호, 커밋, 지문의 네 줄. `restore-db.sh` 도 씁니다 |
| `hold` | 사람이 봐야 해서 자동 배포를 쉬는 표시 |

## DB 새로 만들기가 필요한 이유

있던 열의 이름·종류 변경, 열 삭제, 중복 금지 해제는 `ddl-auto=update` 로 반영되지 않습니다. 빈 DB 로 켜서 표를 처음부터 만들게 합니다.
