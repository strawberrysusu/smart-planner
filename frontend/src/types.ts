import type { User } from './api.ts'

export type Label = {
  id: number
  name: string
  color: string
}

export type DayLabel = {
  date: string
  labelId: number
  customName?: string | null
  customColor?: string | null
  customRevision?: string | null
}

export type OccurrenceLabel = { labelId: number; customName: string; customColor: string }

export type ScheduleDetails = {
  memo?: string | null
  memoShared?: boolean
  address?: string | null
  meetingUrl?: string | null
  eventColor?: string | null
}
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
}

export type TeamSchedule = ScheduleDetails & {
  labelId?: number | null // 일정에 따로 정한 라벨 번호. 기타는 이름 없이 -1만 와요
  id: number | null
  date: string
  endDate?: string | null
  startTime: string
  endTime: string | null
  title: string
  privateToMe: boolean
}

export type MonthData = {
  month: string
  labels: Label[]
  dayLabels: DayLabel[]
  schedules: Schedule[]
}

export type Member = {
  id: number
  nickname: string
}

export type Team = {
  id: number
  name: string
  inviteCode: string
  members: Member[]
}

export type MemberMonth = {
  userId: number
  nickname: string
  labels: Label[]
  dayLabels: DayLabel[]
  schedules: TeamSchedule[]
}

export type TeamMonth = {
  month: string
  teamId: number
  teamName: string
  members: MemberMonth[]
}

export type NotificationItem = {
  id: number
  message: string
  createdAt: string
  read: boolean
}

export type NotificationList = {
  unreadCount: number
  items: NotificationItem[]
}

export type LabelSetting = {
  id: number
  name: string
  color: string
  dayCount: number
}

export type LabelList = {
  labels: LabelSetting[]
  limit: number
}

export type SituationOption = {
  code: string
  name: string
  labels: { name: string; color: string }[]
}

export type RecommendItem = {
  id: number
  title: string
}

export type RecommendCategory = {
  id: number
  name: string
  items: RecommendItem[]
}

export type RecommendData = {
  ready: boolean
  categories: RecommendCategory[]
  itemLimit: number
  titleMax: number
}

export type InterviewQuestion = {
  id: number
  question: string
  answer: string
  answerRevision: number
  practiceCount: number
  lastPracticedOn: string | null
}

export type InterviewData = {
  ready: boolean
  questions: InterviewQuestion[]
  limit: number
  questionMax: number
  answerMax: number
}

export type Goal = {
  id: number
  title: string
  targetDate: string | null
  done: boolean
}

export type GoalList = {
  goals: Goal[]
  limit: number
  titleMax: number
}

export type SettingsData = {
  user: User
  emailNotify: boolean
  mailAvailable: boolean
  situations: SituationOption[]
  useTypes: { code: string; name: string }[]
  labels: LabelSetting[]
  labelLimit: number
  labelNameMax: number
  teamName: string | null
}
