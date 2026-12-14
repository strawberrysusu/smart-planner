// 자바 체험 학습의 버튼과 실행 순서를 담당해요. 서버로 입력을 보내지 않고 브라우저 안에서만 계산해요.
// 실제 자바 코드는 docs/team/practice/answers/Answer1TitleCheck.java에 있어요.
// 앞의 다섯 개는 자바 완성본과 같은 순서예요. 마지막 예시는 서버의 글자 계산과 비교할 때 써요.
const cases = [
  ['치과 예약', '치과 예약', '"치과 예약"', '글자 사이의 띄어쓰기 한 칸도 길이에 들어가요. "치과 예약"의 길이는 5예요.'],
  ['빈 문자열', '', '""', '큰따옴표 사이가 비었어요. 글자가 하나도 없으므로 길이는 0이에요.'],
  ['공백 3칸', '   ', '"   "', '빈 문자열과 달리 길이는 3이에요. 그래도 isBlank()는 공백뿐인 글을 비었다고 판단해요.'],
  ['가 50개', '가'.repeat(50), '"가".repeat(50)', 'repeat(50)은 앞에 쓴 글자를 50번 이어요. 원래 조건에서는 50과 50이 같아서 길이 검사에 걸리지 않아요.'],
  ['가 51개', '가'.repeat(51), '"가".repeat(51)', '51은 50보다 커서 두 조건에서 모두 거절돼요. ‘가 50개’를 고르면 두 조건의 차이가 보여요.'],
  ['😀 26개', '😀'.repeat(26), '"😀".repeat(26)', '추가 예시예요. 😀 하나는 자바 length()로 2칸이라 26개면 52칸이에요. 실제 서버는 이 제목을 코드 포인트 26개로 세므로 길이 검사를 통과해요.']
]
const el = id => document.getElementById(id)
let steps = []
let index = 0
let selected = 2

// 이 여섯 가지 입력에서 찾을 수 있는 빈 글자는 빈 문자열과 일반 공백뿐이에요.
// 주어진 입력으로 실행할 줄의 순서를 만들어요. return을 만나면 뒤의 검사는 건너뛰어요.
function prepare() {
  // expression은 화면에 적힌 자바 코드, value는 그 코드로 만든 실제 문자열이에요.
  const [name, value, expression, tip] = cases[selected]
  const repeats = expression.includes('.repeat(')
  const readInput = repeats
    ? '먼저 ' + expression + '을 실행해 글자를 반복해요. 완성된 문자열을 isValidTitle에 넘겨요.'
    : '큰따옴표 안의 글을 그대로 isValidTitle에 넘겨요. 큰따옴표 자체는 들어가지 않아요.'
  const received = repeats
    ? 'title에는 ' + name + '를 이어 만든 문자열이 들어 있어요.'
    : 'title로 받은 글을 큰따옴표로 감싸서 쓰면 ' + expression + '이에요.'
  const op = el('rule').value
  const blank = value.trim() === ''
  const tooLong = op === '>' ? value.length > 50 : value.length >= 50
  const allowed = !blank && !tooLong
  steps = [
    [10, 'main에서 출발해요', '위에 적힌 검사 방법은 아직 쓰지 않았어요. 실행의 시작점인 main 안으로 한 줄 내려가요.'],
    [11, '먼저 안쪽 괄호를 읽어요', readInput + ' 검사 결과가 나와야 println이 그 답을 출력할 수 있어요.'],
    [1, '받은 값을 title이라고 불러요', received + ' String은 문자열을 담는 자료형이에요. boolean은 돌려줄 답이 true 또는 false라는 뜻이에요.'],
    [2, '비어 있거나 공백뿐인가요?', blank ? '네. isBlank()가 true예요. if의 괄호 안이 참이므로 바로 아래의 return을 실행해요.' : '아니요. isBlank()가 false예요. if 안에 있는 3번 줄은 건너뛰고 길이를 확인하러 가요.']
  ]
  if (blank) {
    steps.push([3, '검사를 마치고 false를 돌려줘요', '비어 있느냐는 질문에는 예, 제목으로 허용하느냐는 질문에는 아니요예요. return을 만나서 5번 줄은 읽지 않고 11번으로 돌아가요.'])
  } else {
    steps.push([5, value.length + ' ' + op + ' 50은 ' + (tooLong ? '참이에요' : '거짓이에요'), 'length()로 센 길이는 ' + value.length + '이에요. ' + (tooLong ? '조건이 참이므로 중괄호 안의 6번 줄로 가요.' : '조건이 거짓이라 6번 줄을 건너뛰어요.')])
    steps.push(tooLong
      ? [6, '길이 검사에서 거절했어요', 'return false로 이 검사를 마쳐요. 8번 줄은 실행하지 않고 호출한 11번 줄로 돌아가요.']
      : [8, '두 검사를 모두 통과했어요', '앞에서 거절하는 두 조건이 모두 거짓이었어요. return true로 허용한다는 답을 11번 줄에 돌려줘요.'])
  }
  steps.push([11, '이제 결과 한 줄이 보여요', '안쪽 검사가 끝나서 System.out.println(' + allowed + ')을 실행해요. 이 입력은 ' + (allowed ? '허용해요.' : '거절해요.') + ' 다른 입력을 골라 지나가는 줄을 비교해 보세요.', String(allowed)])
  el('literal').textContent = expression
  el('operator').textContent = op
  el('tip').textContent = tip
  document.querySelectorAll('.cases button').forEach((button, i) => button.setAttribute('aria-pressed', String(i === selected)))
  show(0)
}

// 지금 읽는 한 줄만 표시하고, 그 줄에 맞춰 설명과 출력 칸을 바꿔요.
function show(i) {
  index = i
  const [line, heading, why, printed] = steps[i]
  const end = i === steps.length - 1
  document.querySelectorAll('.line').forEach(row => row.classList.toggle('on', Number(row.dataset.n) === line))
  document.querySelector('.meter').replaceChildren(...steps.map((_, n) => {
    const segment = document.createElement('span')
    if (n <= i) segment.className = 'done'
    return segment
  }))
  el('pos').textContent = (i + 1) + ' / ' + steps.length + ' 단계  ·  ' + line + '번 줄'
  el('what').textContent = heading
  el('why').textContent = why
  // '비어 있나요?'의 답과 '허용하나요?'의 답이 어떻게 다른지 나란히 보여 줘요.
  const value = cases[selected][1]
  const visited = steps.slice(0, i + 1).map(step => step[0])
  el('blank').textContent = visited.includes(2) ? String(value.trim() === '') : '검사 전'
  el('length').textContent = visited.includes(5) ? String(value.length) : visited.includes(3) ? '건너뜀' : '검사 전'
  el('returned').textContent = visited.some(n => [3, 6, 8].includes(n)) ? steps.at(-1)[3] : '아직 없음'
  el('answer').textContent = printed ?? '아직 없음'
  el('back').disabled = i === 0
  el('last').disabled = end
  el('next').textContent = end ? '처음부터 ↺' : '다음 줄 →'
}

cases.forEach(([name], n) => {
  const button = document.createElement('button')
  button.textContent = name
  button.onclick = () => { selected = n; prepare() }
  document.querySelector('.cases').append(button)
})
el('rule').onchange = prepare
el('back').onclick = () => show(index - 1)
el('next').onclick = () => show((index + 1) % steps.length)
el('last').onclick = () => show(steps.length - 1)
prepare()
