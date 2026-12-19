# deploy/nginx/smart-planner.conf

## 경로의 `;` 를 막는 이유 (2026-12-11 점검)

요청 수 제한은 `location = /api/auth/signup` 처럼 주소가 정확히 같을 때만 걸립니다. 스프링은 `/api/auth/signup;x=1` 도 가입으로 처리해서 제한을 건너뛸 수 있었습니다. 앱은 경로에 `;` 를 쓰지 않으므로 400 으로 끊습니다.

## listen 줄

00-reject 파일과 같은 `0.0.0.0:443` 을 쓰므로 옵션이 다르면 `nginx -t` 가 `protocol options redefined` 를 경고합니다. 서버의 nginx 1.24 는 `http2` 를 listen 줄에 씁니다.
