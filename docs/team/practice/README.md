# 자바 연습 여덟 개

우리 사이트의 기능에서 작은 조각만 뽑아 만든 연습이에요. 스프링 없이 자바만으로 돌아요. 하고 싶은 사람이 하고 싶은 만큼 하면 돼요.

## 아무것도 설치하지 않았다면

[자바 체험 학습 바로 열기](https://smart-planner.duckdns.org/java-practice.html)를 눌러요. 회원가입 없이 브라우저에서 바로 시작할 수 있어요. 플래너의 로그인 화면이나 로그인 후 메뉴에서 **자바 체험 학습**을 눌러도 새 탭으로 열려요.

인터넷 없이 연습하려면 [한 파일로 된 오프라인 실습](first-title.html)을 열고 GitHub의 **Download raw file**(내려받기)을 눌러요. 저장한 `first-title.html`을 더블클릭하면 돼요. 웹에서 쓰는 버전은 [frontend/public](../../../frontend/public) 안에 HTML(화면 구조), CSS(모양), JS(다음 줄로 넘어가는 동작)로 나뉘어 있어요.

1. **공백 3칸**을 고르고 **다음 줄**을 누르며 노란 줄을 따라가요. `isBlank()`가 참일 때 바로 `false`를 돌려주므로 5번 줄의 길이 검사는 만나지 않아요.
2. **가 50개**를 눌러 **끝까지** 실행해요. 조건을 `>= 50`으로 바꾸고 한 번 더 실행하면 답이 바뀌어요. `> 50`으로 되돌려요.
3. 같은 결과가 실제 자바에서도 나오는지 아래 방법으로 확인해요. 연습 화면에서는 선택한 입력 하나를 브라우저로 흉내 내고, 아래 자바 완성본에서는 다섯 입력을 연달아 실행해요. 이모지는 두 계산법을 비교하는 추가 예시예요.

## 처음 실행하는 방법

**하나만 고르세요.** IntelliJ에 JDK 17을 받아 뒀으면 첫 번째 방법이 편해요. 터미널에서 이미 `java -version`이 되면 두 번째가 빨라요. Spring Boot, Node.js, MySQL, Docker는 이 연습에 사용하지 않아요.

### IntelliJ에서 처음 프로젝트 만들기

1. IntelliJ의 첫 화면에서 `New Project`를 눌러요. 프로젝트를 열어 둔 상태라면 `File → New → Project`로 들어가요.
2. 언어는 `Java`, 이름은 `PlannerPractice`, 빌드 도구는 `IntelliJ`, JDK는 `17`을 골라요. 목록에 없으면 `Download JDK`에서 17을 받아요. 이 플래너 저장소 밖의 새 폴더에 만들어요.
3. 왼쪽 프로젝트 창의 `src`를 오른쪽 클릭하고 `New → Java Class`를 골라요. 이름을 `Answer1TitleCheck`로 적어요. 확장자 `.java`는 붙이지 않아도 돼요.
4. [완성 파일](answers/Answer1TitleCheck.java)을 열고 **코드 전체**를 복사해요. 새 파일에 자동으로 생긴 내용 전체를 선택한 뒤 붙여 넣어요. `public class Answer1TitleCheck`가 한 번만 나오면 돼요.
5. `public static void main`이 적힌 줄 왼쪽의 ▶를 누르고 `Run`으로 실행해요. 아래 실행 창에서 다섯 줄을 확인해요.

### 터미널에서 한 파일 바로 실행하기

`README.md`와 `gradlew`가 보이는 프로젝트 맨 위 폴더에서 한 줄만 실행해요. Windows와 Mac에서 같아요. 두 번째 방법은 터미널에서 JDK를 찾을 수 있어야 해요.

```sh
java "-Dfile.encoding=UTF-8" docs/team/practice/answers/Answer1TitleCheck.java
```

### 실행 결과와 처음 바꿔 볼 한 글자

```text
true
false
false
true
false
```

‘치과 예약’, 빈 문자열, 공백만 세 칸, ‘가’ 50개, ‘가’ 51개의 검사 결과예요. **네 번째만** 달라지게 해 볼까요? 개인 연습용 복사본에서 `> 50`을 `>= 50`으로 바꾸고 다시 실행해요. 정확히 50일 때도 거절하므로 네 번째 줄이 false가 돼요. 결과를 확인하고 `>`로 돌려놓아요.

| 막힌 모습 | 먼저 확인할 것 |
| --- | --- |
| ▶가 없어요 | 일반 Java 프로젝트의 `src`에 넣었는지, JDK 17이 선택됐는지 봐요. 플래너의 `docs` 폴더는 자료 보관용이에요. |
| 빨간 글씨로 `should be declared in a file named`가 나와요 | 파일 이름과 `public class` 뒤 이름의 대소문자를 맞춰요. |
| 빨간 줄이 여러 군데 보여요 | `Drill`로 시작하는 문제에는 일부러 빈칸을 뒀어요. 먼저 `Answer`로 시작하는 파일 하나만 복사해요. |
| 터미널이 `java`를 못 찾아요 | IntelliJ 안에 설치한 JDK가 터미널에 등록되지 않았을 수 있어요. 첫 번째 방법으로 시작해요. |

[첫 수업에서 실행 순서와 기호를 하나씩 읽기](../../java-first.md)

## 순서

쉬운 것부터 차례로 놓았어요. 1~5번은 자바 문법 연습이에요.

| 파일 | 사이트의 어느 기능 | 쓰는 것 |
| --- | --- | --- |
| [Drill1TitleCheck](Drill1TitleCheck.java) · [완성본](answers/Answer1TitleCheck.java) | 일정 제목이 비었거나 50자를 넘으면 막기 | if, 글자 수 세기 |
| [Drill2Dday](Drill2Dday.java) · [완성본](answers/Answer2Dday.java) | 목표 날짜까지 며칠 남았는지 | 날짜 차이, 글자 잇기 |
| [Drill3Roulette](Drill3Roulette.java) · [완성본](answers/Answer3Roulette.java) | 룰렛에서 저녁 메뉴 하나 뽑기 | 목록, 무작위 숫자, 반복문 |
| [Drill4InviteCode](Drill4InviteCode.java) · [완성본](answers/Answer4InviteCode.java) | 팀 초대 코드 만들기 | 반복문, 글자 하나 꺼내기 |
| [Drill5Schedule](Drill5Schedule.java) · [완성본](answers/Answer5Schedule.java) | 일정에 제목, 날짜, 시각 담기 | 클래스, 필드, 생성자, 객체 |

6~8번은 조금 더 어렵고, 서버가 하는 일에 더 가까워요. 앞의 다섯 개를 해 본 뒤에 하면 수월해요.

| 파일 | 사이트의 어느 기능 | 쓰는 것 | 언제 하면 좋은지 |
| --- | --- | --- | --- |
| [Drill6Calendar](Drill6Calendar.java) · [완성본](answers/Answer6Calendar.java) | 캘린더 화면의 한 달 달력 | 반복문 두 개, 요일 구하기, 나머지 계산 | 반복문이 익숙해진 뒤 |
| [Drill7LabelCount](Drill7LabelCount.java) · [완성본](answers/Answer7LabelCount.java) | 같은 라벨이 몇 번 나왔는지 세기 | Map, 목록을 도는 반복문 | Map을 배운 뒤 |
| [Drill8ScheduleStore](Drill8ScheduleStore.java) · [완성본](answers/Answer8ScheduleStore.java) | 일정 넣기, 찾기, 고치기, 지우기 | 클래스, 목록, 오류 던지기 | 클래스와 예외를 배운 뒤 |

8번은 DB 대신 목록에 담는 저장소예요. 스프링에서 서비스와 저장소가 하는 일을 그대로 흉내 낸 것이라, 나중에 스프링을 배울 때 다시 보면 좋아요.

## 직접 빈칸 채우기

1. 선택한 `Drill` 문제 하나만 연습용 프로젝트의 `src`에 넣어요. 아직 풀지 않을 문제도 같이 복사하면 그 파일의 빨간 줄 때문에 실행이 막혀요.
2. 파일을 열면 빨간 줄이 보여요. 구멍이 비어 있어서 그래요.
3. `/* ① */`처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적어요. 파일 맨 위에 힌트가 있어요.
4. 다 채우면 빨간 줄이 사라져요. `main` 왼쪽의 ▶를 눌러 실행해요.
5. 나온 결과가 줄 끝의 주석(`// true` 같은 것)과 같으면 맞은 거예요.

## 정답

정답은 `answers` 폴더에 있어요. 처음에는 완성본을 먼저 실행해도 돼요. 그다음 문제로 돌아가서 막힌 번호만 확인해요. 정답 파일에는 왜 그렇게 쓰는지도 한 줄씩 적혀 있어요.
