// 설정 화면의 언어·공휴일 선택이 국기와 함께 보이고, 고른 언어에 따라 단어와 나라 이름이
// 바뀌며, 값이 이 브라우저에 저장되는지 확인해요.
// 서버 요청은 필요 없어요. 메뉴 첫 화면은 GET /api/settings를 부르지 않기 때문이에요.
import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLElement, type HTMLSelectElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/', settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, localStorage: win.localStorage, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: SettingsPage } = await vite.ssrLoadModule('/src/SettingsPage.tsx')

const { loadLanguage } = await vite.ssrLoadModule('/src/languagePacks.ts')
await Promise.all([loadLanguage('en'), loadLanguage('ja')])

after(async () => {
  await vite.close()
  await win.happyDOM.close()
})

const flagCountries = (option: HTMLElement) =>
  Array.from(option.querySelectorAll('svg.settings-flag'), (flag) => flag.getAttribute('data-country'))

test('설정: 국기 목록에서 언어를 고르면 단어와 나라 이름이 그 언어로 바뀐다', async t => {
  // 앞선 검사가 남긴 값을 지워 기본값(주 번호 꺼짐, 글자 크기 작게)부터 확인해요.
  win.localStorage.clear()
  const { resetSettingsPreferencesForTest } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
  resetSettingsPreferencesForTest()

  const host = doc.createElement('div')
  doc.body.appendChild(host)
  const root = createRoot(host)
  t.after(async () => {
    await act(async () => root.unmount())
    host.remove()
  })

  await act(async () => root.render(createElement(SettingsPage, {
    onMeChange() {}, onBack() {}, onLogout() {}, vocaUrl: '',
  })))

  // [role=combobox]는 언어와 공휴일 두 개예요. 처음은 한국어/대한민국이에요.
  const comboboxes = () => [...host.querySelectorAll<HTMLButtonElement>('[role=combobox]')]
  const [language, holidays] = comboboxes()
  assert.ok(language)
  assert.ok(holidays)
  assert.match(language.textContent ?? '', /한국어/)
  assert.equal(flagCountries(language)[0], 'KR')
  assert.match(holidays.textContent ?? '', /대한민국/)
  assert.equal(flagCountries(holidays)[0], 'KR')

  const listOf = (trigger: HTMLButtonElement) => {
    const id = trigger.getAttribute('aria-controls')
    assert.ok(id)
    const list = doc.getElementById(id)
    assert.ok(list)
    return list as HTMLElement
  }
  const optionsOf = (trigger: HTMLButtonElement) =>
    [...listOf(trigger).querySelectorAll<HTMLElement>('[role=option]')]
  const choose = async (trigger: HTMLButtonElement, text: string) => {
    if (listOf(trigger).hidden) await act(async () => trigger.click())
    const option = optionsOf(trigger).find((item) => item.textContent?.includes(text))
    assert.ok(option, `${text} 항목이 있어야 해요.`)
    await act(async () => option.click())
  }

  // 한국어 화면의 언어 목록: 한국어·일본어·영어, 각각 태극기·일본 국기·미국 국기.
  await act(async () => language.click())
  assert.equal(listOf(language).hidden, false)
  const koreanLanguageOptions = optionsOf(language)
  assert.equal(koreanLanguageOptions.length, 3)
  assert.deepEqual(koreanLanguageOptions.map(flagCountries), [['KR'], ['JP'], ['US']])

  const textSize = host.querySelector<HTMLSelectElement>('select[aria-label="글자 크기"]')
  assert.ok(textSize)
  assert.equal(textSize.value, 'small')
  const weekNumbers = host.querySelector<HTMLElement>('[role="switch"]')
  assert.ok(weekNumbers)
  assert.equal(weekNumbers.getAttribute('aria-checked'), 'false')

  // 영어를 고르면 화면 단어도 영어로 바뀌고, 공휴일 이름도 South Korea / Japan / United States가 돼요.
  const { selectedLanguage } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
  assert.equal(selectedLanguage(), undefined)
  await choose(language, '한국어')
  assert.equal(selectedLanguage(), 'ko')
  assert.equal(JSON.parse(win.localStorage.getItem('smart-planner:settings:v1')!).language, 'ko')
  await choose(comboboxes()[0], '영어')
  const [languageEn, holidaysEn] = comboboxes()
  assert.match(languageEn.textContent ?? '', /English/)
  assert.match(holidaysEn.textContent ?? '', /South Korea/)
  assert.match(host.textContent ?? '', /General/)
  assert.match(host.textContent ?? '', /Language/)
  assert.match(host.textContent ?? '', /Calendar/)

  await act(async () => holidaysEn.click())
  const englishHolidayOptions = optionsOf(holidaysEn)
  const englishHolidayText = englishHolidayOptions.map((option) => option.textContent ?? '')
  assert.ok(englishHolidayText[0].includes('South Korea'))
  assert.ok(englishHolidayText[0].includes('대한민국'))
  assert.ok(englishHolidayText[1].includes('Japan'))
  assert.ok(englishHolidayText[1].includes('日本'))
  assert.equal(englishHolidayText[2], 'United States')
  assert.deepEqual(englishHolidayOptions.map(flagCountries), [['KR'], ['JP'], ['US']])
  await choose(holidaysEn, 'Japan')

  // 일본어를 고르면 단어가 일본어로 바뀌고, 日本語 옆에 にほんご가 함께 보여요.
  await choose(comboboxes()[0], 'Japanese')
  const [languageJa, holidaysJa] = comboboxes()
  assert.match(languageJa.textContent ?? '', /日本語/)
  assert.match(holidaysJa.textContent ?? '', /日本/)
  assert.match(host.textContent ?? '', /一般/)
  assert.match(host.textContent ?? '', /言語/)
  assert.match(host.textContent ?? '', /カレンダー/)

  await act(async () => languageJa.click())
  const japaneseLanguageOptions = optionsOf(languageJa)
  assert.deepEqual(japaneseLanguageOptions.map(flagCountries), [['KR'], ['JP'], ['US']])
  assert.match(japaneseLanguageOptions[1].textContent ?? '', /にほんご/)

  await act(async () => holidaysJa.click())
  const japaneseHolidayOptions = optionsOf(holidaysJa)
  assert.match(japaneseHolidayOptions[1].textContent ?? '', /にほん/)
  assert.deepEqual(japaneseHolidayOptions.map(flagCountries), [['KR'], ['JP'], ['US']])

  // 스위치는 언어와 상관없이 같은 자리에서 켜고 끌 수 있어요.
  const weekNumbersJa = host.querySelector<HTMLElement>('[role="switch"]')
  assert.ok(weekNumbersJa)
  await act(async () => weekNumbersJa.click())
  assert.equal(weekNumbersJa.getAttribute('aria-checked'), 'true')

  const saved = JSON.parse(win.localStorage.getItem('smart-planner:settings:v1') ?? '{}')
  assert.equal(saved.language, 'ja')
  assert.equal(saved.publicHolidays, 'JP')
  assert.equal(saved.weekNumbers, true)
  assert.equal(saved.textSize, 'small')

  // 메뉴의 계정·학습 항목은 고른 언어로 바뀌어도 남아 있어요.
  assert.ok([...host.querySelectorAll('button')].some(button => button.textContent.includes('アカウントとカレンダー設定')))
  assert.ok(host.querySelector('a[href="/java-practice.html"]'))
})

