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
  completed?: boolean // 완료했는지
  spoonReward?: number // 완료하면 받을 보상 스푼
}

// 보상 스푼 현황 (GET /api/spoons). 예상 부담을 나타내는 스푼과는 다른 값이에요
export type SpoonStatus = {
  balance: number // 이번 달 남은 스푼
  earnedThisWeek: number
  weeklyLimit: number
  earnedThisMonth: number
  monthlyLimit: number
}

// 상점에서 파는 물건의 이름표. 서버의 SpoonShopItem 과 같아요
export type AccessoryItem =
  | 'RIBBON' | 'WOOD_STAND' | 'MUSHROOM' | 'BELL' | 'LIGHTS' | 'HOUSE'
  // 안경
  | 'HEART_GLASSES' | 'STAR_GLASSES' | 'PINK_GLASSES' | 'DAISY_GLASSES' | 'BLUE_GLASSES' | 'OVAL_GLASSES'
  | 'BOW_GLASSES' | 'PIXEL_GLASSES' | 'CAT_GLASSES' | 'GOGGLES'
  // 옆에 놓는 장식
  | 'ROCK' | 'STUMP' | 'SIGN' | 'FENCE' | 'BOW' | 'STAR' | 'MOON' | 'CLOUD' | 'LANTERN' | 'STREET_LAMP'
  | 'WATERING_CAN' | 'BEE' | 'LADYBUG' | 'BUTTERFLY' | 'CHICK' | 'FROG' | 'FLOWER_HAT' | 'PARTY_HAT'
  | 'PARASOL' | 'CAT' | 'RABBIT' | 'PANDA' | 'PIG' | 'WINDMILL' | 'CROWN' | 'CRYSTAL'
  // 받침
  | 'SPROUT_PLATE' | 'FLOWER_STAND' | 'CLOVER_STAND' | 'CAT_STAND'
  // 화분
  | 'STUMP_POT' | 'TEA_BOWL' | 'BASKET' | 'ROCK_POT' | 'TEACUP' | 'WOODEN_BOX' | 'WATERING_POT'
  | 'STONE_POT' | 'FISHBOWL' | 'MUSHROOM_POT' | 'CAT_POT' | 'GLASS_BALL' | 'CAULDRON' | 'RIBBON_POT'
  | 'STAR_ROCK' | 'STAR_BARREL'
export type ShopItem = 'WATER' | 'NUTRIENT' | 'FLOWER_SEED' | AccessoryItem

export type Shop = {
  spoons: SpoonStatus
  // owned = 이번 달에 사서 아직 쓰지 않은 개수, complete = 이번 달에는 더 살 필요가 없는지
  products: { item: ShopItem; price: number; owned: number; complete: boolean }[]
}

export type KokedamaStage = 'EARLY' | 'MIDDLE' | 'LATE'
export type KokedamaColor = 'GREEN' | 'LIME' | 'TEAL' | 'PINK' | 'PURPLE' | 'YELLOW'

// 이번 달 코케다마의 모습과, 아직 쓰지 않은 물건
export type KokedamaView = {
  month: string // 예: 2026-12
  stage: KokedamaStage
  waterUsed: number
  waterLeft: number
  color: KokedamaColor
  ownedColors: KokedamaColor[]
  nutrientLeft: number
  accessories: { item: AccessoryItem; attached: boolean }[]
  flower?: Flower | null // 랜덤 꽃씨로 바꾼 꽃. 비어 있으면 원래 그림의 꽃이에요
  seedUsed?: number // 이번 달에 쓴 랜덤 꽃씨
  seedLeft?: number // 남은 랜덤 꽃씨
}

// 선반에 놓인 지난달 코케다마. 보기만 해요
export type ShelvedKokedama = {
  month: string
  stage: KokedamaStage | 'RESTING' // RESTING은 아무것도 하지 않고 지나간 달이에요
  color: KokedamaColor
  accessories: AccessoryItem[]
  flower?: Flower | null // 그달에 랜덤 꽃씨로 바꾼 꽃. 비어 있으면 원래 그림 그대로예요
}

export type Flower =
  | 'CHERRY' | 'MUGUET' | 'HYDRANGEA' | 'SUNFLOWER' | 'LAVENDER'
  | 'LILY' | 'ROSE' | 'DAISY' | 'COSMOS' | 'MAPLE'
  | 'MUM' | 'POINSETTIA' | 'SNOW' | 'STARPOPPY' | 'COTTON'
  | 'BALLOON' | 'CAMPANULA' | 'STARLILY' | 'CRYSTAL' | 'MOONLOTUS'
  | 'ROUND' | 'BLADE' | 'SPLIT' | 'PAD' | 'SERRATED'

// 일정 완료 버튼의 답
export type CompletionResult = {
  schedule: Schedule
  grantedSpoons: number // 이번에 새로 받은 스푼
  alreadyRewarded: boolean // 전에 이미 보상을 처리한 일정인지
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
export type Meeting = { id: number; host: string; date: string; start: string; endDate: string | null; end: string | null }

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
  spoonReward: number // 이 라벨의 일정을 완료하면 받을 스푼
  spoonMin: number // 고칠 수 있는 가장 작은 값
  spoonMax: number // 고칠 수 있는 가장 큰 값
  scheduleCount?: number
}

export type LabelList = {
  labels: LabelSetting[]
  other: LabelSetting // 번호가 -1인 '기타'. 보상 스푼만 고칠 수 있어요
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
  otherLabel: LabelSetting
  labelLimit: number
  labelNameMax: number
  teamName: string | null
}
