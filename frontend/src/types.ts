import type { User } from './api'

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
}

// 내 일정 하나. startTime, endTime = "09:30". endTime 은 없을 수 있다.
// remindMinutes = 시작 몇 분 전에 알릴지 (null = 알림 없음), privateToMe = "나만 보기" 일정인지,
// revision = 판 번호. 고치기·지우기 때 그대로 돌려보낸다 (그사이 다른 화면에서 바뀌었으면 서버가 409 로 막는다)
export type ScheduleDetails = {
  memo?: string | null
  memoShared?: boolean
  address?: string | null
  meetingUrl?: string | null
  eventColor?: string | null
}
export type Schedule = ScheduleDetails & {
  id: number
  date: string
  endDate?: string | null
  startTime: string
  endTime: string | null
  title: string
  remindMinutes: number | null
  privateToMe: boolean
  revision: number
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

// 이 달과 겹치는 일정은 한 건씩 받는다. date와 endDate는 화면에 자르기 전 실제 기간이다.
export type MonthData = {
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
}

// 라벨 관리에서 무언가를 바꾼 뒤 서버가 돌려주는 값
export type LabelList = {
  labels: LabelSetting[]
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
export type RecommendData = {
  ready: boolean
  categories: RecommendCategory[]
  itemLimit: number // 한 목록의 최대 항목 수
  titleMax: number // 항목 이름 최대 글자 수
}

// 면접 질문 하나. answer = 적어 둔 답 (없으면 빈 글자), answerRevision = 답을 저장한 횟수 (답을 저장할 때 다시 보낸다),
// practiceCount = 연습한 횟수, lastPracticedOn = 마지막으로 연습한 날 "2026-12-09" (없으면 null)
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
export type SettingsData = {
  user: User
  emailNotify: boolean
  mailAvailable: boolean // 지금 서버가 메일을 보낼 수 있는지
  situations: SituationOption[]
  useTypes: { code: string; name: string }[]
  labels: LabelSetting[]
  labelLimit: number
  labelNameMax: number
  teamName: string | null // 지금 들어가 있는 팀 (없으면 null)
}
