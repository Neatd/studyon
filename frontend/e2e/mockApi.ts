import type { Page, Route } from '@playwright/test'

/** 테스트용 가짜 백엔드. 로그인 전에는 refresh 가 401 이고, 로그인하면 토큰을 준다. */
export async function mockApi(
  page: Page,
  options: { termsAgreed?: boolean; admin?: boolean; newBadge?: boolean; seedNotebook?: boolean; twoFactor?: boolean } = {},
) {
  let loggedIn = false
  // 계정 보안: 2단계 인증과 로그인한 기기 두 개 (이 맥북 + 아이폰)
  const security = {
    enabled: !!options.twoFactor,
    pending: false,
    recovery: options.twoFactor ? ['abcde-fghij'] : ([] as string[]),
    sessions: [
      { id: 'sid-mac', device: 'Chrome · macOS', ip: '211.36.*.*', startedAt: '2026-12-20T09:00:00', lastUsedAt: '2026-12-22T10:00:00', current: true },
      { id: 'sid-phone', device: 'Safari · iPhone', ip: '58.140.*.*', startedAt: '2026-12-18T21:00:00', lastUsedAt: '2026-12-21T23:10:00', current: false },
    ],
  }
  let joined = false
  const nb = {
    list: [] as { id: number; title: string; emoji: string; sourceCount: number; updatedAt: string }[],
    sources: [] as unknown[],
    messages: [] as { id: number; role: string; content: string; citations: unknown[]; generatedBy: string | null; createdAt: string }[],
    due: [] as unknown[],
    reviewed: 0,
  }
  const quiz = {
    id: 51, notebookId: 21, title: 'DB 핵심 문제', difficulty: 'NORMAL', generatedBy: 'AI', createdAt: '2026-12-13T09:03:00', mine: true,
    questions: [{ id: 61, seq: 1, type: 'MULTIPLE_CHOICE', question: '동시에 실행되는 트랜잭션이 서로 끼어들지 못하게 하는 성질은?', choices: ['원자성', '일관성', '격리성', '지속성'] }],
  }
  // 스터디 7에 김코딩이 공유한 문제집
  // 함께 집중 (스터디 7): 열공러가 먼저 방에 있다. 시각은 브라우저의 (가짜) 시계로 맞춘다
  const together = { session: null as null | Record<string, unknown>, away: false }
  const togetherState = async () => {
    const now = await page.evaluate(() => Date.now())
    return {
      session: together.session,
      participants: [
        { memberId: 3, nickname: '열공러', away: false, joinedAt: now - 60_000 },
        { memberId: 1, nickname: '테스터', away: together.away, joinedAt: now - 1000 },
      ],
      serverTime: now,
    }
  }
  if (options.seedNotebook) nb.list.push({ id: 21, title: '데이터베이스', emoji: '📗', sourceCount: 1, updatedAt: '2026-12-13T09:00:00' })
  // 시험 대비: 노트북을 고르면 계획이 생긴다 (시험은 등록할 때 D-10)
  const prep = { notebookId: null as number | null, mocks: [] as { round: number; quizId: number; createdAt: string; percent: number | null }[] }
  const prepOf = (examId: number) => {
    const exam = exams.find((e) => e.id === examId)!
    const base = { id: exam.id, title: exam.title, examDate: exam.examDate, dDay: exam.dDay }
    if (prep.notebookId === null) {
      return { exam: { ...base, notebookId: null, notebookTitle: null }, readiness: null, counts: { mastered: 0, learning: 0, weak: 0, untested: 0 }, concepts: [], untested: [], mocks: [], plan: null }
    }
    const day = (d: number, tasks: unknown[]) => {
      const date = new Date(`${exam.examDate}T00:00:00Z`)
      date.setUTCDate(date.getUTCDate() - d)
      return { date: date.toISOString().slice(0, 10), dDay: d, tasks }
    }
    const drill = { kind: 'WEAK_DRILL', title: '약점 개념 문제 5개', concepts: ['트랜잭션 격리', '인덱스'], minutes: 15, round: 0, done: false }
    const days = [
      day(10, [
        { kind: 'MOCK_EXAM', title: '모의고사 1회 (15문제)', concepts: [], minutes: 25, round: 1, done: false },
        { kind: 'CARD_REVIEW', title: '복습 카드 4장', concepts: [], minutes: 5, round: 0, done: false },
      ]),
      ...[9, 8, 6, 5, 4, 2].map((d) => day(d, [drill])),
      day(7, [{ kind: 'MOCK_EXAM', title: '모의고사 2회 (15문제)', concepts: [], minutes: 25, round: 2, done: false }]),
      day(3, [{ kind: 'MOCK_EXAM', title: '모의고사 3회 (15문제)', concepts: [], minutes: 25, round: 3, done: false }]),
      day(1, [{ kind: 'FINAL_REVIEW', title: '총정리: 헷갈리는 개념만 카드로 다시 보기 (새 문제 X)', concepts: ['트랜잭션 격리', '인덱스', '정규화'], minutes: 30, round: 0, done: false }]),
      day(0, [{ kind: 'EXAM_DAY', title: '시험 당일: 새로운 건 보지 말고 핵심만 가볍게', concepts: ['트랜잭션 격리'], minutes: 20, round: 0, done: false }]),
    ].sort((a, b) => b.dDay - a.dDay)
    return {
      exam: { ...base, notebookId: prep.notebookId, notebookTitle: '데이터베이스' },
      readiness: 52,
      counts: { mastered: 1, learning: 1, weak: 2, untested: 1 },
      concepts: [
        { concept: '트랜잭션 격리', percent: 30, level: 'WEAK', observations: 3, correct: 1, lastSeen: '2026-12-19T10:00:00' },
        { concept: '인덱스', percent: 55, level: 'WEAK', observations: 2, correct: 1, lastSeen: '2026-12-20T10:00:00' },
        { concept: '정규화', percent: 70, level: 'LEARNING', observations: 2, correct: 1, lastSeen: '2026-12-20T10:00:00' },
        { concept: '조인', percent: 90, level: 'MASTERED', observations: 4, correct: 4, lastSeen: '2026-12-18T10:00:00' },
      ],
      untested: ['뷰'],
      mocks: prep.mocks,
      plan: { readiness: 52, headline: 'D-10 · 준비도 52% · 약점 2개(트랜잭션 격리, 인덱스)부터 잡아요', days },
    }
  }
  let sharedSolved = false
  let guide: unknown = null
  let plan: unknown = null
  const sharedQuiz = {
    id: 52, notebookId: 99, title: '운영체제 교착상태', difficulty: 'NORMAL', generatedBy: 'AI', createdAt: '2026-12-12T20:00:00', mine: false,
    questions: [{ id: 62, seq: 1, type: 'TRUE_FALSE', question: '상호 배제는 교착상태의 필요조건이다.', choices: ['O', 'X'] }],
  }
  const wrongCard = {
    id: 81, notebookId: 21, front: quiz.questions[0].question, back: '정답: 격리성', origin: 'WRONG',
    intervalDays: 0, reps: 0, lapses: 0, dueAt: '2026-12-13T09:05:00', createdAt: '2026-12-13T09:05:00',
  }
  const openReports = [
    {
      id: 11, targetType: 'POST', targetId: 5, targetTitle: '[매일 알고리즘] 지금 가입하면 수익 보장', targetLink: '/posts/5',
      targetHidden: true, targetDeleted: false, reason: 'SPAM', reasonLabel: '광고·도배', detail: '광고 링크가 있어요',
      reporterNickname: '김코딩', openReportsOnTarget: 3, status: 'OPEN', createdAt: '2026-12-10T21:00:00',
    },
  ]
  const notifications = [
    { id: 2, type: 'NEW_POST', title: '[매일 알고리즘] 새 글: 오늘 범위', body: '김코딩님이 글을 올렸어요.', link: '/studies/7', read: false, createdAt: '2026-12-10T21:00:00' },
    { id: 1, type: 'GOAL_ACHIEVED', title: '오늘 목표 60분 달성! 🎉', body: null, link: '/', read: false, createdAt: '2026-12-10T20:00:00' },
  ]
  // 게임: 첫 조회에서 새 배지 하나, 챌린지는 만든 만큼
  let gameViews = 0
  const challenges: unknown[] = []
  const badge = (code: string, emoji: string, name: string, earned: boolean, progress: number, target: number) => ({
    code, emoji, name, description: `${name} 설명`, earned, progress, target, earnedAt: earned ? '2026-12-21T09:00:00' : null,
  })
  const exams: { id: number; title: string; examDate: string; subjectId: null; dDay: number }[] = []
  const member = {
    id: 1,
    email: 'tester@studyon.dev',
    nickname: '테스터',
    interests: ['IT_PROGRAMMING'],
    dailyGoalMinutes: 60,
    provider: 'LOCAL',
    termsAgreed: options.termsAgreed ?? true,
    marketingAgreed: false,
  }
  const token = { accessToken: 'e2e-token', expiresIn: 900, member }
  const emptyPage = { content: [], page: 0, size: 12, totalElements: 0, totalPages: 0, hasNext: false }
  const today = new Date()
  const iso = (d: Date) => d.toISOString().slice(0, 10)
  const days = (n: number) =>
    Array.from({ length: n }, (_, i) => {
      const d = new Date(today)
      d.setDate(d.getDate() - (n - 1 - i))
      return iso(d)
    })

  const json = (route: Route, status: number, body?: unknown) =>
    route.fulfill({ status, contentType: 'application/json', body: body === undefined ? '' : JSON.stringify(body) })

  await page.route('**/api/**', async (route) => {
    const url = new URL(route.request().url())
    const path = url.pathname.replace(/^\/api/, '')
    const method = route.request().method()

    if (path === '/auth/refresh') {
      return loggedIn ? json(route, 200, token) : json(route, 401, { status: 401, code: 'INVALID_REFRESH_TOKEN' })
    }
    if (path === '/auth/login' && method === 'POST') {
      const body = route.request().postDataJSON() as { password: string }
      if (body.password !== 'password1234') {
        return json(route, 401, { status: 401, code: 'INVALID_CREDENTIALS', detail: '이메일 또는 비밀번호가 일치하지 않습니다.' })
      }
      if (security.enabled) return json(route, 200, { twoFactorRequired: true, challenge: 'chal-1', expiresIn: 300 })
      loggedIn = true
      return json(route, 200, token)
    }
    if (path === '/auth/2fa' && method === 'POST') {
      const { code } = route.request().postDataJSON() as { code: string }
      const recovery = security.recovery.indexOf(code.toLowerCase())
      if (code !== '123456' && recovery < 0) {
        return json(route, 400, { status: 400, code: 'TWO_FACTOR_INVALID_CODE', detail: '인증 코드가 맞지 않아요. 앱의 최신 코드를 입력해주세요.' })
      }
      if (recovery >= 0) security.recovery.splice(recovery, 1)
      loggedIn = true
      return json(route, 200, token)
    }
    if (path === '/me/security/2fa' && method === 'GET') {
      return json(route, 200, { enabled: security.enabled, enabledAt: security.enabled ? '2026-12-22T10:00:00' : null, recoveryCodesLeft: security.recovery.length })
    }
    if (path === '/me/security/2fa/setup' && method === 'POST') {
      security.pending = true
      return json(route, 200, { secret: 'JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP', otpauthUri: 'otpauth://totp/StudyOn:tester%40studyon.dev?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP&issuer=StudyOn' })
    }
    if (path === '/me/security/2fa/enable' && method === 'POST') {
      const { code } = route.request().postDataJSON() as { code: string }
      if (code !== '123456') return json(route, 400, { status: 400, code: 'TWO_FACTOR_INVALID_CODE', detail: '인증 코드가 맞지 않아요. 앱의 최신 코드를 입력해주세요.' })
      security.enabled = true
      security.recovery = Array.from({ length: 10 }, (_, i) => `code${i}-xxxxx`)
      return json(route, 200, { codes: security.recovery })
    }
    if (path === '/me/security/2fa/disable' && method === 'POST') {
      security.enabled = false
      security.recovery = []
      return route.fulfill({ status: 204 })
    }
    if (path === '/me/security/sessions' && method === 'GET') return json(route, 200, security.sessions)
    if (path === '/me/security/sessions' && method === 'DELETE') {
      const revoked = security.sessions.filter((s) => !s.current).length
      security.sessions = security.sessions.filter((s) => s.current)
      return json(route, 200, { revoked })
    }
    const sessionMatch = path.match(/^\/me\/security\/sessions\/(.+)$/)
    if (sessionMatch && method === 'DELETE') {
      security.sessions = security.sessions.filter((s) => s.id !== decodeURIComponent(sessionMatch[1]))
      return route.fulfill({ status: 204 })
    }
    if (path === '/auth/providers') return json(route, 200, [])
    if (path === '/auth/password/forgot' && method === 'POST') return route.fulfill({ status: 204 })
    if (path === '/auth/password/reset' && method === 'POST') return route.fulfill({ status: 204 })
    if (path === '/members/me/consent' && method === 'POST') {
      member.termsAgreed = true
      return json(route, 200, member)
    }
    if (path === '/categories') {
      return json(route, 200, [
        { code: 'IT_PROGRAMMING', label: '개발/프로그래밍' },
        { code: 'ACADEMICS', label: '학문/외국어' },
      ])
    }
    if (path === '/studies') {
      const keyword = url.searchParams.get('keyword')
      const study = {
        id: 7,
        name: keyword ? `${keyword} 스터디` : '매일 알고리즘',
        description: '하루 한 문제',
        category: { code: 'IT_PROGRAMMING', label: '개발/프로그래밍' },
        memberCount: 2,
        maxMembers: 8,
        full: false,
        leader: { id: 2, nickname: '김코딩' },
        createdAt: '2026-12-01T09:00:00',
      }
      return json(route, 200, { ...emptyPage, content: [study], totalElements: 1, totalPages: 1 })
    }
    if (path === '/study-logs/me/summary') {
      return json(route, 200, {
        todayFocusSeconds: 1800,
        todayPostureWarnings: 2,
        todaySessions: 1,
        todayPostureScore: 82,
        weekFocusSeconds: 7200,
        weekPostureScore: 80,
        weekIssues: [{ code: 'HEAD_DOWN', label: '거북목·고개 숙임', count: 3 }],
        daily: days(7).map((date) => ({ date, focusSeconds: 1200, postureWarnings: 0, postureScore: 80 })),
      })
    }
    if (path === '/study-logs/me/goal-status') {
      return json(route, 200, {
        dailyGoalMinutes: 60,
        todayFocusSeconds: 1800,
        todayGoalPercent: 50,
        currentStreak: 3,
        longestStreak: 5,
        goalAchievedDaysThisWeek: 2,
        heatmap: days(84).map((date, i) => ({ date, focusSeconds: i % 3 ? 1800 : 0, level: i % 3 ? 3 : 0 })),
      })
    }
    if (path === '/push/config') return json(route, 200, { publicKey: 'BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8', devices: 0 })
    if (path === '/planner' && method === 'GET') return plan ? json(route, 200, plan) : route.fulfill({ status: 204 })
    if (path === '/planner' && method === 'POST') {
      const day = (offset: number) => {
        const d = new Date()
        d.setDate(d.getDate() + offset)
        return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
      }
      plan = {
        start: day(0), headline: '정보처리기사 D-5 — 이번 주는 알고리즘 70% · 복습 30% 비중으로 짰어요.', generatedBy: 'RULE',
        createdAt: '2026-12-14T09:00:00', stale: false,
        days: Array.from({ length: 7 }, (_, i) => ({
          date: day(i), today: i === 0, plannedMinutes: 90,
          blocks: [
            { subjectId: null, subject: '복습 카드', color: null, minutes: 15, kind: 'REVIEW', task: '오늘 복습할 카드 3장', doneMinutes: null },
            { subjectId: 1, subject: '알고리즘', color: '#6366f1', minutes: 75, kind: 'STUDY', task: '기출·실전 문제 풀이 (D-5)', doneMinutes: i === 0 ? 30 : null },
          ],
        })),
      }
      return json(route, 200, plan)
    }
    if (path === '/subjects' && method === 'GET') return json(route, 200, [{ id: 1, name: '알고리즘', color: '#6366f1' }])
    if (path === '/subjects/stats') {
      return json(route, 200, {
        days: Number(url.searchParams.get('days') ?? 7),
        totalSeconds: 7200,
        subjects: [
          { subjectId: 1, name: '알고리즘', color: '#6366f1', focusSeconds: 5400, sessions: 3, percent: 75 },
          { subjectId: null, name: '과목 없음', color: '#94a3b8', focusSeconds: 1800, sessions: 1, percent: 25 },
        ],
      })
    }
    if (path === '/exams' && method === 'GET') return json(route, 200, exams)
    const prepMatch = path.match(/^\/exams\/(\d+)\/(prep|notebook|mocks)$/)
    if (prepMatch) {
      const examId = Number(prepMatch[1])
      if (prepMatch[2] === 'notebook' && method === 'PUT') {
        prep.notebookId = (route.request().postDataJSON() as { notebookId: number }).notebookId
      }
      if (prepMatch[2] === 'mocks' && method === 'POST') {
        if (prep.mocks.length === 0) prep.mocks.push({ round: 1, quizId: 51, createdAt: '2026-12-21T20:00:00', percent: null })
        return json(route, 201, { quizId: 51, round: 1 })
      }
      return json(route, 200, prepOf(examId))
    }
    if (path === '/exams' && method === 'POST') {
      const body = route.request().postDataJSON() as { title: string; examDate: string }
      const exam = { id: exams.length + 1, title: body.title, examDate: body.examDate, subjectId: null, dDay: 10 }
      exams.push(exam)
      return json(route, 201, exam)
    }
    const studyOf = (myRole: string | null) => ({
      id: 7,
      name: '매일 알고리즘',
      description: '하루 한 문제',
      category: { code: 'IT_PROGRAMMING', label: '개발/프로그래밍' },
      memberCount: myRole ? 3 : 2,
      maxMembers: 8,
      full: false,
      leader: { id: 2, nickname: '김코딩' },
      createdAt: '2026-12-01T09:00:00',
      myRole,
      weeklyGoalMinutes: 600,
    })
    if (path === '/auth/signup' && method === 'POST') return json(route, 201, member)
    if (path === '/members/me' && method === 'GET') return json(route, 200, member)
    if (path === '/members/me' && method === 'PATCH') {
      Object.assign(member, route.request().postDataJSON())
      return json(route, 200, member)
    }
    if (path === '/members/me/goal' && method === 'PATCH') {
      member.dailyGoalMinutes = (route.request().postDataJSON() as { dailyGoalMinutes: number }).dailyGoalMinutes
      return json(route, 200, member)
    }
    if (path === '/studies/recommended') {
      return json(route, 200, joined ? [] : [{ study: studyOf(null), reasons: ['관심 분야 · 개발/프로그래밍', '이번 주 12시간 함께 공부'] }])
    }
    if (path === '/studies/7/members' && method === 'POST') {
      joined = true
      return json(route, 201, studyOf('MEMBER'))
    }
    if (path === '/studies/7/board') {
      return json(route, 200, {
        weekStart: '2026-12-07',
        weekEnd: '2026-12-13',
        weeklyGoalMinutes: 600,
        totalWeekSeconds: 54000,
        achievedMembers: 1,
        studyingNow: 1,
        members: [
          { memberId: 3, nickname: '열공러', role: 'MEMBER', weekSeconds: 39600, todaySeconds: 7200, goalPercent: 110, studyingNow: true, lastStudiedAt: '2026-12-10T22:00:00' },
          { memberId: 1, nickname: '테스터', role: 'MEMBER', weekSeconds: 14400, todaySeconds: 1800, goalPercent: 40, studyingNow: false, lastStudiedAt: '2026-12-10T20:00:00' },
        ],
      })
    }
    if (path === '/studies/7/quizzes' && method === 'GET') {
      return json(route, 200, [{
        quizId: 52, title: sharedQuiz.title, difficulty: 'NORMAL', questionCount: 1, sharedById: 2, sharedByNickname: '김코딩',
        message: '이번 주 OS 범위예요', sharedAt: '2026-12-12T20:00:00', solvedMembers: sharedSolved ? 2 : 1, memberCount: 2,
        averagePercent: sharedSolved ? 100 : 100, myFirstPercent: sharedSolved ? 100 : null, myBestPercent: sharedSolved ? 100 : null, canUnshare: false,
      }])
    }
    if (path === '/studies/7/quizzes/52/leaderboard') {
      const others = [{ rank: 1, memberId: 2, nickname: '김코딩', firstPercent: 100, bestPercent: 100, attempts: 1, firstAt: '2026-12-12T20:05:00', me: false }]
      return json(route, 200, {
        studyId: 7, studyName: '매일 알고리즘', quizId: 52, quizTitle: sharedQuiz.title, questionCount: 1, memberCount: 2,
        solved: sharedSolved, averagePercent: 100,
        ranking: sharedSolved ? [...others, { rank: 1, memberId: 1, nickname: '테스터', firstPercent: 100, bestPercent: 100, attempts: 1, firstAt: '2026-12-13T09:10:00', me: true }] : others,
        questions: sharedSolved ? [{ questionId: 62, seq: 1, question: sharedQuiz.questions[0].question, correctPercent: 100, solvedCount: 2 }] : [],
      })
    }
    if (path === '/quizzes/52' && method === 'GET') return json(route, 200, sharedQuiz)
    if (path === '/quizzes/52/attempts' && method === 'POST') {
      sharedSolved = true
      return json(route, 201, {
        attemptId: 72, quizId: 52, title: sharedQuiz.title, score: 1, total: 1, percent: 100, newFlashcards: 0, createdAt: '2026-12-13T09:10:00',
        results: [{
          questionId: 62, seq: 1, type: 'TRUE_FALSE', question: sharedQuiz.questions[0].question, choices: ['O', 'X'],
          yourAnswer: 'O', correctAnswer: 'O', correct: true, explanation: '네 가지 필요조건 중 하나예요.', source: null,
        }],
      })
    }
    if (path === '/studies/7/members') {
      return json(route, 200, [{ memberId: 2, nickname: '김코딩', role: 'LEADER', joinedAt: '2026-12-01T09:00:00' }])
    }
    if (path === '/studies/7') return json(route, 200, studyOf(joined ? 'MEMBER' : null))
    if (path === '/invites/abcd2345' || path === '/invites/ABCD2345') return json(route, 200, studyOf(null))
    if (path.startsWith('/invites/') && path.endsWith('/join') && method === 'POST') {
      joined = true
      return json(route, 201, studyOf('MEMBER'))
    }
    if (path.startsWith('/invites/')) return json(route, 404, { status: 404, code: 'INVALID_INVITE', detail: '초대 링크가 올바르지 않아요.' })
    if (path === '/reports' && method === 'POST') return route.fulfill({ status: 201 })
    if (path === '/admin/me') return json(route, 200, { admin: options.admin ?? false })
    if (path === '/admin/system') {
      const samples = Array.from({ length: 60 }, (_, i) => ({
        at: `2026-12-21T${String(12 + Math.floor(i / 60)).padStart(2, '0')}:${String(i % 60).padStart(2, '0')}:00`,
        requests: 40 + (i % 7) * 5, serverErrors: i === 42 ? 2 : 0, clientErrors: 1, meanMs: 35 + (i % 5) * 6,
        withinSloPercent: i === 42 ? 88 : 98, heapUsedMb: 180 + (i % 10) * 4, cpuPercent: 6 + (i % 4), dbActive: 1, dbPending: 0,
        aiCalls: i % 9 === 0 ? 1 : 0, aiFailures: 0, loginFailures: 0, rateLimited: 0,
      }))
      return json(route, 200, {
        current: {
          at: '2026-12-21T13:00:00', uptimeMinutes: 1500, heapUsedMb: 214, heapMaxMb: 525, cpuPercent: 7, threads: 41, gcPauses: 120,
          gcPauseMs: 830, dbActive: 1, dbIdle: 9, dbPending: 0, dbMax: 10, requests: 182340, serverErrors: 3, withinSloPercent: 97, sloMs: 300,
        },
        samples,
        endpoints: [
          { method: 'GET', uri: '/api/analytics/me', requests: 820, serverErrors: 0, clientErrors: 0, meanMs: 84, maxMs: 410, withinSloPercent: 96 },
          { method: 'POST', uri: '/api/notebooks/{notebookId}/messages/stream', requests: 95, serverErrors: 2, clientErrors: 3, meanMs: 6400, maxMs: 21000, withinSloPercent: 0 },
          { method: 'GET', uri: '/api/rankings/members', requests: 5200, serverErrors: 0, clientErrors: 0, meanMs: 12, maxMs: 380, withinSloPercent: 99 },
        ],
        caches: [{ name: 'rankings', hits: 4980, misses: 220, hitPercent: 95 }, { name: 'league', hits: 610, misses: 90, hitPercent: 87 }],
        ai: { 'chat·success': 88, 'chat·failure': 2, 'quiz·success': 14 },
        logins: { success: 412, failure: 37 },
      })
    }
    if (path === '/admin/product') {
      // 2026-12-23(수) 기준, 값은 고정: 28일 활성, 퍼널 120명, 재방문표 8주, 기능 6개
      const day = (back: number) => new Date(Date.UTC(2026, 11, 23 - back)).toISOString().slice(0, 10)
      return json(route, 200, {
        today: day(0),
        overview: { dau: 86, wau: 312, mau: 640, stickiness: 0.142 },
        daily: Array.from({ length: 28 }, (_, i) => ({ date: day(27 - i), active: 60 + ((i * 7) % 30), newcomers: i === 27 ? 9 : 3 })),
        funnel: {
          from: day(41),
          to: day(14),
          steps: [
            { key: 'signup', label: '가입', members: 120, rate: 1 },
            { key: 'first_focus', label: '7일 안에 첫 집중', members: 78, rate: 0.65 },
            { key: 'returned', label: '다른 날 다시 옴 (1~6일)', members: 54, rate: 0.45 },
            { key: 'week2', label: '2주차에도 옴 (7~13일)', members: 33, rate: 0.275 },
          ],
        },
        cohorts: Array.from({ length: 8 }, (_, c) => {
          const age = 7 - c // 몇 주 전 가입
          return {
            weekStart: day(2 + 7 * age),
            size: c === 0 ? 0 : 20 + c,
            rates: Array.from({ length: 8 }, (_, k) => (c === 0 || k > age ? null : k === 0 ? 1 : Math.round((0.5 - k * 0.05) * 1000) / 1000)),
            partialWeek: age,
          }
        }),
        features: [
          { feature: 'FOCUS', label: '집중 타이머', members: 240, share: 0.769, previousMembers: 228 },
          { feature: 'TOGETHER', label: '함께 집중', members: 41, share: 0.131, previousMembers: 30 },
          { feature: 'REVIEW', label: '문제·카드 복습', members: 96, share: 0.308, previousMembers: 96 },
          { feature: 'NOTEBOOK', label: 'AI 노트북', members: 130, share: 0.417, previousMembers: 141 },
          { feature: 'STUDY', label: '스터디·게시판', members: 88, share: 0.282, previousMembers: 80 },
          { feature: 'PLAN', label: '계획·시험', members: 52, share: 0.167, previousMembers: 47 },
        ],
      })
    }
    if (path === '/admin/stats') {
      return json(route, 200, {
        members: 1280, studies: 96, posts: 2210, studyLogs: 18452, openReports: openReports.length,
        weeklyActiveMembers: 412, todayLearners: 133, avgFocusMinutesPerLearner7d: 94,
        daily: days(14).map((date, i) => ({ date, signups: 10 + i, learners: 90 + i * 3, sessions: 200, focusSeconds: 500000, postureScore: 81 })),
      })
    }
    if (path === '/admin/reports') {
      return json(route, 200, { ...emptyPage, content: url.searchParams.get('status') === 'OPEN' ? openReports : [] })
    }
    if (path.startsWith('/admin/reports/') && method === 'POST') {
      openReports.length = 0
      return json(route, 200, { resolved: 3 })
    }
    // ── AI 노트북 ──
    if (path === '/notebooks' && method === 'GET') return json(route, 200, nb.list)
    if (path === '/notebooks' && method === 'POST') {
      const body = route.request().postDataJSON() as { title: string; emoji: string }
      const created = { id: 21, title: body.title, emoji: body.emoji, sourceCount: 0, updatedAt: '2026-12-13T09:00:00' }
      nb.list.push(created)
      return json(route, 201, created)
    }
    if (path === '/notebooks/21' && method === 'GET') {
      return json(route, 200, {
        id: 21, title: nb.list[0]?.title ?? '노트북', emoji: '📗', sources: nb.sources,
        ai: { available: true, remainingToday: 29, dailyLimit: 30 }, createdAt: '2026-12-13T09:00:00',
      })
    }
    if (path === '/notebooks/21/sources/images' && method === 'POST') {
      // Playwright 는 스트리밍된 multipart 본문을 다 주지 않으므로 형식만 확인 (보낸 파일은 테스트가 FormData 로 검사)
      if (!((await route.request().allHeaders())['content-type'] ?? '').startsWith('multipart/form-data')) {
        return json(route, 400, { code: 'IMAGE_UPLOAD_INVALID', detail: '사진 형식 오류' })
      }
      const source = { id: 32, title: '사진 2장 (2026-12-21)', type: 'IMAGE', pageCount: 2, charCount: 1234, extraction: 'OCR', createdAt: '2026-12-21T09:01:00' }
      nb.sources.push(source)
      return json(route, 201, source)
    }
    if (path === '/notebooks/21/sources/text' && method === 'POST') {
      const body = route.request().postDataJSON() as { title: string }
      const source = { id: 31, title: body.title, type: 'TEXT', pageCount: 0, charCount: 460, extraction: 'PASTE', createdAt: '2026-12-13T09:01:00' }
      nb.sources.push(source)
      return json(route, 201, source)
    }
    if (path === '/notebooks/21/messages' && method === 'GET') return json(route, 200, nb.messages)
    if ((path === '/notebooks/21/messages' || path === '/notebooks/21/messages/stream') && method === 'POST') {
      const { question, tutor } = route.request().postDataJSON() as { question: string; tutor?: boolean }
      nb.messages.push({ id: nb.messages.length + 1, role: 'USER', content: question, citations: [], generatedBy: null, createdAt: '2026-12-13T09:02:00' })
      const answer = tutor ? {
        id: nb.messages.length + 1, role: 'AI', generatedBy: 'AI', createdAt: '2026-12-13T09:02:05', mode: 'TUTOR',
        content: '좋은 질문이에요! 바로 답하기 전에, 책에서 원하는 쪽을 빨리 찾을 때 무엇을 보는지 떠올려 볼까요? [1]',
        citations: [{ index: 1, chunkId: 41, sourceId: 31, sourceTitle: 'DB 요약', page: '', excerpt: '인덱스는 검색 속도를…' }],
      } : {
        id: nb.messages.length + 1, role: 'AI', generatedBy: 'AI', createdAt: '2026-12-13T09:02:05',
        content: '인덱스는 검색 속도를 높이기 위한 자료구조예요 [1]. 대신 삽입·삭제 비용이 늘어요 [1].',
        citations: [{ index: 1, chunkId: 41, sourceId: 31, sourceTitle: 'DB 요약', page: '', excerpt: '인덱스는 검색 속도를…' }],
      }
      nb.messages.push(answer)
      if (path.endsWith('/stream')) {
        // 실제 서버처럼 글 조각(delta) 몇 개 뒤에 인용이 검증된 최종 답변(done)
        const deltas = ['인덱스는 검색 속도를 ', '높이기 위한 자료구조예요 [1]. ', '대신 삽입·삭제 비용이 늘어요 [1].']
        const body = deltas.map((t) => `event:delta\ndata:${JSON.stringify({ t })}\n\n`).join('') + `event:done\ndata:${JSON.stringify(answer)}\n\n`
        return route.fulfill({ status: 200, contentType: 'text/event-stream', body })
      }
      return json(route, 200, answer)
    }
    if (path === '/notebooks/21/chunks/41') {
      return json(route, 200, { chunkId: 41, sourceTitle: 'DB 요약', page: '', content: '인덱스는 검색 속도를 높이기 위한 자료구조로 주로 B-Tree 를 사용한다.' })
    }
    if (path === '/notebooks/21/guide' && method === 'GET') return guide ? json(route, 200, guide) : route.fulfill({ status: 204 })
    if (path === '/notebooks/21/guide' && method === 'POST') {
      guide = {
        id: 91, summary: '트랜잭션과 인덱스를 다뤄요. 인덱스는 검색을 빠르게 해요.', keyPoints: ['ACID 를 기억', '인덱스는 쓰기 비용이 든다'],
        terms: [{ term: '인덱스', definition: '검색 속도를 높이는 자료구조' }], questions: ['인덱스를 언제 쓰면 안 될까?'],
        mindMap: { topic: 'DB 필기', children: [
          { topic: '트랜잭션', children: [{ topic: 'ACID', children: [] }, { topic: '격리 수준', children: [] }] },
          { topic: '인덱스', children: [{ topic: 'B-Tree', children: [] }] },
        ] },
        generatedBy: 'AI', createdAt: '2026-12-13T09:01:00',
      }
      return json(route, 200, guide)
    }
    if (path === '/notebooks/21/quizzes' && method === 'GET') return json(route, 200, [])
    if (path === '/notebooks/21/flashcards' && method === 'GET') return json(route, 200, [])
    if (path === '/notebooks/21/quizzes' && method === 'POST') return json(route, 201, quiz)
    if (path === '/quizzes/51' && method === 'GET') return json(route, 200, quiz)
    if (path === '/notebooks/21/mastery') {
      return json(route, 200, {
        concepts: [
          { concept: '격리성', percent: 25, level: 'WEAK', observations: 2, correct: 0, lastSeen: '2026-12-13T09:05:00' },
          { concept: '인덱스', percent: 75, level: 'LEARNING', observations: 1, correct: 1, lastSeen: '2026-12-13T09:05:00' },
          { concept: '정규화', percent: 86, level: 'MASTERED', observations: 3, correct: 3, lastSeen: '2026-12-13T09:05:00' },
        ],
        weakest: ['격리성', '인덱스'], mastered: 1, learning: 1, weak: 1,
      })
    }
    if (path === '/quizzes/51/attempts/71/questions/61/feedback' && method === 'POST') {
      return json(route, 200, {
        diagnosis: '원자성과 격리성은 둘 다 트랜잭션 성질이라 헷갈리기 쉬워요.',
        explanation: '격리성은 동시에 실행되는 트랜잭션이 서로 끼어들지 못하게 하는 성질이에요.',
        tip: '"동시에" 가 나오면 격리성, "전부 아니면 전무" 면 원자성',
        practice: { type: 'TRUE_FALSE', question: '격리성은 트랜잭션이 전부 반영되거나 전혀 반영되지 않는 성질이다.', choices: ['O', 'X'], answer: 'X', explanation: '그건 원자성이에요.' },
        generatedBy: 'AI',
      })
    }
    if (path === '/quizzes/51/attempts' && method === 'POST') {
      const { answers } = route.request().postDataJSON() as { answers: Record<string, string> }
      const correct = answers['61'] === '격리성'
      nb.due = correct ? [] : [wrongCard]
      return json(route, 201, {
        attemptId: 71, quizId: 51, title: quiz.title, score: correct ? 1 : 0, total: 1, percent: correct ? 100 : 0,
        newFlashcards: correct ? 0 : 1, createdAt: '2026-12-13T09:05:00',
        results: [{
          questionId: 61, seq: 1, type: 'MULTIPLE_CHOICE', question: quiz.questions[0].question, choices: quiz.questions[0].choices,
          yourAnswer: answers['61'] ?? null, correctAnswer: '격리성', correct,
          explanation: '격리성은 동시에 실행되는 트랜잭션이 서로 끼어들지 못하게 하는 성질이에요.',
          source: { chunkId: 41, sourceTitle: 'DB 요약', page: '', excerpt: '격리성은 동시에 실행되는…' },
        }],
      })
    }
    if (path === '/flashcards/due') return json(route, 200, nb.due)
    if (path === '/flashcards/stats') return json(route, 200, { dueNow: nb.due.length, reviewedToday: nb.reviewed, accuracyToday: 100, totalCards: 1 })
    if (path.match(/^\/flashcards\/\d+\/review$/) && method === 'POST') {
      nb.reviewed++
      nb.due = []
      return json(route, 200, { ...wrongCard, intervalDays: 1 })
    }
    if (path === '/presence') return json(route, 200, { studyingNow: 3 })
    if (path === '/presence/heartbeat') return route.fulfill({ status: 204 })
    if (path === '/notifications/unread-count') return json(route, 200, { count: notifications.filter((n) => !n.read).length })
    if (path === '/notifications') return json(route, 200, { ...emptyPage, content: notifications, totalElements: notifications.length })
    if (path === '/notifications/read-all' && method === 'POST') {
      notifications.forEach((n) => (n.read = true))
      return route.fulfill({ status: 204 })
    }
    const readMatch = path.match(/^\/notifications\/(\d+)\/read$/)
    if (readMatch && method === 'POST') {
      notifications.filter((n) => n.id === Number(readMatch[1])).forEach((n) => (n.read = true))
      return route.fulfill({ status: 204 })
    }
    if (path === '/game/me') {
      gameViews++
      return json(route, 200, {
        nickname: '테스터',
        level: { level: 3, title: '새싹', totalXp: 340, levelStartXp: 300, nextLevelXp: 600 },
        levelProgressPercent: 13,
        week: { start: '2026-12-21', end: '2026-12-27', xp: 125, focusMinutes: 95, quizzes: 3, cards: 15, studyDays: 2, globalRank: 4, players: 37 },
        longestStreak: 5,
        badges: [
          badge('FIRST_FOCUS', '🌱', '첫 집중', true, 1, 1),
          badge('STREAK_7', '🔥', '7일 연속', false, 5, 7),
          badge('QUIZ_10', '📝', '문제집 10회', false, 3, 10),
        ],
        newlyEarned: options.newBadge && gameViews === 1 ? ['FIRST_FOCUS'] : [],
      })
    }
    if (path === '/analytics/me') {
      const hours = Array.from({ length: 24 }, (_, h) => ({
        hour: h,
        focusMinutes: h === 21 ? 620 : h === 22 ? 410 : h === 9 ? 180 : 0,
        focusRate: h === 21 ? 81 : h === 9 ? 95 : null,
        postureScore: h === 21 ? 70 : h === 9 ? 86 : null,
      }))
      const heat = Array.from({ length: 7 }, (_, d) => Array.from({ length: 24 }, (_, h) => (h === 21 || h === 22 ? (d < 5 ? 45 : 10) : h === 9 && d % 2 === 0 ? 30 : 0)))
      return json(route, 200, {
        from: '2026-11-24', to: '2026-12-21', totalMinutes: 1210, sessions: 33, hours,
        weekdays: ['월', '화', '수', '목', '금', '토', '일'].map((label, i) => ({ weekday: i, label, focusMinutes: i < 5 ? 210 : 80, studyDays: i < 5 ? 4 : 1, days: 4 })),
        heatmap: { minutes: heat, max: 45 },
        lengths: [
          { label: '15분 미만', sessions: 0, focusRate: null, postureScore: null },
          { label: '15~30분', sessions: 2, focusRate: 93, postureScore: 88 },
          { label: '30~60분', sessions: 10, focusRate: 95, postureScore: 85 },
          { label: '60~90분', sessions: 8, focusRate: 84, postureScore: 74 },
          { label: '90분 이상', sessions: 13, focusRate: 80, postureScore: 70 },
        ],
        subjects: [
          { subjectId: 1, name: '자료구조', color: '#6366f1', minutes: 900, previousMinutes: 300, sharePercent: 74 },
          { subjectId: 2, name: '영어', color: '#10b981', minutes: 60, previousMinutes: 500, sharePercent: 5 },
        ],
        issues: [{ code: 'FORWARD_HEAD', label: '머리 앞으로 내밂', count: 66 }],
        weeks: ['2026-11-23', '2026-11-30', '2026-12-07', '2026-12-14', '2026-12-21'].map((start, i) => ({
          start, focusMinutes: [300, 340, 420, 380, 60][i], studyDays: [4, 5, 6, 5, 1][i], postureScore: [72, 73, 75, 78, 80][i],
          quizPercent: i === 3 ? 90 : null, quizzes: i === 3 ? 1 : 0, recallPercent: i === 2 ? 50 : null, reviews: i === 2 ? 2 : 0, current: i === 4,
        })),
        weekly: {
          start: '2026-12-14', end: '2026-12-20', focusMinutes: 380, previousFocusMinutes: 420, changePercent: -10, studyDays: 5, goalDays: 3,
          sessions: 8, averageSessionMinutes: 47, dailyMinutes: [60, 80, 40, 90, 110, 0, 0], bestDay: '금', postureScore: 78,
          previousPostureScore: 75, quizPercent: 90, reviews: 0, topSubject: '자료구조',
        },
        insights: [
          { tone: 'info', emoji: '⏰', title: '주로 21~23시에 공부해요', detail: '최근 4주 공부 시간의 85%가 이 두 시간에 몰려 있어요.' },
          { tone: 'good', emoji: '🎯', title: '9시대 집중률이 95%로 가장 높아요', detail: '평균 88%보다 높아요.' },
          { tone: 'warn', emoji: '🪑', title: '60분이 넘으면 자세 점수가 13점 떨어져요', detail: '50분마다 일어나 스트레칭해 보세요.' },
        ],
      })
    }
    if (path === '/game/league') {
      const study = url.searchParams.get('studyId')
      const top = study
        ? [{ rank: 1, memberId: 3, nickname: '열공러', xp: 410, me: false }, { rank: 2, memberId: 1, nickname: '테스터', xp: 125, me: true }]
        : [1, 2, 3].map((r) => ({ rank: r, memberId: 10 + r, nickname: `상위권${r}`, xp: 500 - r * 50, me: false }))
      const me = { rank: study ? 2 : 4, memberId: 1, nickname: '테스터', xp: 125, me: true }
      return json(route, 200, { start: '2026-12-21', end: '2026-12-27', scope: study ? 'STUDY' : 'GLOBAL', players: study ? 2 : 37, top, me })
    }
    if (path === '/studies/7/together/stream') {
      return route.fulfill({
        status: 200,
        headers: { 'Content-Type': 'text/event-stream' },
        body: `event: state\ndata: ${JSON.stringify(await togetherState())}\n\n`,
      })
    }
    if (path === '/studies/7/together/away' && method === 'PUT') {
      together.away = (route.request().postDataJSON() as { away: boolean }).away
      return route.fulfill({ status: 204 })
    }
    if (path === '/studies/7/together' && method === 'POST') {
      const body = route.request().postDataJSON() as { focusMinutes: number; breakMinutes: number; rounds: number }
      const now = await page.evaluate(() => Date.now())
      const total = (body.focusMinutes * body.rounds + body.breakMinutes * (body.rounds - 1)) * 60_000
      together.session = {
        id: 5, hostId: 1, hostNickname: '테스터', ...body, startedAt: now, endsAt: now + total,
        phase: 'FOCUS', round: 1, phaseEndsAt: now + body.focusMinutes * 60_000,
      }
      return json(route, 201, await togetherState())
    }
    if (path === '/studies/7/together' && method === 'DELETE') {
      together.session = null
      return json(route, 200, await togetherState())
    }
    if (path === '/studies/7/together') return json(route, 200, await togetherState())
    if (path === '/study-logs' && method === 'POST') return json(route, 201, { id: 900 })
    if (path === '/studies/7/challenges' && method === 'POST') {
      const body = route.request().postDataJSON() as { title: string; metric: string; target: number; days: number }
      const c = {
        id: 90 + challenges.length, title: body.title, metric: body.metric, metricLabel: '집중', unit: '분', target: body.target,
        startDate: '2026-12-21', endDate: '2026-12-27', status: 'ACTIVE', daysLeft: body.days, creatorId: 1, canDelete: true,
        completed: 1, participants: 2,
        mine: { memberId: 1, nickname: '테스터', value: 95, percent: 31, done: false, me: true },
        members: [
          { memberId: 3, nickname: '열공러', value: 320, percent: 100, done: true, me: false },
          { memberId: 1, nickname: '테스터', value: 95, percent: 31, done: false, me: true },
        ],
      }
      challenges.push(c)
      return json(route, 201, c)
    }
    if (path === '/studies/7/challenges') return json(route, 200, challenges)
    if (path === '/coach/reports/latest') return route.fulfill({ status: 204, body: '' })
    if (path.startsWith('/studies/') || path.startsWith('/posts/')) return json(route, 200, emptyPage)
    return json(route, 404, { status: 404 })
  })
}
