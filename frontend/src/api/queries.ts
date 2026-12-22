import { keepPreviousData, queryOptions } from '@tanstack/react-query'
import { api } from './client'
import type {
  AdminReport,
  AdminStats,
  AppNotification,
  Category,
  CategoryCode,
  CoachReport,
  Exam,
  FeedItem,
  Flashcard,
  FlashcardStats,
  GameProfile,
  GoalStatus,
  League,
  LearningReport,
  Member,
  NotebookChatMessage,
  NotebookDetail,
  NotebookMastery,
  NotebookSummary,
  Page,
  PostDetail,
  PostSummary,
  QuizLeaderboard,
  QuizShareTarget,
  QuizSummary,
  QuizView,
  RankingItem,
  RankingPeriod,
  RecommendedStudy,
  ReportStatus,
  SharedQuiz,
  StudyBoard,
  StudyChallenge,
  StudyDetail,
  StudyGuide,
  StudyLog,
  StudyLogSummary,
  StudyMember,
  StudyPlan,
  SystemSnapshot,
  StudySummary,
  Subject,
  SubjectStats,
  TogetherState,
  ExamPrep,
  SessionView,
  TwoFactorStatus,
  ProductMetrics,
} from './types'

/**
 * TanStack Query 의 queryOptions 패턴: 쿼리 키와 요청 함수를 한 곳에서 정의해
 * 컴포넌트(useQuery), 무효화(invalidateQueries), 프리패치에서 같은 정의를 재사용한다.
 */

export const keys = {
  categories: ['categories'] as const,
  providers: ['auth', 'providers'] as const,
  me: ['members', 'me'] as const,
  studies: ['studies'] as const,
  studySearch: (p: object) => ['studies', 'search', p] as const,
  recruiting: ['studies', 'recruiting'] as const,
  myStudies: (page: number) => ['studies', 'me', page] as const,
  study: (id: number) => ['studies', id] as const,
  studyMembers: (id: number) => ['studies', id, 'members'] as const,
  studyPosts: (id: number, page: number) => ['studies', id, 'posts', page] as const,
  post: (id: number) => ['posts', id] as const,
  feed: ['posts', 'feed'] as const,
  logSummary: ['study-logs', 'summary'] as const,
  goalStatus: ['study-logs', 'goal-status'] as const,
  coachLatest: ['coach', 'latest'] as const,
  myLogs: (page: number) => ['study-logs', 'me', page] as const,
  recommended: ['studies', 'recommended'] as const,
  studyBoard: (id: number) => ['studies', id, 'board'] as const,
  invite: (code: string) => ['invites', code] as const,
  adminMe: ['admin', 'me'] as const,
  adminStats: ['admin', 'stats'] as const,
  adminSystem: (minutes: number) => ['admin', 'system', minutes] as const,
  adminReports: (status: string, page: number) => ['admin', 'reports', status, page] as const,
  adminProduct: ['admin', 'product'] as const,
  notebooks: ['notebooks'] as const,
  notebook: (id: number) => ['notebooks', id] as const,
  notebookMessages: (id: number) => ['notebooks', id, 'messages'] as const,
  notebookGuide: (id: number) => ['notebooks', id, 'guide'] as const,
  notebookQuizzes: (id: number) => ['notebooks', id, 'quizzes'] as const,
  notebookCards: (id: number) => ['notebooks', id, 'cards'] as const,
  quiz: (id: number) => ['quizzes', id] as const,
  quizShares: (id: number) => ['quizzes', id, 'shares'] as const,
  planner: ['planner'] as const,
  notebookMastery: (id: number) => ['notebooks', id, 'mastery'] as const,
  studyQuizzes: (studyId: number) => ['studies', studyId, 'quizzes'] as const,
  quizLeaderboard: (studyId: number, quizId: number) => ['studies', studyId, 'quizzes', quizId, 'leaderboard'] as const,
  dueCards: (notebookId?: number) => ['flashcards', 'due', notebookId ?? 'all'] as const,
  cardStats: ['flashcards', 'stats'] as const,
  notifications: ['notifications'] as const,
  unreadCount: ['notifications', 'unread-count'] as const,
  presence: ['presence'] as const,
  together: (studyId: number) => ['together', studyId] as const,
  subjects: ['subjects'] as const,
  subjectStats: (days: number) => ['subjects', 'stats', days] as const,
  exams: ['exams'] as const,
  examPrep: (examId: number) => ['exams', examId, 'prep'] as const,
  ranking: (type: 'members' | 'studies', period: RankingPeriod) => ['rankings', type, period] as const,
  game: ['game', 'me'] as const,
  analytics: ['analytics', 'me'] as const,
  league: (studyId?: number) => ['game', 'league', studyId ?? 'global'] as const,
  challenges: (studyId: number) => ['studies', studyId, 'challenges'] as const,
  twoFactor: ['security', '2fa'] as const,
  sessions: ['security', 'sessions'] as const,
}

