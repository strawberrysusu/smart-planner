# 아이콘 고르기

지금 아이콘은 손으로 그린 24x24 선 SVG이고, 모양이 Lucide(https://lucide.dev, MIT)와 같다. 그래서 Lucide에서 이름으로 골라 두면 모양이 바뀌지 않고, 팀원이 같은 아이콘을 쉽게 찾는다.
크기와 선 굵기는 지금 코드를 따른다: 아래·왼쪽 메뉴 24px·선 1.8, 알림 종 22px·선 1.8, 달 넘기기·메뉴 항목 20px·선 2, 라벨 순서 18px·선 2. 모두 `stroke="currentColor"`, 끝은 둥글게(round), `aria-hidden="true"`.

| 번호 | 화면 | 자리 | 지금 | 고른 아이콘 | 다른 후보 | 이유 |
|---|---|---|---|---|---|---|
| 1 | 메뉴(아래·왼쪽) | `frontend/src/App.tsx:348` | 달력 (네모 + 가로줄 + 고리 둘) | `calendar` | `calendar-days` | 지금 그림과 거의 같다. |
| 2 | 메뉴(아래·왼쪽) | `frontend/src/App.tsx:355` | 사람 둘 (큰 머리 + 작은 머리) | `users` | `users-round` | 팀 = 여러 사람. 지금 그림과 같다. |
| 3 | 메뉴(아래·왼쪽) | `frontend/src/App.tsx:363` | 주사위 (점 4개) | `dice-4` | `dices` | 지금 그림 그대로. 룰렛 = 무작위로 고르기. |
| 4 | 메뉴(아래·왼쪽) | `frontend/src/App.tsx:373` | 가로줄 셋 | `menu` | `layout-grid` | 흔히 쓰는 메뉴 모양. |
| 5 | 설정(라벨 관리) | `frontend/src/LabelSettings.tsx:211` | 위 꺾쇠 ^ (`icon-button`, "위로") | `chevron-up` | `arrow-up` | 지금 그림과 같다. 작아서 꺾쇠가 깔끔하다. |
| 6 | 설정(라벨 관리) | `frontend/src/LabelSettings.tsx:222` | 아래 꺾쇠 v (`icon-button`, "아래로") | `chevron-down` | `arrow-down` | 5번과 짝. |
| 7 | 캘린더, 팀 | `frontend/src/MonthNav.tsx:40` | 왼쪽 꺾쇠 < (`icon-button`, "이전 달") | `chevron-left` | `arrow-left` | 지금 그림과 같다. 뒤로 가기(13번)와 다른 모양으로 둔다. |
| 8 | 캘린더, 팀 | `frontend/src/MonthNav.tsx:48` | 오른쪽 꺾쇠 > (`icon-button`, "다음 달") | `chevron-right` | `arrow-right` | 7번과 짝. |
| 9 | 알림 종 | `frontend/src/NotificationBell.tsx:185` | 종 (`icon-button`, 빨간 숫자 배지) | `bell` | `bell-ring` | 지금 그림과 같다. 안 읽은 수는 배지가 알려 주므로 모양은 바꾸지 않는다. |
| 10 | 메뉴 화면 | `frontend/src/MenuPage.tsx:96` | 네모 밖으로 나가는 화살표 (단어 학습, 새 탭) | `external-link` | `square-arrow-out-up-right` | "새 탭으로 열림"을 뜻하는 흔한 모양. |
| 11 | 메뉴 화면 | `frontend/src/MenuPage.tsx:120` (`ChevronIcon`) | 오른쪽 꺾쇠 > (목표·면접 연습·설정 줄 끝) | `chevron-right` | `arrow-right` | 8번과 같은 이름. "들어가기"를 뜻한다. |
| 12 | 브라우저 탭 | `frontend/public/favicon.svg` | Vite 기본 번개 로고 (보라색, 앱과 상관없음) | `calendar-check` | `calendar-days` | 앱 이름을 보여 줄 그림이 필요하다. 1번과 비슷하되 체크로 "플래너"를 나타낸다. |
| 13 | 목표, 면접 연습, 설정 | `frontend/src/GoalsPage.tsx:141`, `frontend/src/InterviewPage.tsx:257`, `frontend/src/SettingsPage.tsx:79` | 글자 기호 ← ("← 메뉴로") | `arrow-left` | `chevron-left` | 기호 글자는 글꼴마다 모양이 달라진다. 지금 ← 모양을 그대로 살린다. |
| 14 | 메뉴 화면 | 새 자리: `frontend/src/MenuPage.tsx:77` 앞 (목표) | 없음 | `target` | `flag` | 목록에서 항목을 빨리 찾게 한다. |
| 15 | 메뉴 화면 | 새 자리: `frontend/src/MenuPage.tsx:84` 앞 (면접 연습) | 없음 | `mic` | `message-square` | 말해 보는 연습. |
| 16 | 메뉴 화면 | 새 자리: `frontend/src/MenuPage.tsx:93` 앞 (단어 학습) | 없음 | `book-open` | `languages` | 단어 외우기. |
| 17 | 메뉴 화면 | 새 자리: `frontend/src/MenuPage.tsx:103` 앞 (설정) | 없음 | `settings` | `sliders-horizontal` | 설정을 뜻하는 흔한 모양. |
| 18 | 알림 종 | 새 자리: `frontend/src/NotificationBell.tsx:206` ("아직 알림이 없어요") | 없음 | `bell` | `inbox` | 빈 목록이 비어 보이지 않게. 9번과 같은 뜻이라 같은 이름. 흐린 색·큰 크기로. |
| 19 | 팀 | 새 자리: `frontend/src/TeamPage.tsx:376` ("복사" 버튼, 글자 앞) | 없음 | `copy` (복사한 뒤 `check`) | `clipboard-copy` | 눌렀는지 눈으로 바로 안다. 글자는 그대로 둔다. |
| 20 | 로그인, 가입, 설문, 룰렛 | 없음 | 없음 | (넣지 않음) | - | 글자 버튼만으로 뜻이 분명하다. 룰렛 "돌리기"도 글자로 충분하다. |

## 지킬 점

- 아이콘만 있는 버튼(`icon-button`)은 `aria-label`을 꼭 단다. 글자와 같이 있으면 아이콘에 `aria-hidden="true"`.
- 같은 뜻엔 같은 아이콘: 들어가기·다음은 `chevron-right`, 메뉴로 돌아가기는 `arrow-left`, 알림은 `bell`.
- 크기와 선 굵기는 위 규칙(24/22/20/18px, 선 1.8 또는 2)만 쓰고, 색은 `currentColor`로 글자 색을 따른다.
- 표에 없는 아이콘을 더할 때는 이 파일에 먼저 한 줄 적고 쓴다. 꾸미기만 하는 아이콘은 넣지 않는다.
