import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window } from 'happy-dom'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { createServer } from 'vite'

const server = await createServer({
  configFile: false,
  server: { host: '127.0.0.1', port: 0, hmr: false, watch: null },
})
const win = new Window({ settings: { disableCSSFileLoading: true } })
after(async () => {
  await server.close()
  await win.happyDOM.close()
})
await server.listen()
const origin = server.resolvedUrls!.local[0]
const { default: AuthPolicies } = await server.ssrLoadModule('/src/AuthPolicies.tsx')
const form = win.document.createElement('form')
form.innerHTML = renderToStaticMarkup(createElement(AuthPolicies))
const links = [...form.querySelectorAll('a')]

test('안내는 동의나 제출 없이 새 탭에서 안전하게 연다', () => {
  assert.equal(form.querySelector('button, input'), null)
  assert.doesNotMatch(form.textContent, /동의/)
  assert.deepEqual(links.map(link => link.textContent), ['이용약관 안내', '개인정보 처리 안내'])
  for (const link of links) {
    assert.equal(link.target, '_blank')
    assert.ok(link.relList.contains('noopener') && link.relList.contains('noreferrer'))
    assert.match(link.getAttribute('aria-label') ?? '', /새 탭/)
  }
})

test('가입 전에도 각 링크에서 해당 안내 본문과 스타일을 바로 읽을 수 있다', async () => {
  assert.deepEqual(links.map(link => link.getAttribute('href')), ['/terms.html', '/privacy.html'])
  for (const link of links) {
    const response = await fetch(new URL(link.getAttribute('href')!, origin))
    assert.equal(response.status, 200)
    const doc = new win.DOMParser().parseFromString(await response.text(), 'text/html')
    assert.equal(doc.querySelector('main h1')?.textContent, link.textContent)
    const content = doc.querySelector('main')!.textContent
    assert.match(content, /Google/)
    assert.match(content, /나만 보기/)
    assert.match(content, /메일 발송이 설정된 경우/)
    assert.match(content, /6자리/)
    if (link.getAttribute('href') === '/terms.html') {
      assert.match(content, /10분.*5회.*60초/)
      assert.match(content, /처음 들어가는 팀.*참여 전에 등록한 일정.*두 번째 팀부터는.*고른 일정만/)
    }
    if (link.getAttribute('href') === '/privacy.html') {
      assert.match(content, /해시값/)
      assert.match(content, /쿠키/)
      assert.match(content, /주소.*회의 링크/)
      assert.match(content, /공인 IP.*ipwho\.is/)
      assert.match(content, /할 일과 목록.*서버/)
      assert.match(content, /나만 보기.*팀 달력에 표시되지 않아요/)
      assert.match(content, /목록별로.*마감일/)
      assert.match(content, /할 일 메모.*공유되지 않아요/)
      assert.match(content, /목표 전체.*목표일/)
      assert.match(content, /팀을 바꿔도 공유 설정은 유지돼요.*가입 전에/)
      assert.match(content, /여러 팀.*일정은 보여 주기로 고른 팀/)
      assert.match(content, /첫 팀에 들어가면 가입 전에 등록한 일정도.*두 번째 팀부터는.*자동으로 보이지 않아요/)
      assert.match(content, /날짜 라벨은.*모든 팀/)
      assert.match(content, /목록별로 보여 줄 팀을 골라/)
      assert.match(content, /목표도 보여 줄 팀을 골라/)
      assert.match(content, /한 팀에서 나가면 그 팀에만 보이던 일정·목록·목표는 나만 보기로/)
      assert.match(content, /마지막 팀에서 나가도 공유 표시가 남아/)
      assert.doesNotMatch(content, /비공개 일정|팀원에게는 공유되지 않아요/)
    }
    const css = doc.querySelector('link[rel="stylesheet"]')?.getAttribute('href')
    assert.equal(css, '/policies.css')
    const style = await fetch(new URL(css, origin))
    assert.match(style.headers.get('content-type') ?? '', /text\/css/)
  }
})
