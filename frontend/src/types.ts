// 이 파일 한눈에 보기: types.ts
//
// 서버에서 받은 자료의 모양을 읽는 곳이에요. 컴포넌트가 함께 참조하도록 export해요.
// 예를 들어 '데이'라는 라벨은 { id: 3, name: '데이', color: 'blue' }예요.
// 어느 날에 그 라벨이 붙었는지는 { date: '2026-12-09', labelId: 3 }으로 표현해요.
// 두 곳의 번호 3이 같으니 이름을 한 번 고쳐도 해당 날짜들을 새 이름으로 표시할 수 있어요.
//
// 콜론 왼쪽은 칸 이름, 오른쪽은 자료형이에요. string은 글자, number는 숫자, boolean은 참 또는 거짓이에요.
// Label[]은 라벨 여러 개를 순서대로 담은 배열이에요. 빈 배열 []도 가능해요. |는 나열한 타입 중 하나를 허용해요.
// type을 선언해도 서버가 데이터를 보내 주지는 않아요. PlannerApp에서 api<MonthData>를 찾아 사용하는 곳을 보세요.

import type { User } from './api.ts'

// 서버와 주고받는 캘린더·팀 값의 모양. 서버의 CalendarResponses, TeamResponses 와 같은 모양이다

// 라벨 하나. color 는 색 이름 (blue, purple ...)
export type Label = {
  id: number
  name: string
  color: string
}

// 날짜 하나에 붙은 라벨. date = "2026-12-09"
export type DayLabel = {
  date: string
  labelId: number
  // 개인 달력에서만 쓰는 날짜별 '기타' 값이에요. 판 번호는 저장할 때만 써요.
  customName?: string | null
  customColor?: string | null
  customRevision?: string | null
}

export type OccurrenceLabel = { labelId: number; customName: string; customColor: string }

// 내 일정 하나. startTime, endTime = "09:30". endTime 은 없을 수 있다.
// remindMinutes = 시작 몇 분 전에 알릴지 (null = 알림 없음), privateToMe = "나만 보기" 일정인지,
// revision = 판 번호. 고치기·지우기 때 그대로 돌려보낸다 (그사이 다른 화면에서 바뀌었으면 서버가 409 로 막는다)
// memo?는 그 칸 자체가 빠져도 된다는 뜻이고, string | null은 칸이 있을 때 문자열 또는 null이 가능하다는 뜻이에요.
// 비어 있는 메모와 다른 팀원에게 공개되지 않는 메모를 다룰 때 해당 값이 항상 있다고 가정하면 안 돼요.
export type ScheduleDetails = {
  allDay?: boolean
  memo?: string | null
  memoShared?: boolean
  address?: string | null
  meetingUrl?: string | null
  eventColor?: string | null
}
// &로 연결했으므로 위 상세 항목도 가질 수 있고 아래의 공통 일정 정보도 있어야 해요.
// id는 어느 일정인지, revision은 어느 시점의 내용인지 가리켜요. 제목을 바꾸면 같은 id의 판 번호가 올라가요.
export type Schedule = ScheduleDetails & {
  recurring?: boolean
  occurrenceLabel?: OccurrenceLabel | null
  id: number
  date: string
  endDate?: string | null
  startTime: string
  endTime: string | null
  title: string
  remindMinutes: number | null
  privateToMe: boolean
  revision: number
  completed?: boolean
  spoonReward?: number
}

// 보상 스푼 잔액은 일정의 예상 부담과 별개다.
export type SpoonStatus = {
  balance: number // 이번 달 잔액
  earnedThisWeek: number
  weeklyLimit: number
  earnedThisMonth: number
  monthlyLimit: number
}

export type AccessoryItem =
  | 'RIBBON' | 'WOOD_STAND' | 'MUSHROOM' | 'BELL' | 'LIGHTS' | 'HOUSE'
  | 'HEART_GLASSES' | 'STAR_GLASSES' | 'PINK_GLASSES' | 'DAISY_GLASSES' | 'BLUE_GLASSES' | 'OVAL_GLASSES'
  | 'BOW_GLASSES' | 'PIXEL_GLASSES' | 'CAT_GLASSES' | 'GOGGLES'
  | 'ROCK' | 'STUMP' | 'SIGN' | 'FENCE' | 'BOW' | 'STAR' | 'MOON' | 'CLOUD' | 'LANTERN' | 'STREET_LAMP'
  | 'WATERING_CAN' | 'BEE' | 'LADYBUG' | 'BUTTERFLY' | 'CHICK' | 'FROG' | 'FLOWER_HAT' | 'PARTY_HAT'
  | 'PARASOL' | 'CAT' | 'RABBIT' | 'PANDA' | 'PIG' | 'WINDMILL' | 'CROWN' | 'CRYSTAL'
  | 'SPROUT_PLATE' | 'FLOWER_STAND' | 'CLOVER_STAND' | 'CAT_STAND'
  | 'STUMP_POT' | 'TEA_BOWL' | 'BASKET' | 'ROCK_POT' | 'TEACUP' | 'WOODEN_BOX' | 'WATERING_POT'
  | 'STONE_POT' | 'FISHBOWL' | 'MUSHROOM_POT' | 'CAT_POT' | 'GLASS_BALL' | 'CAULDRON' | 'RIBBON_POT'
  | 'STAR_ROCK' | 'STAR_BARREL'