export const categoriesQuery = queryOptions({
  queryKey: keys.categories,
  queryFn: async () => (await api.get<Category[]>('/categories')).data,
  staleTime: Infinity,
})

/** 서버에 키가 설정된 소셜 로그인 공급자 */
export const providersQuery = queryOptions({
  queryKey: keys.providers,
  queryFn: async () => (await api.get<string[]>('/auth/providers')).data,
  staleTime: Infinity,
})

export const meQuery = queryOptions({
  queryKey: keys.me,
  queryFn: async () => (await api.get<Member>('/members/me')).data,
})

export const studySearchQuery = (params: { category?: CategoryCode; keyword?: string; page: number }) =>
  queryOptions({
    queryKey: keys.studySearch(params),
    queryFn: async () =>
      (await api.get<Page<StudySummary>>('/studies', { params: { ...params, size: 12 } })).data,
    placeholderData: keepPreviousData,
  })

export const recruitingQuery = queryOptions({
  queryKey: keys.recruiting,
  queryFn: async () => (await api.get<Page<StudySummary>>('/studies/recruiting', { params: { size: 6 } })).data,
})

export const myStudiesQuery = (page = 0) =>
  queryOptions({
    queryKey: keys.myStudies(page),
    queryFn: async () => (await api.get<Page<StudySummary>>('/studies/me', { params: { page } })).data,
  })

export const studyQuery = (id: number) =>
  queryOptions({
    queryKey: keys.study(id),
    queryFn: async () => (await api.get<StudyDetail>(`/studies/${id}`)).data,
  })

export const studyMembersQuery = (id: number) =>
  queryOptions({
    queryKey: keys.studyMembers(id),
    queryFn: async () => (await api.get<StudyMember[]>(`/studies/${id}/members`)).data,
  })

export const studyPostsQuery = (id: number, page: number) =>
  queryOptions({
    queryKey: keys.studyPosts(id, page),
    queryFn: async () => (await api.get<Page<PostSummary>>(`/studies/${id}/posts`, { params: { page } })).data,
    placeholderData: keepPreviousData,
  })

export const postQuery = (id: number) =>
  queryOptions({
    queryKey: keys.post(id),
    queryFn: async () => (await api.get<PostDetail>(`/posts/${id}`)).data,
  })

export const feedQuery = queryOptions({
  queryKey: keys.feed,
  queryFn: async () => (await api.get<Page<FeedItem>>('/posts/feed', { params: { size: 6 } })).data,
})

export const logSummaryQuery = queryOptions({
  queryKey: keys.logSummary,
  queryFn: async () => (await api.get<StudyLogSummary>('/study-logs/me/summary')).data,
})

export const goalStatusQuery = queryOptions({
  queryKey: keys.goalStatus,
  queryFn: async () => (await api.get<GoalStatus>('/study-logs/me/goal-status')).data,
})

/** 리포트가 없으면 서버가 204 를 돌려주므로 null */
export const coachLatestQuery = queryOptions({
  queryKey: keys.coachLatest,
  queryFn: async () => {
    const res = await api.get<CoachReport | ''>('/coach/reports/latest')
    return res.status === 204 || !res.data ? null : res.data
  },
})

export const myLogsQuery = (page = 0) =>
  queryOptions({
    queryKey: keys.myLogs(page),
    queryFn: async () => (await api.get<Page<StudyLog>>('/study-logs/me', { params: { page, size: 5 } })).data,
  })

export const rankingQuery = (type: 'members' | 'studies', period: RankingPeriod) =>
  queryOptions({
    queryKey: keys.ranking(type, period),
    queryFn: async () => (await api.get<RankingItem[]>(`/rankings/${type}`, { params: { period, limit: 20 } })).data,
  })

