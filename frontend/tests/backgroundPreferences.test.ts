import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Window } from 'happy-dom'

test('눈 내리기는 기본 켜짐이고 토글 및 투명도 양 끝값이 새로고침 후에도 유지된다', async t => {
  const win = new Window({ url: 'http://localhost/' })
  Object.assign(globalThis, { window: win })
  t.after(async () => {
    Reflect.deleteProperty(globalThis, 'window')
    await win.happyDOM.close()
  })

  let settings = await import('../src/settingsPreferences.ts')
  assert.equal(settings.getSettingsPreferences().winterBackground, true)
  for (const enabled of [false, true]) {
    settings.updatePreference('winterBackground', enabled)
    settings.updatePreference('photoShade', enabled ? 100 : 0)
    assert.equal(settings.getSettingsPreferences().winterBackground, enabled)
    settings = await import(`../src/settingsPreferences.ts?reload=${enabled}`)
    assert.equal(settings.getSettingsPreferences().photoShade, enabled ? 100 : 0)
    assert.equal(settings.getSettingsPreferences().winterBackground, enabled)
  }
})
