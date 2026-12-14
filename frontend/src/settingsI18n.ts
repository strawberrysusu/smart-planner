// 이 파일 한눈에 보기: settingsI18n.ts
// 설정 화면에서 고른 언어(ko·en·ja)에 따라 화면에 쓸 단어를 골라 줘요.
// 나라 이름과 언어 이름은 현재 언어에 맞춰 바꾸고, 옆에 원래 이름을 작게 함께 보여 줘요.
// 예를 들어 일본은 English에서는 Japan, 한국어에서는 일본, 日本語에서는 日本으로 보여요.
//
// [왜 표를 직접 적나요?]
// Intl.DisplayNames는 브라우저마다 결과가 조금씩 달라요. 설정 화면은 시험에서도 같은 글자를
// 확인하므로, 세 언어의 이름을 이 파일에 고정해 두면 어느 브라우저에서도 같은 모양이 나와요.

import type {
  AppearanceMode,
  MapApp,
  PublicHolidayCountry,
  SettingsLanguage,
  TextSize,
  TimeZoneId,
  WeekStartDay,
} from './settingsPreferences'

// 설정 화면에서 함께 쓰는 문장 묶음이에요. 화면 부품은 settingsText(언어)로 한 묶음을 받아요.
export type SettingsText = {
  backLabel: string
  eyebrow: string
  title: string
  lead: string
  accountGroup: string
  accountTitle: string
  accountHint: string
  learningGroup: string
  interview: string
  vocabulary: string
  java: string
  logout: string
  openInNewTab: string
  note: string
  translationNotice: string
  accountLanguageNotice: string
  generalGroup: string
  generalDesc: string
  calendarGroup: string
  calendarDesc: string
  notificationsGroup: string
  notificationsDesc: string
  accessibilityGroup: string
  accessibilityDesc: string
  language: string
  languageHint: string
  holidays: string
  holidaysHint: string
  weekStart: string
  weekStartHint: string
  weekNumbers: string
  weekNumbersHint: string
  lunar: string
  lunarHint: string
  timeZone: string
  timeZoneHint: string
  autoComplete: string
  autoCompleteHint: string
  mapApp: string
  mapAppHint: string
  appNotifications: string
  appNotificationsHint: string
  todaysEvents: string
  todaysEventsHint: string
  textSize: string
  textSizeHint: string
  appearance: string
  appearanceHint: string
  saturdayBlue: string
  saturdayBlueHint: string
}