export type ShopItem = 'WATER' | 'NUTRIENT' | 'FLOWER_SEED' | AccessoryItem

export type Shop = {
  spoons: SpoonStatus
  // owned는 이번 달 미사용 수량, complete는 이번 달 추가 구매가 필요 없는 상태다.
  products: { item: ShopItem; price: number; owned: number; complete: boolean }[]
}

export type KokedamaStage = 'EARLY' | 'MIDDLE' | 'LATE'
export type KokedamaColor = 'GREEN' | 'LIME' | 'TEAL' | 'PINK' | 'PURPLE' | 'YELLOW'

export type KokedamaView = {
  month: string // 예: 2026-12
  stage: KokedamaStage
  waterUsed: number
  waterLeft: number
  color: KokedamaColor
  ownedColors: KokedamaColor[]
  nutrientLeft: number
  accessories: { item: AccessoryItem; attached: boolean }[]
  flower?: Flower | null // 값이 없으면 원본 그림의 꽃을 쓴다.
  seedUsed?: number
  seedLeft?: number
}

// 지난 달의 이끼풀은 조회만 가능하다.
export type ShelvedKokedama = {
  month: string
  stage: KokedamaStage | 'RESTING' // RESTING은 활동이 없던 달이다.
  color: KokedamaColor
  accessories: AccessoryItem[]
  flower?: Flower | null
}

export type Flower =
  | 'CHERRY' | 'MUGUET' | 'HYDRANGEA' | 'SUNFLOWER' | 'LAVENDER'
  | 'LILY' | 'ROSE' | 'DAISY' | 'COSMOS' | 'MAPLE'
  | 'MUM' | 'POINSETTIA' | 'SNOW' | 'STARPOPPY' | 'COTTON'
  | 'BALLOON' | 'CAMPANULA' | 'STARLILY' | 'CRYSTAL' | 'MOONLOTUS'
  | 'ROUND' | 'BLADE' | 'SPLIT' | 'PAD' | 'SERRATED'

export type CompletionResult = {
  schedule: Schedule
  grantedSpoons: number
  alreadyRewarded: boolean
  spoons: SpoonStatus
}

// 팀 캘린더에 보이는 일정 하나. 알림 설정은 오지 않는다.
// 남의 "나만 보기" 일정은 title 이 "비공개 일정"으로, id 는 null 로 온다 (privateToMe = true)
export type TeamSchedule = ScheduleDetails & {
  id: number | null
  date: string
  endDate?: string | null
  startTime: string
  endTime: string | null
  title: string
  privateToMe: boolean
}

// 내가 수락한 팀원의 모임. 제목과 메모는 받지 않는다.
export type Meeting = { allDay?: boolean; id: number; host: string; date: string; start: string; endDate: string | null; end: string | null }

export type MonthData = {
  meetings?: Meeting[]
  month: string
  labels: Label[]
  dayLabels: DayLabel[]
  schedules: Schedule[]
}

// 팀원 한 명
export type Member = {
  id: number
  nickname: string
}

// 팀 하나
export type Team = {
  id: number
  name: string
  inviteCode: string
  members: Member[]
}

// 팀 캘린더에서 팀원 한 명의 한 달 치
export type MemberMonth = {
  userId: number
  nickname: string
  labels: Label[]
  dayLabels: DayLabel[]
  schedules: TeamSchedule[]
}

// 팀 캘린더 한 달 치. teamId, teamName = 어느 팀의 달력인지 (서버가 지금 내 팀으로 찾은 팀)
// 배열 안에 배열이 또 있어요. 팀 한 달 → members에서 한 사람 선택 → 그 사람의 schedules에서 일정 선택 순서예요.
// 개인 일정의 id가 항상 있는 Schedule과 다르게 남의 비공개 일정은 TeamSchedule의 id가 null일 수 있어요.
export type TeamMonth = {
  month: string
  teamId: number
  teamName: string
  members: MemberMonth[]
}