export const subjectsQuery = queryOptions({
  queryKey: keys.subjects,
  queryFn: async () => (await api.get<Subject[]>('/subjects')).data,
})

export const subjectStatsQuery = (days: number) =>
  queryOptions({
    queryKey: keys.subjectStats(days),
    queryFn: async () => (await api.get<SubjectStats>('/subjects/stats', { params: { days } })).data,
    placeholderData: keepPreviousData,
  })

export const examsQuery = queryOptions({
  queryKey: keys.exams,
  queryFn: async () => (await api.get<Exam[]>('/exams')).data,
})

export const recommendedQuery = queryOptions({
  queryKey: keys.recommended,
  queryFn: async () => (await api.get<RecommendedStudy[]>('/studies/recommended', { params: { size: 6 } })).data,
})

export const inviteQuery = (code: string) =>
  queryOptions({
    queryKey: keys.invite(code),
    queryFn: async () => (await api.get<StudySummary>(`/invites/${code}`)).data,
    retry: false,
  })

/** 헤더 배지: 30초마다 (탭이 백그라운드면 멈춤) */
export const unreadCountQuery = queryOptions({
  queryKey: keys.unreadCount,
  queryFn: async () => (await api.get<{ count: number }>('/notifications/unread-count')).data.count,
  refetchInterval: 30_000,
  staleTime: 10_000,
})

export const notificationsQuery = queryOptions({
  queryKey: keys.notifications,
  queryFn: async () => (await api.get<Page<AppNotification>>('/notifications', { params: { size: 20 } })).data,
})

/** 지금 공부 중인 사람 수 */
export const presenceQuery = queryOptions({
  queryKey: keys.presence,
  queryFn: async () => (await api.get<{ studyingNow: number }>('/presence')).data.studyingNow,
  refetchInterval: 30_000,
  staleTime: 10_000,
})

export const studyBoardQuery = (studyId: number) =>
  queryOptions({
    queryKey: keys.studyBoard(studyId),
    queryFn: async () => (await api.get<StudyBoard>(`/studies/${studyId}/board`)).data,
    refetchInterval: 60_000, // "공부 중" 표시를 1분마다 갱신
  })

/** 운영자인지 (관리자 메뉴 표시용) */
export const adminMeQuery = queryOptions({
  queryKey: keys.adminMe,
  queryFn: async () => (await api.get<{ admin: boolean }>('/admin/me')).data.admin,
  staleTime: Infinity,
})

export const adminStatsQuery = queryOptions({
  queryKey: keys.adminStats,
  queryFn: async () => (await api.get<AdminStats>('/admin/stats')).data,
})

export const adminReportsQuery = (status: ReportStatus, page: number) =>
  queryOptions({
    queryKey: keys.adminReports(status, page),
    queryFn: async () => (await api.get<Page<AdminReport>>('/admin/reports', { params: { status, page } })).data,
  })

// ── AI 노트북 ─────────────────────────────────────────

export const notebooksQuery = queryOptions({
  queryKey: keys.notebooks,
  queryFn: async () => (await api.get<NotebookSummary[]>('/notebooks')).data,
})

export const notebookQuery = (id: number) =>
  queryOptions({
    queryKey: keys.notebook(id),
    queryFn: async () => (await api.get<NotebookDetail>(`/notebooks/${id}`)).data,
  })

export const notebookMessagesQuery = (id: number) =>
  queryOptions({
    queryKey: keys.notebookMessages(id),
    queryFn: async () => (await api.get<NotebookChatMessage[]>(`/notebooks/${id}/messages`)).data,
  })

export const notebookGuideQuery = (id: number) =>
  queryOptions({
    queryKey: keys.notebookGuide(id),
    // 아직 없으면 204 → null
    queryFn: async () => (await api.get<StudyGuide | ''>(`/notebooks/${id}/guide`)).data || null,
  })

export const notebookQuizzesQuery = (id: number) =>
  queryOptions({
    queryKey: keys.notebookQuizzes(id),
    queryFn: async () => (await api.get<QuizSummary[]>(`/notebooks/${id}/quizzes`)).data,
  })

export const notebookCardsQuery = (id: number) =>
  queryOptions({
    queryKey: keys.notebookCards(id),
    queryFn: async () => (await api.get<Flashcard[]>(`/notebooks/${id}/flashcards`)).data,
  })

