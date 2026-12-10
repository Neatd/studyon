import type { Page, Route } from '@playwright/test'

/** 테스트용 가짜 백엔드. 로그인 전에는 refresh 가 401 이고, 로그인하면 토큰을 준다. */
export async function mockApi(page: Page, options: { termsAgreed?: boolean; admin?: boolean } = {}) {
  let loggedIn = false
  let joined = false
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
      loggedIn = true
      return json(route, 200, token)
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
    if (path === '/coach/reports/latest') return route.fulfill({ status: 204, body: '' })
    if (path.startsWith('/studies/') || path.startsWith('/posts/')) return json(route, 200, emptyPage)
    return json(route, 404, { status: 404 })
  })
}