const TEXT: Record<SettingsLanguage, SettingsText> = {
  ko: {
    backLabel: '돌아가기',
    eyebrow: '환경 설정',
    title: '설정',
    lead: '달력과 화면을 내게 맞게 조정해요.',
    accountGroup: '계정',
    accountTitle: '계정 및 달력 설정',
    accountHint: '프로필, 비밀번호, 알림, 라벨 관리',
    learningGroup: '학습',
    interview: '면접 연습',
    vocabulary: '일본어 단어 학습',
    java: '자바 체험 학습',
    logout: '로그아웃',
    openInNewTab: '새 탭에서 열기',
    note: '고른 설정은 이 브라우저에 저장돼요.',
    translationNotice: '',
    accountLanguageNotice: '',
    generalGroup: '일반',
    generalDesc: '앱에서 쓰는 언어를 골라요.',
    calendarGroup: '달력',
    calendarDesc: '날짜를 보여 주는 방식을 정해요.',
    notificationsGroup: '알림',
    notificationsDesc: '새 일정과 오늘의 일정을 알려 줘요.',
    accessibilityGroup: '접근성',
    accessibilityDesc: '글자와 화면 색을 읽기 편하게 맞춰요.',
    language: '언어',
    languageHint: '메뉴와 안내 문구에 쓸 언어예요.',
    holidays: '공휴일',
    holidaysHint: '빨간 날로 표시할 나라를 골라요.',
    weekStart: '한 주 시작',
    weekStartHint: '달력에서 한 주가 시작하는 요일이에요.',
    weekNumbers: '주 번호',
    weekNumbersHint: '기본은 꺼짐이에요. 달력 왼쪽에 주차 번호를 보여 줘요.',
    lunar: '음력 달력',
    lunarHint: '날짜 아래에 음력 날짜를 함께 보여 줘요.',
    timeZone: '시간대',
    timeZoneHint: '일정 시각을 해석할 기준 시간대예요.',
    autoComplete: '일정 자동 완성',
    autoCompleteHint: '제목을 입력할 때 최근에 쓴 일정으로 채워 줘요.',
    mapApp: '기본 지도 앱',
    mapAppHint: '일정의 장소를 열 때 쓸 지도예요.',
    appNotifications: '앱 알림',
    appNotificationsHint: '새 일정, 초대, 변경 소식을 이 기기에서 받아요.',
    todaysEvents: '오늘의 일정',
    todaysEventsHint: '아침에 오늘 일정을 한 번에 알려 줘요.',
    textSize: '글자 크기',
    textSizeHint: '기본은 작게예요.',
    appearance: '화면 모드',
    appearanceHint: '기기 설정을 따르거나 라이트·다크 모드를 골라요.',
    saturdayBlue: '토요일 파란색',
    saturdayBlueHint: '토요일 날짜를 파란색으로 표시해요.',
  },
  en: {
    backLabel: 'Back',
    eyebrow: 'Preferences',
    title: 'Settings',
    lead: 'Adjust your calendar and display.',
    accountGroup: 'Account',
    accountTitle: 'Account & Calendar',
    accountHint: 'Profile, password, notifications, labels',
    learningGroup: 'Learning',
    interview: 'Interview practice',
    vocabulary: 'Japanese vocabulary',
    java: 'Java practice',
    logout: 'Log out',
    openInNewTab: 'Open in a new tab',
    note: 'Your choices are saved in this browser.',
    translationNotice: 'Full app translation is still in progress. For now, setting names and country/language names follow your language.',
    accountLanguageNotice: 'The account forms are still shown in Korean.',
    generalGroup: 'General',
    generalDesc: 'Choose the language used in the app.',
    calendarGroup: 'Calendar',
    calendarDesc: 'Choose how dates are shown.',
    notificationsGroup: 'Notifications',
    notificationsDesc: 'Get notified about new and today’s events.',
    accessibilityGroup: 'Accessibility',
    accessibilityDesc: 'Make text and colors easier to read.',
    language: 'Language',
    languageHint: 'Language for menus and messages.',
    holidays: 'Public holidays',
    holidaysHint: 'Choose the country whose holidays are marked.',
    weekStart: 'Week starts on',
    weekStartHint: 'The day a week starts in the calendar.',
    weekNumbers: 'Week numbers',
    weekNumbersHint: 'Off by default. Show week numbers on the calendar.',
    lunar: 'Lunar calendar',
    lunarHint: 'Show the lunar date under the date.',
    timeZone: 'Time zone',
    timeZoneHint: 'Time zone used to interpret event times.',
    autoComplete: 'Event auto complete',
    autoCompleteHint: 'Suggest recent events when typing a title.',
    mapApp: 'Default map app',
    mapAppHint: 'Map app used to open event locations.',
    appNotifications: 'App notifications',
    appNotificationsHint: 'Get new event, invite, and change alerts on this device.',
    todaysEvents: 'Today’s Events',
    todaysEventsHint: 'Get a morning summary of today’s events.',
    textSize: 'Text size',
    textSizeHint: 'Small by default.',
    appearance: 'Appearance',
    appearanceHint: 'Follow your device or choose light or dark mode.',
    saturdayBlue: 'Saturday in blue',
    saturdayBlueHint: 'Show Saturday dates in blue.',
  },
  ja: {
    backLabel: '戻る',
    eyebrow: '環境設定',
    title: '設定',
    lead: 'カレンダーと画面を自分に合わせます。',
    accountGroup: 'アカウント',
    accountTitle: 'アカウントとカレンダー設定',
    accountHint: 'プロフィール、パスワード、通知、ラベル管理',
    learningGroup: '学習',
    interview: '面接練習',
    vocabulary: '日本語単語学習',
    java: 'Java体験学習',
    logout: 'ログアウト',
    openInNewTab: '新しいタブで開く',
    note: '選んだ設定はこのブラウザに保存されます。',
    translationNotice: '画面全体の翻訳は準備中です。今は設定名と国・言語名だけが選択した言語で表示されます。',
    accountLanguageNotice: 'アカウント入力画面はまだ韓国語で表示されます。',
    generalGroup: '一般',
    generalDesc: 'アプリで使う言語を選びます。',
    calendarGroup: 'カレンダー',
    calendarDesc: '日付の表示方法を決めます。',
    notificationsGroup: '通知',
    notificationsDesc: '新しい予定と今日の予定をお知らせします。',
    accessibilityGroup: 'アクセシビリティ',
    accessibilityDesc: '文字と画面の色を読みやすく調整します。',
    language: '言語',
    languageHint: 'メニューや案内に使う言語です。',
    holidays: '祝日',
    holidaysHint: '赤い日として表示する国を選びます。',
    weekStart: '週の始まり',
    weekStartHint: 'カレンダーで週が始まる曜日です。',
    weekNumbers: '週番号',
    weekNumbersHint: '初期設定はオフです。カレンダーの左側に週番号を表示します。',
    lunar: '旧暦',
    lunarHint: '日付の下に旧暦の日付も表示します。',
    timeZone: 'タイムゾーン',
    timeZoneHint: '予定の時刻を判断する基準のタイムゾーンです。',
    autoComplete: '予定の自動補完',
    autoCompleteHint: 'タイトル入力時に最近の予定を候補に出します。',
    mapApp: 'デフォルトの地図アプリ',
    mapAppHint: '予定の場所を開くときに使う地図です。',
    appNotifications: 'アプリ通知',
    appNotificationsHint: '新しい予定・招待・変更のお知らせをこの端末で受け取ります。',
    todaysEvents: '今日の予定',
    todaysEventsHint: '朝に今日の予定をまとめてお知らせします。',
    textSize: '文字サイズ',
    textSizeHint: '初期設定は小です。',
    appearance: '画面モード',
    appearanceHint: '端末設定に従うか、ライト・ダークモードを選びます。',
    saturdayBlue: '土曜日を青で表示',
    saturdayBlueHint: '土曜日の日付を青で表示します。',
  },
}