export const quizQuery = (id: number) =>
  queryOptions({
    queryKey: keys.quiz(id),
    queryFn: async () => (await api.get<QuizView>(`/quizzes/${id}`)).data,
  })

export const notebookMasteryQuery = (notebookId: number) =>
  queryOptions({
    queryKey: keys.notebookMastery(notebookId),
    queryFn: async () => (await api.get<NotebookMastery>(`/notebooks/${notebookId}/mastery`)).data,
  })

export const plannerQuery = queryOptions({
  queryKey: keys.planner,
  // 아직 없으면 204 → null
  queryFn: async () => (await api.get<StudyPlan | ''>('/planner')).data || null,
})

export const quizSharesQuery = (quizId: number) =>
  queryOptions({
    queryKey: keys.quizShares(quizId),
    queryFn: async () => (await api.get<QuizShareTarget[]>(`/quizzes/${quizId}/shares`)).data,
  })

export const studyQuizzesQuery = (studyId: number) =>
  queryOptions({
    queryKey: keys.studyQuizzes(studyId),
    queryFn: async () => (await api.get<SharedQuiz[]>(`/studies/${studyId}/quizzes`)).data,
  })

export const quizLeaderboardQuery = (studyId: number, quizId: number) =>
  queryOptions({
    queryKey: keys.quizLeaderboard(studyId, quizId),
    queryFn: async () => (await api.get<QuizLeaderboard>(`/studies/${studyId}/quizzes/${quizId}/leaderboard`)).data,
  })

export const dueCardsQuery = (notebookId?: number) =>
  queryOptions({
    queryKey: keys.dueCards(notebookId),
    queryFn: async () => (await api.get<Flashcard[]>('/flashcards/due', { params: { notebookId, limit: 100 } })).data,
    staleTime: 0,
  })

export const cardStatsQuery = queryOptions({
  queryKey: keys.cardStats,
  queryFn: async () => (await api.get<FlashcardStats>('/flashcards/stats')).data,
})

export const gameProfileQuery = queryOptions({
  queryKey: keys.game,
  queryFn: async () => (await api.get<GameProfile>('/game/me')).data,
})

export const leagueQuery = (studyId?: number) =>
  queryOptions({
    queryKey: keys.league(studyId),
    queryFn: async () => (await api.get<League>('/game/league', { params: studyId ? { studyId } : {} })).data,
  })

export const challengesQuery = (studyId: number) =>
  queryOptions({
    queryKey: keys.challenges(studyId),
    queryFn: async () => (await api.get<StudyChallenge[]>(`/studies/${studyId}/challenges`)).data,
  })

export const analyticsQuery = queryOptions({
  queryKey: keys.analytics,
  queryFn: async () => (await api.get<LearningReport>('/analytics/me')).data,
})

/** 운영자: 시스템 상태 (30초마다 새로고침) */
export const adminSystemQuery = (minutes: number) =>
  queryOptions({
    queryKey: keys.adminSystem(minutes),
    queryFn: async () => (await api.get<SystemSnapshot>('/admin/system', { params: { minutes } })).data,
    refetchInterval: 30_000,
  })

/** 스터디 상세에서 "지금 함께 집중 중" 표시용 (방 안에서는 SSE 로 받는다) */
export const togetherQuery = (studyId: number) =>
  queryOptions({
    queryKey: keys.together(studyId),
    queryFn: async () => (await api.get<TogetherState>(`/studies/${studyId}/together`)).data,
    refetchInterval: 30_000,
  })

export const examPrepQuery = (examId: number) =>
  queryOptions({
    queryKey: keys.examPrep(examId),
    queryFn: async () => (await api.get<ExamPrep>(`/exams/${examId}/prep`)).data,
  })

export const twoFactorQuery = queryOptions({
  queryKey: keys.twoFactor,
  queryFn: async () => (await api.get<TwoFactorStatus>('/me/security/2fa')).data,
})

/** 로그인한 기기들 (지금 이 기기가 맨 앞) */
export const sessionsQuery = queryOptions({
  queryKey: keys.sessions,
  queryFn: async () => (await api.get<SessionView[]>('/me/security/sessions')).data,
})

/** 운영 → 제품 지표 (DAU·퍼널·재방문표·기능별 사용) */
export const adminProductQuery = queryOptions({
  queryKey: keys.adminProduct,
  queryFn: async () => (await api.get<ProductMetrics>('/admin/product')).data,
  staleTime: 5 * 60_000,
})
