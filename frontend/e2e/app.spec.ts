import { expect, test } from '@playwright/test'
import { mockApi } from './mockApi'

test.describe('기본 흐름', () => {
test.beforeEach(async ({ page }) => {
  await mockApi(page)
})

test('비로그인 사용자는 랜딩 화면을 보고, 로그인하면 대시보드로 이동한다', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByRole('heading', { name: /같이 공부하고/ })).toBeVisible()

  await page.getByRole('link', { name: '로그인', exact: true }).or(page.getByRole('button', { name: '로그인' })).first().click()
  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.getByLabel('비밀번호').fill('password1234')
  await page.getByRole('button', { name: '로그인' }).last().click()

  await expect(page.getByRole('heading', { name: /안녕하세요, 테스터님/ })).toBeVisible()
  await expect(page.getByText('오늘의 목표')).toBeVisible()
  await expect(page.getByText('🔥 3일')).toBeVisible()
  await expect(page.getByText('최근 7일 자세 리포트')).toBeVisible()
  await expect(page.getByText('거북목·고개 숙임')).toBeVisible()
  await expect(page.getByText('AI 학습 코치')).toBeVisible()
})

test('비밀번호가 틀리면 서버의 에러 메시지를 보여준다', async ({ page }) => {
  await page.goto('/login')
  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.getByLabel('비밀번호').fill('wrong-password')
  await page.getByRole('button', { name: '로그인' }).last().click()
  await expect(page.getByText('이메일 또는 비밀번호가 일치하지 않습니다.')).toBeVisible()
})

test('로그인이 필요한 화면에 바로 들어가면 로그인 화면으로 보낸다', async ({ page }) => {
  await page.goto('/my/studies')
  await expect(page).toHaveURL(/\/login$/)
})

test('스터디 검색어는 URL 에 저장되어 새로고침해도 유지된다', async ({ page }) => {
  await page.goto('/studies')
  await page.getByPlaceholder('스터디 이름으로 검색').fill('토익')
  await page.getByRole('button', { name: '검색' }).click()

  await expect(page).toHaveURL(/keyword=%ED%86%A0%EC%9D%B5|keyword=토익/)
  await expect(page.getByText('토익 스터디')).toBeVisible()

  await page.reload()
  await expect(page.getByText('토익 스터디')).toBeVisible()
})
})

test('약관에 동의하지 않은 회원(소셜 가입 직후)은 동의 화면을 먼저 거친다', async ({ page }) => {
  await mockApi(page, { termsAgreed: false })
  await page.goto('/login')
  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.getByLabel('비밀번호').fill('password1234')
  await page.getByRole('button', { name: '로그인' }).last().click()

  await expect(page).toHaveURL(/\/consent$/)
  const submit = page.getByRole('button', { name: '동의하고 시작하기' })
  await expect(submit).toBeDisabled()
  await page.getByLabel('전체 동의').check()
  await submit.click()
  await expect(page.getByRole('heading', { name: /안녕하세요, 테스터님/ })).toBeVisible()
})

test('비밀번호를 잊으면 메일로 받은 링크에서 새 비밀번호를 설정한다', async ({ page }) => {
  await mockApi(page)
  await page.goto('/login')
  await page.getByRole('link', { name: '비밀번호를 잊으셨나요?' }).click()
  // 화면 전환(지연 로딩)이 끝나기 전에 로그인 화면의 이메일 칸을 채우지 않도록 먼저 기다린다
  await expect(page.getByRole('heading', { name: '비밀번호 찾기' })).toBeVisible()
  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.getByRole('button', { name: '재설정 링크 받기' }).click()
  await expect(page.getByText('비밀번호 재설정 링크')).toBeVisible()

  await page.goto('/reset-password?token=abc')
  await expect(page.getByRole('heading', { name: '새 비밀번호 설정' })).toBeVisible()
  await page.getByLabel('새 비밀번호', { exact: true }).fill('newPassword5678')
  await page.getByLabel('새 비밀번호 확인').fill('newPassword5678')
  await page.getByRole('button', { name: '비밀번호 변경' }).click()
  await expect(page).toHaveURL(/\/login$/)
})

test('대시보드에서 과목별 공부 시간을 보고 시험 D-day 를 등록한다', async ({ page }) => {
  await mockApi(page)
  await page.goto('/login')
  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.getByLabel('비밀번호').fill('password1234')
  await page.getByRole('button', { name: '로그인' }).last().click()

  await expect(page.getByText('과목별 공부 시간')).toBeVisible()
  await expect(page.getByText('알고리즘', { exact: true })).toBeVisible()

  await page.getByRole('button', { name: '+ 추가' }).click()
  await page.getByLabel('시험 이름').fill('정보처리기사 필기')
  const future = new Date(Date.now() + 10 * 86_400_000).toISOString().slice(0, 10)
  await page.getByLabel('시험 날짜').fill(future)
  await page.getByRole('button', { name: '저장' }).click()
  await expect(page.getByText('D-10')).toBeVisible()
  await expect(page.getByText('정보처리기사 필기')).toBeVisible()
})

