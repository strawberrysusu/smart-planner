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

  const weekNumbersJa = host.querySelector<HTMLElement>('[role="switch"]')
  assert.ok(weekNumbersJa)
  await act(async () => weekNumbersJa.click())
  assert.equal(weekNumbersJa.getAttribute('aria-checked'), 'true')

  const saved = JSON.parse(win.localStorage.getItem('smart-planner:settings:v1') ?? '{}')
  assert.equal(saved.language, 'ja')
  assert.equal(saved.publicHolidays, 'JP')
  assert.equal(saved.weekNumbers, true)
  assert.equal(saved.textSize, 'small')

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

  const { resolveAppearance } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
  assert.equal(resolveAppearance('system', true), 'dark')
  assert.equal(resolveAppearance('system', false), 'light')
  assert.equal(resolveAppearance('light', true), 'light')
  assert.equal(resolveAppearance('dark', false), 'dark')
})

test('시간대는 저장에 성공했을 때만 바꾸고 다른 계정의 늦은 응답은 버린다', async t => {
  const { resetSettingsPreferencesForTest } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
  const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
  const { saveSettingsProof } = await vite.ssrLoadModule('/src/settingsProof.ts')
  resetSettingsPreferencesForTest()
  setCurrentUserId(42)
  saveSettingsProof(crypto.randomUUID(), 60000)
  const original = globalThis.fetch
  const host = doc.createElement('div')
  doc.body.appendChild(host)
  const root = createRoot(host)
  t.after(async () => {
    globalThis.fetch = original
    setCurrentUserId(null)
    await act(async () => root.unmount())
    host.remove()
    resetSettingsPreferencesForTest()
  })
  await act(async () => root.render(createElement(SettingsPage, {
    onMeChange() {}, onBack() {}, onLogout() {}, vocaUrl: '',
  })))
  const zone = host.querySelector<HTMLSelectElement>('select[aria-label="시간대"]')
  assert.ok(zone)
  const change = (value: string) => act(async () => {
    zone.value = value
    zone.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  globalThis.fetch = async () => { throw new Error('offline') }
  await change('Europe/London')
  assert.equal(zone.value, 'Asia/Seoul')
  const writes: string[] = []
  globalThis.fetch = async (url, init) => {
    const headers = new Headers(init?.headers)
    if (headers.has('X-Settings-Proof')) writes.push([init?.method, url, headers.get('X-Planner-User')].join(' '))
    return Response.json(JSON.parse(String(init?.body)))
  }
  await change('Europe/London')
  assert.deepEqual(writes, ['PUT /api/settings/timezone 42'])
  assert.equal(zone.value, 'Europe/London')
  globalThis.fetch = async () => {
    setCurrentUserId(43)
    return Response.json({ timezone: 'Asia/Tokyo' })
  }
  await change('Asia/Tokyo')
  assert.equal(zone.value, 'Europe/London')
})
