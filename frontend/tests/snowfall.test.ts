import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { createServer } from 'vite'

test('12~2월 설정과 목표에서만 눈이 내리고 설정 아래 면접 연습과 할 일에서는 내리지 않는다', async t => {
  const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
  t.after(() => vite.close())
  const { MonthView } = await vite.ssrLoadModule('/src/ui/components/MonthView.tsx')
  const { showsSnow } = await vite.ssrLoadModule('/src/usePlannerNavigation.ts')
  const { Snowfall } = await vite.ssrLoadModule('/src/PlannerFeaturePanels.tsx')
  const panels = [null, 'settings', 'settings-account', 'settings-interview', 'interview', 'tasks', 'team', 'recommend', 'goals']
  assert.deepEqual(panels.filter(showsSnow), ['settings', 'goals'])
  const calendar = renderToStaticMarkup(createElement(MonthView, { selectedDate: '2026-12-17', events: [], dailyCapacity: 10, floatingAdd: true }))
  assert.doesNotMatch(calendar, /snowfall|with-backdrop/)
  t.mock.timers.enable({ apis: ['Date'] })
  for (let i = 0; i < 12; i++) {
    t.mock.timers.setTime(Date.UTC(2026, i, 15))
    const html = renderToStaticMarkup(createElement(Snowfall))
    assert.equal(html.match(/<svg /g)?.length ?? 0, [0, 1, 11].includes(i) ? 30 : 0)
  }
})
