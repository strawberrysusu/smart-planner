import type { User } from './api.ts'
import type { SocialProvider } from './socialCallback.ts'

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
  important?: boolean
  allDay?: boolean
  memo?: string | null
  memoShared?: boolean
  address?: string | null
  meetingUrl?: string | null
  eventColor?: string | null
}
export type Schedule = ScheduleDetails & {
  suggestedWalk?: boolean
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
  teamIds?: number[]
}

export type Achievement = {
  id: 'FIRST_EVENT' | 'TEAM' | 'STREAK' | 'WEEK' | 'HALF_MONTH'
  progress: number
  goal: number
}

export type MonthlyBadge = {
  id: keyof typeof import('./monthlyBadges.ts').monthlyBadges
  tier: 'EASY' | 'MEDIUM' | 'HARD'
  goal: number
  progress: number
  reward: number
}

export type Growth = {
  badges?: MonthlyBadge[]
  badgeMonth?: string
  achievements: Achievement[]
  dailySprouts: number
  achievementSprouts: number
  activity: number
  target: number
  pendingTarget: number | null
  activatesOn: string | null
  checkedIn: boolean
  mode: 'LIGHT' | 'STEADY' | 'FULL'
  pendingMode: Growth['mode'] | null
  projectedSprouts: 40 | 60 | 80 | 100
  sprouts: number
  hydration: number
  balancedDays: number
  streak: number
  weekDays: number
  monthDays: number
}

export type SpoonStatus = {
  balance: number
  growth: Growth
  enrolled: boolean
  marketUnlocked: boolean
  hasWeeklySetback?: boolean
  unlimited?: boolean // 테스트용 무한 이슬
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
export type ShopItem = 'NUTRIENT' | 'FLOWER_SEED' | AccessoryItem

export type Shop = {
  spoons: SpoonStatus
  // owned는 이번 달 미사용 수량, complete는 이번 달 추가 구매가 필요 없는 상태다.
  products: { item: ShopItem; price: number; owned: number; complete: boolean; locked: boolean; requiredStage: KokedamaStage }[]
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

export type TeamBrief = { id: number; name: string; memberCount: number }

// team은 지금 보는 팀, teams는 들어가 있는 팀 전체다.
export type MyTeam = { team: Team | null; teams?: TeamBrief[] }

export type TeamTask = {
  title: string
  completed: boolean
  dueDate: string | null
}

export type TeamTaskList = {
  id: string
  title: string
  color: string
  tasks: TeamTask[]
}

export type TeamGoal = {
  id: number
  title: string
  targetDate: string | null
  done: boolean
}

export type MemberMonth = {
  userId: number
  nickname: string
  labels: Label[]
  dayLabels: DayLabel[]
  schedules: TeamSchedule[]
  taskLists?: TeamTaskList[]
  goals?: TeamGoal[]
}

export type TeamMonth = {
  month: string
  teamId: number
  teamName: string
  members: MemberMonth[]
}

export type NotificationItem = {
  summaryDate?: string | null
  entries?: { title: string; time: string | null; important: boolean }[] | null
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
  spoonReward: number
  spoonMin: number
  spoonMax: number
  scheduleCount?: number
}

export type LabelList = {
  labels: LabelSetting[]
  other: LabelSetting // ID가 -1인 기타 라벨은 보상만 수정할 수 있다.
  limit: number
  nameMax: number
}

export type SituationOption = {
  code: string
  name: string
  labels: { name: string; color: string }[]
}

export type RecommendItem = {
  id: number
  title: string
  disabled?: boolean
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
  shared?: boolean
  teamIds?: number[]
}

export type SettingsData = {
  user: User
  socialLogins?: { providers: SocialProvider[]; passwordRequired: boolean }
  emailNotify: boolean
  mailAvailable: boolean
  situations: SituationOption[]
  labels: LabelSetting[]
  otherLabel: LabelSetting
  labelLimit: number
  labelNameMax: number
  teamName: string | null
}
