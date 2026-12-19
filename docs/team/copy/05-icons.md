# 아이콘 고르기

## 그림과 버튼 이름을 따로 확인해요

현재 달력은 글꼴로 표시하는 그림과 선을 직접 그리는 SVG를 함께 써요. 아래에 접어 둔 Lucide 표는 화면을 바꾸기 전에 팀이 고른 후보예요. 현재 코드의 이름과 다른 경우가 있으니 먼저 실제 버튼부터 찾아보세요.

| 찾는 그림 | 파일과 검색어 | 읽는 방법 |
| --- | --- | --- |
| 위쪽 왼쪽·오른쪽 화살표 | [TopBar.tsx](../../../frontend/src/ui/components/TopBar.tsx)에서 `chevron_left`, `chevron_right` | `prevLabel`, `nextLabel`이 현재 보기 방식에 맞게 ‘이전 달’, ‘이전 주’, ‘이전 날’ 등으로 이름을 바꿔요. |
| 검색 돋보기 | [TopBar.tsx](../../../frontend/src/ui/components/TopBar.tsx)에서 `일정 및 할 일 검색` | `button`이 누르는 자리이고 안쪽의 `search`가 그림 이름이에요. |
| 메뉴의 팀 관리와 목표 | [SidebarContent.tsx](../../../frontend/src/ui/components/SidebarContent.tsx)에서 `group_add`, `flag` | 각 줄의 두 번째 값이 화면 문구, 세 번째 값이 그림 이름이에요. |
| 알림 종 | [NotificationBell.tsx](../../../frontend/src/NotificationBell.tsx)에서 `<svg` | 선과 도형으로 그린 아이콘이에요. 읽지 않은 알림이 있으면 개수도 단추 이름에 붙여요. |
| 라벨 순서 조절 | [LabelSettings.tsx](../../../frontend/src/LabelSettings.tsx)에서 `위로`, `아래로` | 각 버튼의 `aria-label`에는 어느 라벨을 옮길지도 들어 있어요. |

### 작은 돋보기 한 개를 읽는 순서

1. `aria-label`은 화면을 음성으로 읽을 때 들려줄 이름이에요. 클릭했을 때 할 일을 알려 줘요.
2. 버튼 안의 그림 옆에 `aria-hidden="true"`가 있으면 화면 읽기 도구가 그림 이름을 따로 반복하지 않아요. 실제 버튼의 이름이 남아 있는지 함께 확인해요.
3. `material-symbols-outlined`라는 글자가 보이면 [index.css](../../../frontend/src/index.css)에서 같은 이름과 `@font-face`를 찾아요. 이 글꼴이 `search` 같은 영어 이름을 그림으로 보여 줘요. 화면에 영어 단어가 그대로 보이면 글꼴 파일을 불러왔는지 확인해요.

**혼자 확인하기**. 키보드의 Tab으로 돋보기까지 이동해 봐요. 어느 단추에 도착했는지 보이는지, Enter를 눌렀을 때 검색 창이 열리는지 확인해요. 그림을 바꾼 뒤에도 문구와 실제 동작이 서로 맞아야 해요.

[문구 검색과 테스트 확인 방법으로 돌아가기](README.md)

<details>
<summary>처음 조사한 표와 팀 제안 펼치기</summary>

> 그림과 후보는 조사 당시 기준이에요. 파일 이름을 눌러 열고 옆의 검색어를 찾아보세요. `MenuPage.tsx`는 이전 메뉴예요.