test('설정: 언어 목록을 화살표와 Enter로 고르고 Escape로 닫는다', async t => {
  win.localStorage.clear()
  const { resetSettingsPreferencesForTest } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
  resetSettingsPreferencesForTest()

  const host = doc.createElement('div')
  doc.body.appendChild(host)
  const root = createRoot(host)
  t.after(async () => {
    await act(async () => root.unmount())
    host.remove()
  })
  await act(async () => root.render(createElement(SettingsPage, {
    onMeChange() {}, onBack() {}, onLogout() {}, vocaUrl: '',
  })))

  const trigger = host.querySelector<HTMLButtonElement>('[role=combobox]')
  assert.ok(trigger)
  const listId = trigger.getAttribute('aria-controls')
  assert.ok(listId)
  const list = doc.getElementById(listId) as HTMLElement | null
  assert.ok(list)
  const press = (key: string) => act(async () => {
    trigger.dispatchEvent(new win.KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }))
  })

  await press('ArrowDown')
  assert.equal(list.hidden, false)
  assert.ok(trigger.getAttribute('aria-activedescendant'))
  await press('End')
  const last = list.querySelectorAll('[role=option]')[2]
  assert.ok(last)
  assert.equal(trigger.getAttribute('aria-activedescendant'), last.id)

  await press('Escape')
  assert.equal(list.hidden, true)
  assert.match(trigger.textContent ?? '', /한국어/)

  await press('ArrowDown')
  await press('ArrowDown')
  await press('Enter')
  assert.match(trigger.textContent ?? '', /日本語/)
  const saved = JSON.parse(win.localStorage.getItem('smart-planner:settings:v1') ?? '{}')
  assert.equal(saved.language, 'ja')
})

test('설정: 글자 크기와 화면 모드를 바꾸면 문서 전체에 바로 적용된다', async t => {
  win.localStorage.clear()
  const { resetSettingsPreferencesForTest } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
  resetSettingsPreferencesForTest()

  const host = doc.createElement('div')
  doc.body.appendChild(host)
  const root = createRoot(host)
  t.after(async () => {
    await act(async () => root.unmount())
    host.remove()
    resetSettingsPreferencesForTest()
  })
  await act(async () => root.render(createElement(SettingsPage, {
    onMeChange() {}, onBack() {}, onLogout() {}, vocaUrl: '',
  })))

  const rootElement = doc.documentElement
  assert.equal(rootElement.dataset.textSize, 'small')
  assert.equal(rootElement.style.fontSize, '100%')
  assert.equal(rootElement.classList.contains('dark'), false)

  const textSize = host.querySelector<HTMLSelectElement>('select[aria-label="글자 크기"]')
  assert.ok(textSize)
  await act(async () => {
    textSize.value = 'xlarge'
    textSize.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  assert.equal(rootElement.dataset.textSize, 'xlarge')
  assert.equal(rootElement.style.fontSize, '150%')

  const appearance = host.querySelector<HTMLSelectElement>('select[aria-label="화면 모드"]')
  assert.ok(appearance)
  await act(async () => {
    appearance.value = 'dark'
    appearance.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  assert.equal(rootElement.classList.contains('dark'), true)
  assert.equal(rootElement.dataset.appearance, 'dark')
  assert.equal(rootElement.style.colorScheme, 'dark')

  await act(async () => {
    appearance.value = 'light'
    appearance.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  assert.equal(rootElement.classList.contains('dark'), false)
  assert.equal(rootElement.dataset.appearance, 'light')
  assert.equal(rootElement.style.colorScheme, 'light')

  // 기기 설정 모드에서는 기기의 다크/라이트 값을 따르는 함수로 계산해요.
  const { resolveAppearance } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
  assert.equal(resolveAppearance('system', true), 'dark')
  assert.equal(resolveAppearance('system', false), 'light')
  assert.equal(resolveAppearance('light', true), 'light')
  assert.equal(resolveAppearance('dark', false), 'dark')
})