test('가입하면 바로 로그인되어 온보딩(관심 분야 → 과목 → 추천 스터디)을 거친다', async ({ page }) => {
  await mockApi(page)
  await page.goto('/signup')
  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.locator('input[name="password"]').fill('password1234')
  await page.locator('input[name="passwordConfirm"]').fill('password1234')
  await page.getByLabel('닉네임').fill('테스터')
  await page.getByLabel('전체 동의').check()
  await page.getByRole('button', { name: '가입하기' }).click()

  await expect(page).toHaveURL(/\/onboarding$/)
  await expect(page.getByRole('heading', { name: '어떤 공부를 하고 있나요?' })).toBeVisible()
  await page.getByRole('button', { name: '다음' }).click()
  await expect(page.getByRole('heading', { name: '무엇을 공부하나요?' })).toBeVisible()
  await page.getByRole('button', { name: '다음' }).click()

  await expect(page.getByText('이번 주 12시간 함께 공부')).toBeVisible()
  await page.getByRole('button', { name: '가입', exact: true }).click()
  await expect(page.getByText("'매일 알고리즘'에 가입했어요!")).toBeVisible()
  await page.getByRole('button', { name: 'StudyOn 시작하기' }).click()
  await expect(page.getByRole('heading', { name: /안녕하세요, 테스터님/ })).toBeVisible()
})

test('초대 링크로 들어오면 로그인 후 그 스터디에 바로 가입한다', async ({ page }) => {
  await mockApi(page)
  await page.goto('/invite/abcd2345')
  await expect(page.getByRole('heading', { name: '스터디에 초대받았어요' })).toBeVisible()
  await page.getByRole('link', { name: '이미 계정이 있어요' }).click()

  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.getByLabel('비밀번호').fill('password1234')
  await page.getByRole('button', { name: '로그인' }).last().click()

  await expect(page).toHaveURL(/\/invite\/abcd2345$/)
  await page.getByRole('button', { name: '초대 수락하고 가입하기' }).click()
  await expect(page).toHaveURL(/\/studies\/7$/)
  await expect(page.getByText('가입함')).toBeVisible()

  // 스터디원은 진행 현황판을 먼저 본다
  await expect(page.getByRole('button', { name: '진행 현황' })).toBeVisible()
  await expect(page.getByText('1 / 2명')).toBeVisible()
  await expect(page.getByText('공부 중', { exact: true })).toBeVisible()
  await expect(page.getByText('달성 ✓')).toBeVisible()
})

test('잘못된 초대 링크는 안내를 보여준다', async ({ page }) => {
  await mockApi(page)
  await page.goto('/invite/WRONG123')
  await expect(page.getByText('초대 링크가 올바르지 않거나 만료되었어요')).toBeVisible()
})

test('랜딩에 지금 공부 중인 사람 수를 보여준다', async ({ page }) => {
  await mockApi(page)
  await page.goto('/')
  await expect(page.getByText('지금 3명 공부 중')).toBeVisible()
})

test('알림 종에 안 읽은 개수가 보이고, 알림을 누르면 그 화면으로 이동하며 읽음 처리된다', async ({ page }) => {
  await mockApi(page)
  await page.goto('/login')
  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.getByLabel('비밀번호').fill('password1234')
  await page.getByRole('button', { name: '로그인' }).last().click()

  const bell = page.getByRole('button', { name: '알림 2개 안 읽음' })
  await expect(bell).toBeVisible()
  await bell.click()
  await page.getByRole('button', { name: /새 글: 오늘 범위/ }).click()
  await expect(page).toHaveURL(/\/studies\/7$/)
  await expect(page.getByRole('button', { name: '알림 1개 안 읽음' })).toBeVisible()

  await page.getByRole('button', { name: '알림 1개 안 읽음' }).click()
  await page.getByRole('button', { name: '모두 읽음' }).click()
  await expect(page.getByRole('button', { name: '알림', exact: true })).toBeVisible()
})

async function loginAs(page: import('@playwright/test').Page) {
  await page.goto('/login')
  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.getByLabel('비밀번호').fill('password1234')
  await page.getByRole('button', { name: '로그인' }).last().click()
  await expect(page.getByRole('heading', { name: /안녕하세요/ })).toBeVisible()
}

test('운영자는 지표를 보고 신고를 숨김 처리한다', async ({ page }) => {
  await mockApi(page, { admin: true })
  await loginAs(page)
  await page.getByRole('link', { name: '운영', exact: true }).click()

  await expect(page.getByText('1,280')).toBeVisible()
  await expect(page.getByText('94분/일')).toBeVisible()
  await expect(page.getByText('누적 3건')).toBeVisible()
  // 시스템 상태
  const system = page.getByRole('region', { name: '시스템 상태' })
  await expect(system.getByText('214 / 525MB')).toBeVisible()
  await expect(system.getByText('97%', { exact: true })).toBeVisible()
  await expect(system.getByText('/api/notebooks/{notebookId}/messages/stream')).toBeVisible()
  await expect(system.getByText('chat·failure')).toBeVisible()
  await page.getByRole('button', { name: '숨기기' }).click()
  await expect(page.getByText('숨김 처리했어요 (신고 3건).')).toBeVisible()
  await expect(page.getByText('신고가 없어요')).toBeVisible()
})

