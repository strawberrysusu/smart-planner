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

// 일정 하나. startTime, endTime = "09:30". endTime 은 없을 수 있다.
// remindMinutes = 시작 몇 분 전에 알릴지 (null = 알림 없음)
export type Schedule = {
  id: number
  date: string
  startTime: string
  endTime: string | null
  title: string
  remindMinutes: number | null
}

// 내 캘린더 한 달 치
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
  schedules: Schedule[]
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
}
