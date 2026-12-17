import assert from 'node:assert/strict'
import { test } from 'node:test'
import { openSync } from 'fontkit'
import { audit, scan, shapes } from '../scripts/material-symbols.mjs'

test('Material Symbols: 배포 폰트에서 소스와 보존 목록의 이름이 한 글리프로 표시된다', () => {
  const { names, missing, unlisted } = audit()
  assert.ok(names.includes('check_box') && names.includes('mic') && names.includes('style'))
  assert.deepEqual({ missing, unlisted }, { missing: [], unlisted: [] },
    `폰트 누락: ${missing.join(', ')} / 목록 누락: ${unlisted.join(', ')}. frontend/README.md의 폰트 재생성 절차를 확인하세요.`)
})

test('Material Symbols: 열지 않은 분기, 객체, 튜플, 상수, props, 번역 데이터도 검사한다', () => {
  const { names } = scan('fixture.tsx', `
    const items = [{icon: 'devices'}]
    const translations = { ja: { icon: 'flag' } }
    const batteryIcon = low ? 'battery_alert' : full ? 'battery_charging_full' : 'battery_charging_60'
    const icons = { a: 'edit', b: 'delete' }
    const cls = 'material-symbols-outlined'
    const hidden = false && <>
      <span className={cls}>add</span>
      <span className={SETTINGS_ROW_ICON}>{delta < 0 ? 'chevron_left' : 'chevron_right'}</span>
      <span className="material-symbols-outlined">{batteryIcon}</span>
      <span className="material-symbols-outlined">{icons[mode]}</span>
      <Row icon="schedule" />
      {([['team', 'group_add']] as const).map(([panel, icon]) => <Row icon={icon} />)}
    </>`)
  assert.deepEqual([...names].sort(), ['add', 'battery_alert', 'battery_charging_60', 'battery_charging_full',
    'chevron_left', 'chevron_right', 'delete', 'devices', 'edit', 'flag', 'group_add', 'schedule'])
  assert.deepEqual([...scan('index.html', '<i class="material-symbols-outlined">home</i>').names], ['home'])
  assert.deepEqual([...scan('a.css', `.material-symbols-outlined::before { content: 'close' }`).names], ['close'])
  assert.deepEqual([...scan('a.java', 'Map.of("icon", "calendar_month")').names], ['calendar_month'])
  assert.deepEqual([...scan('ja.json', '{"icon":"settings"}').names], ['settings'])
})

test('Material Symbols: 없는 리가처와 해석할 수 없는 동적 이름은 통과시키지 않는다', () => {
  const font = openSync('src/assets/fonts/material-symbols-outlined.woff2')
  assert.equal(shapes(font, 'check_box'), true)
  assert.equal(shapes(font, 'check_box_missing_for_test'), false)
  assert.equal(shapes(font, 'x'), false)
  assert.throws(() => scan('fixture.tsx', '<span className="material-symbols-outlined">{getUnknownName()}</span>'), /unresolved/)
})

test('Material Symbols: 룰렛의 튜플 열과 배열 끝의 추가 아이콘을 모두 추적한다', () => {
  const source = `const rows = [['mic', 5], ['edit', 10]] as const
    const icons = [...rows.map(([icon]) => icon), 'style']
    icons.map((icon, i) => <span className="material-symbols-outlined">{icon}</span>)`
  assert.deepEqual([...scan('wheel.tsx', source).names].sort(), ['edit', 'mic', 'style'])
  assert.throws(() => scan('wheel.tsx', source.replace("'style'", 'unknown()')), /unresolved/)
})