test('일반 회원에게는 운영 메뉴가 없고, 스터디를 신고할 수 있다', async ({ page }) => {
  await mockApi(page)
  await loginAs(page)
  await expect(page.getByRole('link', { name: '운영', exact: true })).toHaveCount(0)

  await page.goto('/studies/7')
  await page.getByRole('button', { name: '신고', exact: true }).click()
  await page.getByLabel('신고 사유').selectOption('ABUSE')
  await page.getByRole('button', { name: '신고하기' }).click()
  await expect(page.getByText('신고했어요. 운영자가 확인할게요.')).toBeVisible()
})

test('AI 노트북: 자료를 올려 질문하고, 문제집을 풀고, 틀린 문제를 복습한다', async ({ page }) => {
  await mockApi(page)
  await loginAs(page)
  await page.getByRole('link', { name: 'AI 노트북' }).first().click()

  await page.getByLabel('노트북 이름').fill('데이터베이스')
  await page.getByRole('button', { name: '만들기' }).click()
  await expect(page).toHaveURL(/\/notebooks\/21$/)

  // 자료 붙여 넣기
  await page.getByRole('button', { name: '텍스트 붙여 넣기' }).click()
  await page.getByLabel('자료 이름').fill('DB 요약')
  await page.getByLabel('자료 내용').fill('인덱스는 검색 속도를 높이기 위한 자료구조로 주로 B-Tree 를 사용한다.')
  await page.getByRole('button', { name: '자료 추가' }).click()
  await expect(page.getByText('✨ 오늘 AI 29회 남음')).toBeVisible()

  // 질문 → 출처 번호 → 원문
  await page.getByLabel('질문').fill('인덱스는 왜 쓰나요?')
  await page.getByLabel('질문').press('Enter')
  await expect(page.getByText(/검색 속도를 높이기 위한 자료구조예요/)).toBeVisible()
  await page.getByRole('button', { name: '[1] DB 요약' }).click()
  await expect(page.getByRole('dialog', { name: '출처 원문' })).toContainText('B-Tree')
  await page.getByRole('button', { name: '닫기' }).click()

  // 학습 가이드 → 마인드맵 → 주제를 누르면 그 주제를 물어본다
  await page.getByRole('button', { name: '학습 가이드 만들기' }).click()
  await page.getByRole('button', { name: /마인드맵 보기/ }).click()
  const mindMap = page.getByRole('dialog', { name: '마인드맵' })
  await expect(mindMap.getByRole('button', { name: 'ACID 물어보기' })).toBeVisible()
  await mindMap.getByRole('button', { name: '트랜잭션 접기' }).click()
  await expect(mindMap.getByRole('button', { name: 'ACID 물어보기' })).toHaveCount(0)
  await mindMap.getByRole('button', { name: 'B-Tree 물어보기' }).click()
  await expect(mindMap).toHaveCount(0)
  await expect(page.getByText("'B-Tree'에 대해 자료를 바탕으로 설명해줘")).toBeVisible()

  // 문제집 → 오답 → 복습
  await page.getByRole('button', { name: '📝 문제집' }).click()
  await page.getByRole('button', { name: '문제집 만들기' }).click()
  await expect(page).toHaveURL(/\/quizzes\/51$/)
  await page.getByText('원자성').click()
  await page.getByRole('button', { name: '채점하기' }).click()
  await expect(page.getByText('0점')).toBeVisible()
  await expect(page.getByText('틀린 문제 1개를 오답 카드로 만들었어요.', { exact: false })).toBeVisible()

  await page.getByRole('link', { name: '오답 복습' }).click()
  await expect(page.getByText('❌ 오답')).toBeVisible()
  // 키보드로 뒤집기 (단축키 리스너가 붙기 전에 누를 수 있어 보일 때까지 다시 시도)
  await expect(async () => {
    await page.keyboard.press('Space')
    await expect(page.getByText('정답: 격리성')).toBeVisible({ timeout: 500 })
  }).toPass({ timeout: 5000 })
  await page.getByRole('button', { name: /알맞음/ }).click()
  await expect(page.getByText('1장 복습 완료!')).toBeVisible()
})

test('스터디에 공유된 문제집을 풀고 스터디원과 순위를 비교한다', async ({ page }) => {
  await mockApi(page)
  await loginAs(page)
  await page.goto('/studies/7')
  await page.getByRole('button', { name: '스터디 가입하기' }).click()
  await page.getByRole('button', { name: '함께 푸는 문제집' }).click()
  await expect(page.getByText('💬 이번 주 OS 범위예요')).toBeVisible()
  await expect(page.getByText('1/2명 풀었어요')).toBeVisible()

  await page.getByRole('link', { name: '풀기' }).click()
  await expect(page).toHaveURL(/\/quizzes\/52\?study=7$/)
  const board = page.getByRole('region', { name: '스터디 순위' })
  await expect(board).toContainText('김코딩')
  await expect(board).toContainText('직접 풀고 나면')
  // 공유받은 문제집에는 노트북 링크 대신 스터디로 돌아가는 링크
  await expect(page.getByRole('link', { name: '← 스터디' })).toBeVisible()
  await expect(page.getByRole('link', { name: '← 노트북' })).toHaveCount(0)

  await page.getByText('O', { exact: true }).click()
  await page.getByRole('button', { name: '채점하기' }).click()
  await expect(page.getByText('모두 맞혔어요!', { exact: false })).toBeVisible()
  await expect(board).toContainText('테스터(나)')
  await expect(board).toContainText('스터디원이 많이 틀린 문제')
})