// 알림 하나. createdAt = "2026-12-09 13:50"
export type NotificationItem = {
  id: number
  message: string
  createdAt: string
  read: boolean
}

// 내 알림 목록 (최근 30개)과 안 읽은 수
// 읽지 않은 알림의 총개수와 화면으로 보낸 목록 길이는 다를 수 있어요. 종에 표시할 숫자는 unreadCount를 써요.
export type NotificationList = {
  unreadCount: number
  items: NotificationItem[]
}

// 설정의 라벨 하나. dayCount = 내 날짜 몇 개에 붙어 있는지
export type LabelSetting = {
  id: number
  name: string
  color: string
  dayCount: number
  spoonReward: number
  spoonMin: number
  spoonMax: number
  scheduleCount?: number
}

// 라벨 관리에서 무언가를 바꾼 뒤 서버가 돌려주는 값
export type LabelList = {
  labels: LabelSetting[]
  other: LabelSetting // ID가 -1인 기타 라벨은 보상만 수정할 수 있다.
  limit: number
}

// 고를 수 있는 상황 하나와 그 상황의 기본 라벨 (설문 화면과 같은 모양)
export type SituationOption = {
  code: string
  name: string
  labels: { name: string; color: string }[]
}

// 추천 목록의 항목 하나 (예: "김치볶음밥")
export type RecommendItem = {
  id: number
  title: string
}

// 추천 목록 하나 (예: "저녁 메뉴")와 그 안의 항목들
export type RecommendCategory = {
  id: number
  name: string
  items: RecommendItem[]
}

// 추천 화면이 받는 값. ready = 내 상황의 기본 목록을 이미 받았는지 (false 면 POST /api/recommend/start 로 받는다)
// ready를 보면 목록이 비어 있는 이유를 구별할 수 있어요. 이미 시작한 사용자가 항목을 지웠다면
// 빈 배열만 보고 처음 방문한 줄 알고 기본 항목을 다시 만들어서는 안 돼요. 아래 면접 질문도 같은 구조예요.
export type RecommendData = {
  ready: boolean
  categories: RecommendCategory[]
  itemLimit: number // 한 목록의 최대 항목 수
  titleMax: number // 항목 이름 최대 글자 수
}

// 면접 질문 하나. answer = 적어 둔 답 (없으면 빈 글자), answerRevision = 답을 저장한 횟수 (답을 저장할 때 다시 보낸다),
// practiceCount = 연습한 횟수, lastPracticedOn = 마지막으로 연습한 날 "2026-12-09" (없으면 null)
// 답 저장과 타이머 연습은 따로 기록해요. 답을 고친 횟수가 늘었다고 연습을 마친 횟수도 늘어난 건 아니에요.
export type InterviewQuestion = {
  id: number
  question: string
  answer: string
  answerRevision: number
  practiceCount: number
  lastPracticedOn: string | null
}

// 면접 연습 화면이 받는 값. ready = 내 상황의 기본 질문을 이미 받았는지 (false 면 POST /api/interview/start 로 받는다)
export type InterviewData = {
  ready: boolean
  questions: InterviewQuestion[]
  limit: number // 최대 질문 수
  questionMax: number // 질문 최대 글자 수
  answerMax: number // 답 최대 글자 수
}

// 목표 하나. targetDate = "2027-03-31" (없으면 null), done = 다 했는지
export type Goal = {
  id: number
  title: string
  targetDate: string | null
  done: boolean
}

// 목표 화면이 받는 값. goals 는 만든 순서로 온다 (보여 줄 순서는 goals.ts 의 sortGoals 가 정한다)
export type GoalList = {
  goals: Goal[]
  limit: number // 최대 목표 수
  titleMax: number // 목표 이름 최대 글자 수
}

// 설정 화면을 열 때 한 번에 받는 값
// emailNotify는 본인의 선택이고 mailAvailable은 서버에서 설정한 발송 가능 여부예요.
// 예를 들어 받기를 원한다고 해도 서버의 발송 설정이 비어 있다면 메일을 전송할 수 없어요.
export type SettingsData = {
  user: User
  emailNotify: boolean
  mailAvailable: boolean // 지금 서버가 메일을 보낼 수 있는지
  situations: SituationOption[]
  useTypes: { code: string; name: string }[]
  labels: LabelSetting[]
  otherLabel: LabelSetting
  labelLimit: number
  labelNameMax: number
  teamName: string | null // 지금 들어가 있는 팀 (없으면 null)
}