지금 아이콘은 손으로 그린 24x24 선 SVG이고, 모양이 Lucide(https://lucide.dev, MIT)와 같다. 그래서 Lucide에서 이름으로 골라 두면 모양이 바뀌지 않고, 팀원이 같은 아이콘을 쉽게 찾는다.
크기와 선 굵기는 지금 코드를 따른다: 아래·왼쪽 메뉴 24px·선 1.8, 알림 종 22px·선 1.8, 달 넘기기·메뉴 항목 20px·선 2, 라벨 순서 18px·선 2. 모두 `stroke="currentColor"`, 끝은 둥글게(round), `aria-hidden="true"`.

| 번호 | 화면 | 자리 | 지금 | 고른 아이콘 | 다른 후보 | 이유 |
|---|---|---|---|---|---|---|
| 1 | 메뉴(아래·왼쪽) | [TopBar.tsx] `calendar_month` | 달력 (네모 + 가로줄 + 고리 둘) | `calendar` | `calendar-days` | 지금 그림과 거의 같다. |
| 2 | 메뉴(아래·왼쪽) | [SidebarContent.tsx] `group_add` | 사람 둘 (큰 머리 + 작은 머리) | `users` | `users-round` | 팀 = 여러 사람. 지금 그림과 같다. |
| 3 | 메뉴(아래·왼쪽) | [SidebarContent.tsx] `casino` | 주사위 (점 4개) | `dice-4` | `dices` | 지금 그림 그대로. 룰렛 = 무작위로 고르기. |
| 4 | 메뉴(아래·왼쪽) | [TopBar.tsx] `aria-label={menuLabel}` | 가로줄 셋 | `menu` | `layout-grid` | 흔히 쓰는 메뉴 모양. |
| 5 | 설정(라벨 관리) | [LabelSettings.tsx] `{0} 위로` | 위 꺾쇠 ^ (`icon-button`, "위로") | `chevron-up` | `arrow-up` | 지금 그림과 같다. 작아서 꺾쇠가 깔끔하다. |
| 6 | 설정(라벨 관리) | [LabelSettings.tsx] `{0} 아래로` | 아래 꺾쇠 v (`icon-button`, "아래로") | `chevron-down` | `arrow-down` | 5번과 짝. |
| 7 | 캘린더, 팀 | [MonthNav.tsx] `이전 달` | 왼쪽 꺾쇠 < (`icon-button`, "이전 달") | `chevron-left` | `arrow-left` | 지금 그림과 같다. 뒤로 가기(13번)와 다른 모양으로 둔다. |
| 8 | 캘린더, 팀 | [MonthNav.tsx] `다음 달` | 오른쪽 꺾쇠 > (`icon-button`, "다음 달") | `chevron-right` | `arrow-right` | 7번과 짝. |
| 9 | 알림 종 | [NotificationBell.tsx] `<svg` | 종 (`icon-button`, 빨간 숫자 배지) | `bell` | `bell-ring` | 지금 그림과 같다. 안 읽은 수는 배지가 알려 주므로 모양은 바꾸지 않는다. |
| 10 | 메뉴 화면 | [MenuPage.tsx] `target="_blank"` | 네모 밖으로 나가는 화살표 (단어 학습, 새 탭) | `external-link` | `square-arrow-out-up-right` | "새 탭으로 열림"을 뜻하는 흔한 모양. |
| 11 | 메뉴 화면 | [MenuPage.tsx] `function ChevronIcon` | 오른쪽 꺾쇠 > (목표·면접 연습·설정 줄 끝) | `chevron-right` | `arrow-right` | 8번과 같은 이름. "들어가기"를 뜻한다. |
| 12 | 브라우저 탭 | [favicon.svg](../../../frontend/public/favicon.svg) | Vite 기본 번개 로고 (보라색, 앱과 상관없음) | `calendar-check` | `calendar-days` | 앱 이름을 보여 줄 그림이 필요하다. 1번과 비슷하되 체크로 "플래너"를 나타낸다. |
| 13 | 목표, 면접 연습, 설정 | [GoalsPage.tsx] `<BackLink`, [InterviewPage.tsx] `<BackLink`, [SettingsPage.tsx] `<BackLink` | 글자 기호 ← ("← 메뉴로") | `arrow-left` | `chevron-left` | 기호 글자는 글꼴마다 모양이 달라진다. 지금 ← 모양을 그대로 살린다. |
| 14 | 메뉴 화면 | 새 자리: [MenuPage.tsx] `>목표</span>` 앞 (목표) | 없음 | `target` | `flag` | 목록에서 항목을 빨리 찾게 한다. |
| 15 | 메뉴 화면 | 새 자리: [MenuPage.tsx] `>면접 연습</span>` 앞 (면접 연습) | 없음 | `mic` | `message-square` | 말해 보는 연습. |
| 16 | 메뉴 화면 | 새 자리: [MenuPage.tsx] `>단어 학습</span>` 앞 (단어 학습) | 없음 | `book-open` | `languages` | 단어 외우기. |
| 17 | 메뉴 화면 | 새 자리: [MenuPage.tsx] `>설정</span>` 앞 (설정) | 없음 | `settings` | `sliders-horizontal` | 설정을 뜻하는 흔한 모양. |
| 18 | 알림 종 | 새 자리: [NotificationBell.tsx] `아직 알림이` ("아직 알림이 없어요") | 없음 | `bell` | `inbox` | 빈 목록이 비어 보이지 않게. 9번과 같은 뜻이라 같은 이름. 흐린 색·큰 크기로. |
| 19 | 팀 | 새 자리: [TeamPage.tsx] `onClick={copyCode}` ("복사" 버튼, 글자 앞) | 없음 | `copy` (복사한 뒤 `check`) | `clipboard-copy` | 눌렀는지 눈으로 바로 안다. 글자는 그대로 둔다. |
| 20 | 로그인, 가입, 설문, 룰렛 | 없음 | 없음 | (넣지 않음) | - | 글자 버튼만으로 뜻이 분명하다. 룰렛 "돌리기"도 글자로 충분하다. |

## 지킬 점

- 아이콘만 있는 버튼(`icon-button`)은 `aria-label`을 꼭 단다. 글자와 같이 있으면 아이콘에 `aria-hidden="true"`.
- 같은 뜻엔 같은 아이콘: 들어가기·다음은 `chevron-right`, 메뉴로 돌아가기는 `arrow-left`, 알림은 `bell`.
- 크기와 선 굵기는 위 규칙(24/22/20/18px, 선 1.8 또는 2)만 쓰고, 색은 `currentColor`로 글자 색을 따른다.
- 표에 없는 아이콘을 더할 때는 이 파일에 먼저 한 줄 적고 쓴다. 꾸미기만 하는 아이콘은 넣지 않는다.

</details>

[GoalsPage.tsx]: ../../../frontend/src/GoalsPage.tsx
[InterviewPage.tsx]: ../../../frontend/src/InterviewPage.tsx
[LabelSettings.tsx]: ../../../frontend/src/LabelSettings.tsx
[MenuPage.tsx]: https://github.com/strawberrysusu/smart-planner/blob/4041200ba750ead60907851ef8deb9d75a284114/frontend/src/MenuPage.tsx
[MonthNav.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/MonthNav.tsx
[NotificationBell.tsx]: ../../../frontend/src/NotificationBell.tsx
[SettingsPage.tsx]: ../../../frontend/src/SettingsPage.tsx
[SidebarContent.tsx]: ../../../frontend/src/ui/components/SidebarContent.tsx
[TeamPage.tsx]: ../../../frontend/src/TeamPage.tsx
[TopBar.tsx]: ../../../frontend/src/ui/components/TopBar.tsx