test('AI 학습 플래너로 7일 계획을 짜고 오늘 블록에서 바로 집중 모드를 시작한다', async ({ page }) => {
  await mockApi(page)
  await loginAs(page)
  await expect(page.getByText('AI 학습 플래너로 이번 주 계획 짜기')).toBeVisible()
  await page.getByRole('link', { name: '계획 짜기' }).click()
  await expect(page).toHaveURL(/\/planner$/)

  await page.getByRole('button', { name: '계획 짜기' }).click()
  await expect(page.getByText(/정보처리기사 D-5/)).toBeVisible()
  await expect(page.getByText('30/75분')).toBeVisible() // 오늘 실제 공부 시간
  await expect(page.getByText('오늘', { exact: true })).toBeVisible()

  await page.getByRole('link', { name: '▶ 시작' }).click()
  await expect(page).toHaveURL(/\/focus\?subject=1$/)

  // 홈에는 오늘의 계획
  await page.getByRole('link', { name: '홈', exact: true }).first().click()
  await expect(page.getByText('🗓️ 오늘의 계획')).toBeVisible()
  await expect(page.getByText('0/1 완료')).toBeVisible()
})

test('알림 목록에서 푸시 알림 설정으로 가면 이 기기에서 켤 수 있다', async ({ page }) => {
  await mockApi(page)
  await loginAs(page)
  await page.getByRole('button', { name: /알림/ }).first().click()
  await page.getByRole('link', { name: /푸시 알림 설정/ }).click()
  await expect(page).toHaveURL(/\/my\/profile$/)
  await expect(page.getByRole('heading', { name: '📲 푸시 알림' })).toBeVisible()
  await expect(page.getByRole('button', { name: '이 기기에서 켜기' })).toBeEnabled()
})

test('AI 튜터: 튜터 모드로 묻고, 숙련도에서 약점 문제집을 만들고, 틀린 이유와 연습 문제를 본다', async ({ page }) => {
  await mockApi(page)
  await loginAs(page)
  await page.getByRole('link', { name: 'AI 노트북' }).first().click()
  await page.getByLabel('노트북 이름').fill('데이터베이스')
  await page.getByRole('button', { name: '만들기' }).click()
  await page.getByRole('button', { name: '텍스트 붙여 넣기' }).click()
  await page.getByLabel('자료 이름').fill('DB 요약')
  await page.getByLabel('자료 내용').fill('인덱스는 검색 속도를 높이기 위한 자료구조로 주로 B-Tree 를 사용한다.')
  await page.getByRole('button', { name: '자료 추가' }).click()

  // 튜터 모드: 답 대신 질문으로
  await page.getByRole('switch', { name: /튜터 모드/ }).click()
  await expect(page.getByRole('switch', { name: /튜터 모드/ })).toHaveAttribute('aria-checked', 'true')
  await page.getByLabel('질문').fill('인덱스는 왜 쓰나요?')
  await page.getByLabel('질문').press('Enter')
  await expect(page.getByText(/떠올려 볼까요/)).toBeVisible()
  await expect(page.getByText('🎓 튜터', { exact: true })).toBeVisible()

  // 숙련도 → 약점 집중 문제집 (약한 개념이 주제로)
  await page.getByRole('button', { name: '🎯 숙련도' }).click()
  await expect(page.getByText('가장 약한 개념:')).toContainText('격리성 · 인덱스')
  const created = page.waitForRequest((r) => r.url().endsWith('/notebooks/21/quizzes') && r.method() === 'POST')
  await page.getByRole('button', { name: /약점 집중 문제집 만들기/ }).click()
  expect((await created).postDataJSON().focus).toBe('격리성, 인덱스')
  await expect(page).toHaveURL(/\/quizzes\/51$/)

  // 틀리고 → 왜 틀렸을까? → 같은 개념 연습 문제
  await page.getByText('원자성').click()
  await page.getByRole('button', { name: '채점하기' }).click()
  await page.getByRole('button', { name: '🔍 왜 틀렸을까?' }).click()
  const analysis = page.getByLabel('오답 분석')
  await expect(analysis).toContainText('헷갈리기 쉬워요')
  await expect(analysis).toContainText('"동시에" 가 나오면 격리성')
  await analysis.getByRole('button', { name: 'X', exact: true }).click()
  await expect(analysis).toContainText('맞았어요!')
})