export function settingsText(language: SettingsLanguage): SettingsText {
  return TEXT[language]
}

// 국기 그림에 쓰는 나라 코드예요. 언어와 나라가 같은 국기를 써요 (영어 ↔ 미국).
export type FlagCountry = 'KR' | 'JP' | 'US'

export type FlagChoice<T extends string> = {
  value: T
  country: FlagCountry
  label: string
  secondary?: string
}

// 언어 목록: 지금 고른 언어로 이름을 쓰고, 다르면 원래 이름(또는 읽는 법)을 작게 붙여요.
const LANGUAGE_NAMES: Record<SettingsLanguage, Record<SettingsLanguage, string>> = {
  ko: { ko: '한국어', ja: '일본어', en: '영어' },
  en: { ko: 'Korean', ja: 'Japanese', en: 'English' },
  ja: { ko: '韓国語', ja: '日本語', en: '英語' },
}
const LANGUAGE_NATIVE: Record<SettingsLanguage, { name: string; reading?: string }> = {
  ko: { name: '한국어' },
  ja: { name: '日本語', reading: 'にほんご' },
  en: { name: 'English' },
}

export function languageChoices(language: SettingsLanguage): FlagChoice<SettingsLanguage>[] {
  return (['ko', 'ja', 'en'] as const).map((code) => {
    const label = LANGUAGE_NAMES[language][code]
    const native = LANGUAGE_NATIVE[code]
    const secondary = code === 'ja' && language === 'ja'
      ? native.reading
      : native.name !== label ? native.name : undefined
    return {
      value: code,
      country: code === 'ko' ? 'KR' : code === 'ja' ? 'JP' : 'US',
      label,
      secondary,
    }
  })
}