test('레벨·배지·주간 리그를 보고, 이번 주 카드를 저장하고, 스터디 챌린지를 연다', async ({ page }) => {
  await mockApi(page, { newBadge: true })
  await loginAs(page)
  // 대시보드: 레벨 카드 + 새 배지 축하
  await expect(page.getByText('🌱 새 배지: 첫 집중')).toBeVisible()
  await expect(page.getByText('다음 레벨까지 260 XP')).toBeVisible()
  await page.getByRole('link', { name: '배지·리그 보기 →' }).click()

  await expect(page).toHaveURL(/\/game$/)
  await expect(page.getByText('Lv.4까지 260 XP')).toBeVisible()
  await expect(page.getByRole('listitem', { name: '첫 집중 획득' })).toBeVisible()
  await expect(page.getByRole('listitem', { name: '7일 연속 미획득' })).toContainText('5/7')
  // 전체 리그에서 30위 밖이면 아래에 내 순위
  await expect(page.getByText('상위권1')).toBeVisible()
  await expect(page.getByRole('listitem').filter({ hasText: '테스터' })).toContainText('125 XP')

  const download = page.waitForEvent('download')
  await page.getByRole('button', { name: '📸 이번 주 카드 공유' }).click()
  expect((await download).suggestedFilename()).toBe('studyon-2026-12-21.png')
  await expect(page.getByText('이번 주 카드를 저장했어요.')).toBeVisible()

  // 스터디 챌린지
  await page.goto('/studies/7')
  await page.getByRole('button', { name: '스터디 가입하기' }).click()
  await page.getByRole('button', { name: '챌린지', exact: true }).click()
  await expect(page.getByText('진행 중인 챌린지가 없어요')).toBeVisible()
  await page.getByRole('button', { name: '🏁 챌린지 열기' }).click()
  await page.getByLabel('챌린지 이름').fill('이번 주 각자 5시간')
  await page.getByRole('button', { name: '시작하기' }).click()
  await expect(page.getByText('🔥 이번 주 각자 5시간')).toBeVisible()
  await expect(page.getByText('내 진행 31%')).toBeVisible()
  await expect(page.getByText('✅ 열공러')).toBeVisible()
})

test('학습 분석: 지난주 리포트, 인사이트, 시간대 패턴을 본다', async ({ page }) => {
  await mockApi(page)
  await loginAs(page)
  await page.getByRole('link', { name: '학습 분석 →' }).click()
  await expect(page).toHaveURL(/\/report$/)
  await expect(page.getByText('📊 지난주 리포트 · 12.14 ~ 12.20')).toBeVisible()
  await expect(page.locator('p', { hasText: /^6시간 20분▼ 10%$/ })).toBeVisible()
  await expect(page.getByText('가장 많이 한 과목 자료구조', { exact: false })).toBeVisible()
  const insights = page.getByRole('region', { name: '인사이트' })
  await expect(insights).toContainText('60분이 넘으면 자세 점수가 13점 떨어져요')
  await expect(page.getByRole('img', { name: '월요일 21시 45분' })).toBeVisible()
  await expect(page.getByRole('listitem', { name: '21시 · 10시간 20분' })).toBeAttached()
  await expect(page.getByText('이전 8시간 20분', { exact: false })).toBeVisible()
  await expect(page.getByRole('list', { name: '주별 자세 점수' }).getByRole('listitem', { name: '이번 주: 80점' })).toBeAttached()
})

test('AI 노트북: 필기 사진으로 자료를 올리고, 말로 질문하고, 답을 읽어 듣는다', async ({ page }) => {
  // 받아쓰기·읽어 주기는 브라우저 기능이라 가짜로 바꿔 끼운다
  await page.addInitScript(() => {
    class FakeRecognition {
      lang = ''
      interimResults = false
      continuous = false
      onresult: ((e: unknown) => void) | null = null
      onerror: ((e: unknown) => void) | null = null
      onend: (() => void) | null = null
      start() {
        setTimeout(() => {
          this.onresult?.({ resultIndex: 0, results: [{ isFinal: false, 0: { transcript: '인덱스는' } }] })
          this.onresult?.({ resultIndex: 0, results: [{ isFinal: true, 0: { transcript: '인덱스는 왜 쓰나요' } }] })
          this.onend?.()
        }, 50)
      }
      stop() {
        this.onend?.()
      }
    }
    const w = window as unknown as Record<string, unknown>
    // 최신 크롬은 접두사 없는 SpeechRecognition 도 있어서 둘 다 바꾼다
    for (const key of ['SpeechRecognition', 'webkitSpeechRecognition']) {
      Object.defineProperty(window, key, { value: FakeRecognition, configurable: true, writable: true })
    }
    // 업로드한 파일 확인용: FormData 에 무엇이 담기는지 기록
    w.__formParts = []
    const append = FormData.prototype.append
    FormData.prototype.append = function (this: FormData, name: string, value: string | Blob, filename?: string) {
      if (value instanceof Blob) (w.__formParts as unknown[]).push({ name, type: value.type, size: value.size, filename })
      return filename === undefined ? append.call(this, name, value) : append.call(this, name, value as Blob, filename)
    }
    w.__spoken = []
    window.speechSynthesis.speak = (u: SpeechSynthesisUtterance) => {
      ;(w.__spoken as string[]).push(u.text)
    }
  })
  await mockApi(page)
  await loginAs(page)
  await page.getByRole('link', { name: 'AI 노트북' }).first().click()
  await page.getByLabel('노트북 이름').fill('데이터베이스')
  await page.getByRole('button', { name: '만들기' }).click()
  await expect(page).toHaveURL(/\/notebooks\/21$/)

  // 1x1 PNG 두 장 → 브라우저에서 JPEG 로 줄여 올린다
  const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8DwHwAFBQIAX8jx0gAAAABJRU5ErkJggg==', 'base64')
  await page.getByLabel('사진 파일').setInputFiles([
    { name: 'note-1.png', mimeType: 'image/png', buffer: png },
    { name: 'note-2.png', mimeType: 'image/png', buffer: png },
  ])
  await expect(page.getByText('사진 2장에서 1,234자를 읽었어요.')).toBeVisible()
  const parts = await page.evaluate(() => (window as unknown as { __formParts: { name: string; type: string }[] }).__formParts)
  expect(parts).toEqual([
    expect.objectContaining({ name: 'files', type: 'image/jpeg', filename: 'photo-1.jpg' }),
    expect.objectContaining({ name: 'files', type: 'image/jpeg', filename: 'photo-2.jpg' }),
  ])
  await expect(page.getByRole('listitem').filter({ hasText: '사진 2장 (2026-12-21)' })).toContainText('2장 · 1,234자 · AI 판독')

  // 🎤 → 받아쓴 문장이 입력창에 → 보내기
  await page.getByRole('button', { name: '음성으로 말하기' }).click()
  await expect(page.getByLabel('질문')).toHaveValue('인덱스는 왜 쓰나요')
  await page.getByLabel('질문').press('Enter')
  await expect(page.getByText(/검색 속도를 높이기 위한 자료구조예요/)).toBeVisible()

  // 🔊 → 인용 번호 없이 읽는다
  await page.getByRole('button', { name: '답변 읽어 주기' }).click()
  const spoken = await page.evaluate(() => (window as unknown as { __spoken: string[] }).__spoken)
  expect(spoken[0]).toContain('검색 속도를 높이기 위한 자료구조예요')
  expect(spoken[0]).not.toContain('[1]')
})

test('함께 집중: 스터디원과 같은 타이머를 시작하고, 자리 비움이 보이며, 라운드가 끝나면 학습 기록이 남는다', async ({ page }) => {
  await page.clock.install({ time: new Date('2026-12-21T20:00:00+09:00') })
  await mockApi(page)
  const logs: { studyId: number; focusSeconds: number; postureWarnings: number }[] = []
  const starts: unknown[] = []
  page.on('request', (r) => {
    if (r.method() !== 'POST') return
    if (r.url().endsWith('/api/study-logs')) logs.push(r.postDataJSON())
    if (r.url().endsWith('/api/studies/7/together')) starts.push(r.postDataJSON())
  })
  await loginAs(page)
  await page.goto('/studies/7/together')

  await expect(page.getByRole('heading', { name: '⏱ 함께 집중 · 매일 알고리즘' })).toBeVisible()
  await expect(page.getByText('● 실시간 연결됨')).toBeVisible()
  const people = page.getByRole('list', { name: '방에 있는 사람' })
  await expect(people.getByRole('listitem')).toHaveCount(2)
  await expect(people.getByRole('listitem').filter({ hasText: '열공러' })).toContainText('대기 중')

  // 25분 집중 · 5분 휴식 × 2라운드
  await page.getByLabel('라운드').selectOption('2')
  await expect(page.getByText('모두 55분')).toBeVisible()
  await page.getByRole('button', { name: '⏱ 함께 시작하기' }).click()
  await expect.poll(() => starts).toEqual([{ focusMinutes: 25, breakMinutes: 5, rounds: 2 }])
  await expect(page.getByText('집중 1 / 2 라운드')).toBeVisible()
  await expect(page.getByRole('timer', { name: '남은 시간' })).toHaveText(/^2[45]:\d\d$/)
  await expect(people.getByRole('listitem').filter({ hasText: '열공러' })).toContainText('집중 중')

  // 자리 비움은 방 안의 모두에게 보인다 (SSE 로 새 상태가 온다)
  await page.getByRole('button', { name: '🚶 잠깐 자리 비움' }).click()
  await expect(people.getByRole('listitem').filter({ hasText: '테스터' })).toContainText('자리 비움')
  await page.getByRole('button', { name: '🙋 돌아왔어요' }).click()
  await expect(people.getByRole('listitem').filter({ hasText: '테스터' })).toContainText('집중 중')

  // 25분이 지나면 모두의 화면이 휴식으로 바뀌고, 자리에 있던 시간이 이 스터디 기록으로 저장된다
  await page.clock.runFor('25:01')
  await expect(page.getByText('쉬는 시간 · 다음은 2라운드')).toBeVisible()
  await expect(page.getByText('☕ 쉬는 시간이에요 (5분)')).toBeVisible()
  await expect.poll(() => logs.length).toBe(1)
  expect(logs[0]).toMatchObject({ studyId: 7, postureWarnings: 0 })
  expect(logs[0].focusSeconds).toBeGreaterThan(1400) // 자리 비운 몇 초는 빠진다
  expect(logs[0].focusSeconds).toBeLessThanOrEqual(1500)
  await expect(page.getByText(/함께 집중 2[45]분을 학습 기록에 남겼어요/)).toBeVisible()

  // 시작한 사람은 멈출 수 있다
  page.once('dialog', (d) => void d.accept())
  await page.getByRole('button', { name: '멈추기' }).click()
  await expect(page.getByRole('button', { name: '⏱ 함께 시작하기' })).toBeVisible()
  expect(logs).toHaveLength(1) // 휴식 중에 멈췄으니 더 남길 것이 없다
})