// 공휴일 나라 목록도 같은 방식이에요. 예: Japan ↔ 일본 ↔ 日本(にほん)
const HOLIDAY_NAMES: Record<SettingsLanguage, Record<PublicHolidayCountry, string>> = {
  ko: { KR: '대한민국', JP: '일본', US: '미국' },
  en: { KR: 'South Korea', JP: 'Japan', US: 'United States' },
  ja: { KR: '韓国', JP: '日本', US: 'アメリカ合衆国' },
}
const HOLIDAY_NATIVE: Record<PublicHolidayCountry, { name: string; reading?: string }> = {
  KR: { name: '대한민국' },
  JP: { name: '日本', reading: 'にほん' },
  US: { name: 'United States' },
}

export function holidayChoices(language: SettingsLanguage): FlagChoice<PublicHolidayCountry>[] {
  return (['KR', 'JP', 'US'] as const).map((code) => {
    const label = HOLIDAY_NAMES[language][code]
    const native = HOLIDAY_NATIVE[code]
    const secondary = code === 'JP' && language === 'ja'
      ? native.reading
      : native.name !== label ? native.name : undefined
    return { value: code, country: code, label, secondary }
  })
}

// 국기가 필요 없는 나머지 드롭다운의 이름표예요.
export const WEEKDAY_LABELS: Record<SettingsLanguage, Record<WeekStartDay, string>> = {
  ko: {
    sunday: '일요일', monday: '월요일', tuesday: '화요일', wednesday: '수요일',
    thursday: '목요일', friday: '금요일', saturday: '토요일',
  },
  en: {
    sunday: 'Sunday', monday: 'Monday', tuesday: 'Tuesday', wednesday: 'Wednesday',
    thursday: 'Thursday', friday: 'Friday', saturday: 'Saturday',
  },
  ja: {
    sunday: '日曜日', monday: '月曜日', tuesday: '火曜日', wednesday: '水曜日',
    thursday: '木曜日', friday: '金曜日', saturday: '土曜日',
  },
}

export const TIME_ZONE_LABELS: Record<SettingsLanguage, Record<TimeZoneId, string>> = {
  ko: {
    'Asia/Seoul': '서울 (GMT+9)',
    'Asia/Tokyo': '도쿄 (GMT+9)',
    'America/New_York': '뉴욕 (GMT-5)',
    'America/Los_Angeles': 'LA (GMT-8)',
    'Europe/London': '런던 (GMT+0)',
  },
  en: {
    'Asia/Seoul': 'Seoul (GMT+9)',
    'Asia/Tokyo': 'Tokyo (GMT+9)',
    'America/New_York': 'New York (GMT-5)',
    'America/Los_Angeles': 'Los Angeles (GMT-8)',
    'Europe/London': 'London (GMT+0)',
  },
  ja: {
    'Asia/Seoul': 'ソウル (GMT+9)',
    'Asia/Tokyo': '東京 (GMT+9)',
    'America/New_York': 'ニューヨーク (GMT-5)',
    'America/Los_Angeles': 'ロサンゼルス (GMT-8)',
    'Europe/London': 'ロンドン (GMT+0)',
  },
}

export const MAP_APP_LABELS: Record<SettingsLanguage, Record<MapApp, string>> = {
  ko: { google: 'Google Maps', apple: 'Apple Maps', naver: '네이버 지도', kakao: '카카오맵' },
  en: { google: 'Google Maps', apple: 'Apple Maps', naver: 'Naver Map', kakao: 'Kakao Map' },
  ja: { google: 'Google Maps', apple: 'Apple Maps', naver: 'Naver 地図', kakao: 'Kakao 地図' },
}

export const TEXT_SIZE_LABELS: Record<SettingsLanguage, Record<TextSize, string>> = {
  ko: { small: '작게 (기본)', medium: '보통', large: '크게', xlarge: '아주 크게' },
  en: { small: 'Small (default)', medium: 'Medium', large: 'Large', xlarge: 'Extra large' },
  ja: { small: '小 (デフォルト)', medium: '標準', large: '大', xlarge: '特大' },
}

export const APPEARANCE_LABELS: Record<SettingsLanguage, Record<AppearanceMode, string>> = {
  ko: { system: '기기 설정 사용', light: '라이트 모드', dark: '다크 모드' },
  en: { system: 'Use device settings', light: 'Light mode', dark: 'Dark mode' },
  ja: { system: '端末設定を使用', light: 'ライトモード', dark: 'ダークモード' },
}