test('시험 대비: 시험에 노트북을 연결하면 준비도와 일정이 나오고, 오늘의 모의고사를 바로 푼다', async ({ page }) => {
  await mockApi(page, { seedNotebook: true })
  await loginAs(page)
  await page.getByRole('button', { name: '+ 추가' }).click()
  await page.getByLabel('시험 이름').fill('정보처리기사 필기')
  await page.getByLabel('시험 날짜').fill(new Date(Date.now() + 10 * 86_400_000).toISOString().slice(0, 10))
  await page.getByRole('button', { name: '저장' }).click()
  await page.getByRole('link', { name: '정보처리기사 필기 시험 대비' }).click()

  // 처음에는 시험 범위 노트북을 고른다
  await expect(page.getByRole('heading', { name: '📝 정보처리기사 필기 대비' })).toBeVisible()
  await page.getByLabel('시험 범위 노트북').selectOption({ label: '📗 데이터베이스' })
  await page.getByRole('button', { name: '이 노트북으로 대비하기' }).click()

  await expect(page.getByLabel('준비도')).toHaveText('52%')
  await expect(page.getByText('D-10 · 준비도 52% · 약점 2개(트랜잭션 격리, 인덱스)부터 잡아요')).toBeVisible()
  const today = page.getByRole('list', { name: '오늘 할 일' })
  await expect(today.getByRole('listitem')).toHaveCount(2)
  await expect(today.getByRole('listitem').nth(1)).toContainText('복습 카드 4장')
  await expect(today.getByRole('link', { name: '복습하기' })).toHaveAttribute('href', '/review?notebook=21')

  const schedule = page.getByRole('list', { name: '시험까지 일정' })
  await expect(schedule.getByRole('listitem')).toHaveCount(10) // D-9 ~ D-0
  await expect(schedule.getByRole('listitem').filter({ hasText: 'D-7' })).toContainText('모의고사 2회')
  await expect(schedule.getByRole('listitem').filter({ hasText: 'D-1' })).toContainText('총정리')
  await expect(page.getByText('아직 확인 안 함: 뷰')).toBeVisible()

  // 모의고사 1회 → 문제 풀이 화면, 돌아오면 이어서 풀 수 있다
  await today.getByRole('button', { name: '모의고사 보기' }).click()
  await expect(page).toHaveURL(/\/quizzes\/51$/)
  await page.goBack()
  await expect(today.getByRole('button', { name: '이어서 풀기' })).toBeVisible()
  await expect(page.getByRole('list', { name: '모의고사 점수' })).toContainText('안 풂')
})

test('계정 보안: 인증 앱으로 2단계 인증을 켜고 복구 코드를 받고, 모르는 기기를 로그아웃시킨다', async ({ page }) => {
  await mockApi(page)
  await loginAs(page)
  await page.goto('/my/profile#security')

  await expect(page.getByRole('heading', { name: '2단계 인증' })).toBeVisible()
  await page.getByRole('button', { name: '켜기', exact: true }).click()
  await expect(page.getByRole('img', { name: '인증 앱에 등록할 QR 코드' })).toBeVisible()
  await expect(page.getByTestId('totp-secret')).toHaveText('JBSW Y3DP EHPK 3PXP JBSW Y3DP EHPK 3PXP')
  await page.getByLabel('인증 코드').fill('000000')
  await page.getByRole('button', { name: '확인하고 켜기' }).click()
  await expect(page.getByText('인증 코드가 맞지 않아요')).toBeVisible()
  await page.getByLabel('인증 코드').fill('123456')
  await page.getByRole('button', { name: '확인하고 켜기' }).click()
  await expect(page.getByTestId('recovery-codes').getByRole('listitem')).toHaveCount(10)
  await page.getByRole('button', { name: '저장했어요' }).click()
  await expect(page.getByText('사용 중')).toBeVisible()
  await expect(page.getByText(/남은 복구 코드 10개/)).toBeVisible()

  // 로그인한 기기: 이 기기 표시, 아이폰 로그아웃
  const devices = page.getByRole('list', { name: '로그인한 기기 목록' })
  await expect(devices.getByRole('listitem')).toHaveCount(2)
  await expect(devices.getByText('이 기기')).toBeVisible()
  await page.getByRole('button', { name: 'Safari · iPhone 로그아웃' }).click()
  await expect(devices.getByRole('listitem')).toHaveCount(1)
  await expect(page.getByRole('button', { name: '다른 기기 모두 로그아웃' })).toHaveCount(0)
})

test('2단계 인증이 켜진 계정은 비밀번호 다음에 인증 코드를 묻고, 복구 코드로도 들어갈 수 있다', async ({ page }) => {
  await mockApi(page, { twoFactor: true })
  await page.goto('/login')
  await page.getByLabel('이메일').fill('tester@studyon.dev')
  await page.getByLabel('비밀번호').fill('password1234')
  await page.getByRole('button', { name: '로그인' }).last().click()

  await expect(page.getByRole('heading', { name: '2단계 인증' })).toBeVisible()
  await page.getByLabel('인증 코드').fill('999999')
  await page.getByRole('button', { name: '확인' }).click()
  await expect(page.getByText('인증 코드가 맞지 않아요')).toBeVisible()

  await page.getByRole('button', { name: /복구 코드로 입력/ }).click()
  await page.getByLabel('복구 코드').fill('ABCDE-FGHIJ')
  await page.getByRole('button', { name: '확인' }).click()
  await expect(page.getByRole('heading', { name: /안녕하세요, 테스터님/ })).toBeVisible()
})

test('운영자는 제품 지표에서 퍼널·주별 재방문·기능별 사용을 본다', async ({ page }) => {
  await mockApi(page, { admin: true })
  await loginAs(page)
  await page.goto('/admin')

  const product = page.getByRole('region', { name: '제품 지표' })
  await expect(product.getByText('14%', { exact: true })).toBeVisible() // 고착도
  await expect(product.getByText('312', { exact: true })).toBeVisible()
  const funnel = product.getByRole('list', { name: '가입 퍼널 단계' })
  await expect(funnel.getByRole('listitem')).toHaveCount(4)
  await expect(funnel.getByText('78명 · 65%')).toBeVisible()
  await expect(funnel.getByText('33명 · 28%')).toBeVisible()
  // 기능: 많이 쓴 순, 지난주와 비교
  const features = product.getByRole('list', { name: '기능별 사용' })
  await expect(features.getByRole('listitem').first()).toContainText('집중 타이머')
  await expect(features.getByText('지난주보다 ▼11')).toBeVisible()
  // 재방문표: 최근 가입 주가 위, 진행 중인 주에 *
  const table = product.getByRole('table').last()
  await expect(table.getByRole('row')).toHaveCount(9)
  await expect(table.getByRole('row').nth(1)).toContainText('100%*')
  // 28일 막대에 올리면 그날 수치
  await product.getByLabel(/^2026-12-23 활성/).hover()
  await expect(product.getByRole('status')).toContainText('12/23 · 활성')
})

test.describe('오프라인', () => {
  // 다른 테스트는 서비스 워커를 막아 두지만(playwright.config.ts), 여기서는 실제 서비스 워커로 오프라인을 확인한다
  test.use({ serviceWorkers: 'allow' })

  test('오프라인 집중 모드: 연결이 끊겨도 기록은 기기에 보관했다가 연결되면 올리고, 오프라인으로 앱을 다시 열어도 집중 모드가 열린다', async ({ page, context }) => {
    await page.clock.install({ time: new Date('2026-12-22T09:00:00+09:00') })
    await mockApi(page)
    // 브라우저를 오프라인으로 바꿔도 Playwright 의 가짜 API(page.route)는 응답하므로, 그동안은 API 도 끊는다
    let offline = false
    const goOffline = async (value: boolean) => {
      offline = value
      await context.setOffline(value)
    }
    await page.route('**/api/**', (route) => (offline ? route.abort('internetdisconnected') : route.fallback()))
    const posted: { clientId?: string; focusSeconds: number }[] = []
    page.on('requestfinished', (r) => {
      if (r.method() === 'POST' && r.url().endsWith('/api/study-logs')) posted.push(r.postDataJSON())
    })
    await loginAs(page)
    // 서비스 워커가 화면 파일을 모두 받아 둘 때까지
    await page.evaluate(async () => {
      const reg = await navigator.serviceWorker.ready
      if (!navigator.serviceWorker.controller) await new Promise((r) => navigator.serviceWorker.addEventListener('controllerchange', r, { once: true }))
      return reg.active?.state
    })

    await page.goto('/focus')
    await page.getByRole('button', { name: '집중 시작' }).click()
    await page.clock.runFor('02:00')

    // 지하철에서 연결이 끊김 → 종료해도 기록은 이 기기에
    await goOffline(true)
    await expect(page.getByText('📴 오프라인이에요.')).toBeVisible()
    await page.getByRole('button', { name: '종료하고 저장' }).click()
    await expect(page.getByText('집중 기록을 이 기기에 보관했어요.')).toBeVisible()
    await expect(page.getByText('보관 중 1개')).toBeVisible()

    // 앱을 껐다가 연결 없이 다시 열어도 (서비스 워커의 화면 + 이 기기의 마지막 로그인)
    await page.goto('/')
    await expect(page.getByRole('heading', { name: '테스터님, 지금은 오프라인이에요' })).toBeVisible()
    await expect(page.getByText('보관 중인 집중 기록 1개')).toBeVisible()
    await page.getByRole('link', { name: '집중 모드 시작' }).click()
    await expect(page.getByRole('button', { name: '집중 시작' })).toBeEnabled()
    await page.reload() // 집중 모드 화면에서 새로고침해도
    await expect(page.getByRole('button', { name: '집중 시작' })).toBeEnabled()

    // 연결되면 다시 로그인하고 보관한 기록을 올린다 (같은 번호로 한 번만)
    await goOffline(false)
    await expect(page.getByText('이 기기에 보관한 집중 기록 1개를 올렸어요.')).toBeVisible()
    await expect(page.getByText('📴 오프라인이에요.')).toHaveCount(0)
    const sent = posted.filter((p) => p.focusSeconds >= 110)
    expect(sent.at(-1)?.clientId).toMatch(/^[0-9a-f-]{36}$/)
    expect(new Set(sent.map((p) => p.clientId)).size).toBe(1)
  })
})
