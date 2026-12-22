// 백엔드 DTO 와 1:1 로 맞춘 타입 (기존 프론트는 응답 구조를 추측해서 res.content 등을 바로 썼음)

export type CategoryCode =
  | 'IT_PROGRAMMING'
  | 'IT'
  | 'GAME_DEV'
  | 'CREATIVE'
  | 'ACADEMICS'
  | 'CAREER'
  | 'LIFE'

export interface Category {
  code: CategoryCode
  label: string
}

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
}

/** RFC 9457 ProblemDetail + code */
export interface ApiProblem {
  status: number
  title?: string
  detail?: string
  code?: string
  errors?: { field: string; message: string }[]
}

export interface Member {
  id: number
  email: string
  nickname: string
  interests: CategoryCode[]
  dailyGoalMinutes: number
  provider: 'LOCAL' | 'GOOGLE' | 'KAKAO'
  /** 현재 버전 약관에 동의했는지 (소셜 가입 직후나 약관 변경 시 false) */
  termsAgreed: boolean
  marketingAgreed: boolean
}

export interface TokenResponse {
  accessToken: string
  expiresIn: number
  member: Member
}

export type StudyRole = 'LEADER' | 'MEMBER'

export interface StudySummary {
  id: number
  name: string
  description: string
  category: Category
  memberCount: number
  maxMembers: number
  full: boolean
  leader: { id: number; nickname: string }
  createdAt: string
}

export interface StudyDetail extends StudySummary {
  /** 멤버 1인당 주간 목표(분). 없으면 null */
  weeklyGoalMinutes: number | null
  myRole: StudyRole | null
}

export interface StudyMember {
  memberId: number
  nickname: string
  role: StudyRole
  joinedAt: string
}

export interface StudyRequest {
  name: string
  description: string
  category: CategoryCode
  maxMembers: number
}

export interface Author {
  id: number
  nickname: string
}

export interface PostSummary {
  id: number
  studyId: number
  title: string
  preview: string
  author: Author
  createdAt: string
}

export interface FeedItem extends PostSummary {
  studyName: string
}

export interface PostDetail {
  id: number
  studyId: number
  studyName: string
  title: string
  content: string
  author: Author
  createdAt: string
  updatedAt: string
  editable: boolean
  deletable: boolean
}

export interface StudyLog {
  id: number
  studyId: number | null
  studyName: string | null
  subjectId: number | null
  startedAt: string
  endedAt: string
  focusSeconds: number
  postureWarnings: number
  postureScore: number | null
}

export type PostureIssueCode = 'SHOULDER_TILT' | 'HEAD_TILT' | 'HEAD_SIDE' | 'HEAD_DOWN' | 'FORWARD_HEAD' | 'TOO_CLOSE' | 'SLOUCH'

export interface StudyLogSummary {
  todayFocusSeconds: number
  todayPostureWarnings: number
  todaySessions: number
  todayPostureScore: number | null
  weekFocusSeconds: number
  weekPostureScore: number | null
  weekIssues: { code: PostureIssueCode; label: string; count: number }[]
  daily: { date: string; focusSeconds: number; postureWarnings: number; postureScore: number | null }[]
}

export type RankingPeriod = 'DAY' | 'WEEK' | 'MONTH'

export interface RankingItem {
  rank: number
  id: number
  name: string
  totalSeconds: number
}

export interface VideoToken {
  serverUrl: string
  roomName: string
  token: string
}

export interface GoalStatus {
  dailyGoalMinutes: number
  todayFocusSeconds: number
  todayGoalPercent: number
  currentStreak: number
  longestStreak: number
  goalAchievedDaysThisWeek: number
  /** 최근 12주(84일), 오래된 날부터. level 0~4 = 목표 대비 학습량 */
  heatmap: { date: string; focusSeconds: number; level: 0 | 1 | 2 | 3 | 4 }[]
}

export interface CoachReport {
  id: number
  /** AI: Gemini 가 생성 / RULE: 규칙 기반 (키 없음 또는 AI 응답 실패) */
  source: 'AI' | 'RULE'
  model: string | null
  createdAt: string
  headline: string
  summary: string
  strengths: string[]
  improvements: string[]
  postureTips: string[]
  nextWeekPlan: string[]
  remainingToday: number
}

// ── 과목 / 시험 ───────────────────────────────────────

export interface Subject {
  id: number
  name: string
  color: string
}

export interface SubjectFocus {
  subjectId: number | null
  name: string
  color: string
  focusSeconds: number
  sessions: number
  percent: number
}

export interface SubjectStats {
  days: number
  totalSeconds: number
  subjects: SubjectFocus[]
}

export interface Exam {
  id: number
  title: string
  examDate: string
  subjectId: number | null
  /** 시험까지 남은 날 (0 = 오늘) */
  dDay: number
}

// ── 추천 / 초대 ───────────────────────────────────────

export interface RecommendedStudy {
  study: StudySummary
  /** 예: "관심 분야 · 개발/프로그래밍", "이번 주 12시간 함께 공부" */
  reasons: string[]
}

// ── 알림 / 접속 ───────────────────────────────────────

export type NotificationType = 'STUDY_JOINED' | 'NEW_POST' | 'GOAL_ACHIEVED' | 'STREAK' | 'QUIZ_SHARED' | 'BADGE' | 'CHALLENGE' | 'WEEKLY_REPORT' | 'SYSTEM_ALERT' | 'TOGETHER' | 'SECURITY'

export interface AppNotification {
  id: number
  type: NotificationType
  title: string
  body: string | null
  link: string | null
  read: boolean
  createdAt: string
}

// ── 스터디 진행 현황 ──────────────────────────────────

export interface MemberProgress {
  memberId: number
  nickname: string
  role: StudyRole
  weekSeconds: number
  todaySeconds: number
  goalPercent: number | null
  studyingNow: boolean
  lastStudiedAt: string | null
}

export interface StudyBoard {
  weekStart: string
  weekEnd: string
  weeklyGoalMinutes: number | null
  totalWeekSeconds: number
  achievedMembers: number
  studyingNow: number
  members: MemberProgress[]
}

// ── 신고 / 운영 ───────────────────────────────────────

export type ReportTargetType = 'POST' | 'STUDY'
export type ReportReason = 'SPAM' | 'ABUSE' | 'SEXUAL' | 'ILLEGAL' | 'OTHER'
export type ReportStatus = 'OPEN' | 'HIDDEN' | 'DISMISSED'

export interface AdminDailyStat {
  date: string
  signups: number
  learners: number
  sessions: number
  focusSeconds: number
  postureScore: number | null
}

export interface AdminStats {
  members: number
  studies: number
  posts: number
  studyLogs: number
  openReports: number
  weeklyActiveMembers: number
  todayLearners: number
  avgFocusMinutesPerLearner7d: number
  daily: AdminDailyStat[]
}

export interface AdminReport {
  id: number
  targetType: ReportTargetType
  targetId: number
  targetTitle: string
  targetLink: string | null
  targetHidden: boolean
  targetDeleted: boolean
  reason: ReportReason
  reasonLabel: string
  detail: string | null
  reporterNickname: string
  openReportsOnTarget: number
  status: ReportStatus
  createdAt: string
}

// ── AI 노트북 ─────────────────────────────────────────

export type GeneratedBy = 'AI' | 'OFFLINE'

export type PlanBlockKind = 'STUDY' | 'REVIEW' | 'EXAM'

export interface PlanBlock {
  subjectId: number | null
  subject: string
  color: string | null
  minutes: number
  kind: PlanBlockKind
  task: string
  /** 오늘 블록만: 오늘 이 과목을 실제로 공부한 분 */
  doneMinutes: number | null
}

export interface PlanDay {
  date: string
  today: boolean
  plannedMinutes: number
  blocks: PlanBlock[]
}

export interface StudyPlan {
  start: string
  headline: string
  generatedBy: 'AI' | 'RULE'
  createdAt: string
  /** 만든 지 7일이 지나 새로 짤 때 */
  stale: boolean
  days: PlanDay[]
}

export interface NotebookSummary {
  id: number
  title: string
  emoji: string
  sourceCount: number
  updatedAt: string
}

export interface NotebookSource {
  id: number
  title: string
  type: 'PDF' | 'TEXT' | 'IMAGE'
  pageCount: number
  charCount: number
  extraction: 'TEXT' | 'OCR' | 'PASTE'
  createdAt: string
}

export interface AiStatus {
  available: boolean
  remainingToday: number
  dailyLimit: number
}

export interface NotebookDetail {
  id: number
  title: string
  emoji: string
  sources: NotebookSource[]
  ai: AiStatus
  createdAt: string
}

export interface Citation {
  index: number
  chunkId: number
  sourceId: number
  sourceTitle: string
  page: string
  excerpt: string
}

export interface NotebookChatMessage {
  id: number
  role: 'USER' | 'AI'
  content: string
  citations: Citation[]
  generatedBy: GeneratedBy | null
  createdAt: string
  /** TUTOR: 튜터 모드 답변 */
  mode?: 'TUTOR' | null
}

export interface ChunkView {
  chunkId: number
  sourceTitle: string
  page: string
  content: string
}

export interface StudyGuide {
  id: number
  summary: string
  keyPoints: string[]
  terms: { term: string; definition: string }[]
  questions: string[]
  /** 예전에 만든 가이드는 null (다시 만들면 생긴다) */
  mindMap: MindMapNode | null
  generatedBy: GeneratedBy
  createdAt: string
}

export interface MindMapNode {
  topic: string
  children: MindMapNode[]
}

export type QuestionType = 'MULTIPLE_CHOICE' | 'TRUE_FALSE' | 'SHORT_ANSWER'
export type Difficulty = 'EASY' | 'NORMAL' | 'HARD'

export interface QuizSummary {
  id: number
  notebookId: number
  title: string
  difficulty: Difficulty
  questionCount: number
  generatedBy: GeneratedBy
  bestScore: number | null
  lastScore: number | null
  attempts: number
  createdAt: string
}

export interface QuizQuestion {
  id: number
  seq: number
  type: QuestionType
  question: string
  choices: string[]
}

export interface QuizView {
  id: number
  notebookId: number
  title: string
  difficulty: Difficulty
  generatedBy: GeneratedBy
  questions: QuizQuestion[]
  createdAt: string
  /** 내가 만든 문제집인지 (아니면 스터디에서 공유받은 것) */
  mine: boolean
}

/** 스터디에 공유된 문제집 */
export interface SharedQuiz {
  quizId: number
  title: string
  difficulty: Difficulty
  questionCount: number
  sharedById: number
  sharedByNickname: string
  message: string | null
  sharedAt: string
  solvedMembers: number
  memberCount: number
  averagePercent: number | null
  myFirstPercent: number | null
  myBestPercent: number | null
  canUnshare: boolean
}

export interface QuizRankEntry {
  rank: number
  memberId: number
  nickname: string
  firstPercent: number
  bestPercent: number
  attempts: number
  firstAt: string
  me: boolean
}

export interface QuizQuestionStat {
  questionId: number
  seq: number
  question: string
  correctPercent: number
  solvedCount: number
}

export interface QuizLeaderboard {
  studyId: number
  studyName: string
  quizId: number
  quizTitle: string
  questionCount: number
  memberCount: number
  solved: boolean
  averagePercent: number | null
  ranking: QuizRankEntry[]
  /** 직접 풀어 본 뒤에만 채워진다 */
  questions: QuizQuestionStat[]
}

export interface QuizShareTarget {
  studyId: number
  studyName: string
  shared: boolean
}

export interface QuestionResult {
  questionId: number
  seq: number
  type: QuestionType
  question: string
  choices: string[]
  yourAnswer: string | null
  correctAnswer: string
  correct: boolean
  explanation: string | null
  source: { chunkId: number; sourceTitle: string; page: string; excerpt: string } | null
}

/** 왜 틀렸을까? (오답 원인 분석) */
export interface PracticeQuestion {
  type: QuestionType
  question: string
  choices: string[]
  answer: string
  explanation: string | null
}

export interface AnswerFeedback {
  diagnosis: string
  explanation: string | null
  tip: string | null
  practice: PracticeQuestion | null
  generatedBy: GeneratedBy
}

export type MasteryLevel = 'WEAK' | 'LEARNING' | 'MASTERED'

export interface ConceptMastery {
  concept: string
  percent: number
  level: MasteryLevel
  observations: number
  correct: number
  lastSeen: string
}

export interface NotebookMastery {
  concepts: ConceptMastery[]
  /** 약점 집중 문제집 주제 (가장 약한 3개) */
  weakest: string[]
  mastered: number
  learning: number
  weak: number
}

export interface AttemptResult {
  attemptId: number
  quizId: number
  title: string
  score: number
  total: number
  percent: number
  newFlashcards: number
  results: QuestionResult[]
  createdAt: string
}

export type ReviewGrade = 'AGAIN' | 'HARD' | 'GOOD' | 'EASY'

export interface Flashcard {
  id: number
  notebookId: number | null
  front: string
  back: string
  origin: 'AI' | 'OFFLINE' | 'WRONG' | 'MANUAL'
  intervalDays: number
  reps: number
  lapses: number
  dueAt: string
  createdAt: string
}

export interface FlashcardStats {
  dueNow: number
  reviewedToday: number
  accuracyToday: number
  totalCards: number
}

// ── 게임 요소: 레벨·배지·주간 리그·스터디 챌린지 ──

export interface GameLevel {
  level: number
  title: string
  totalXp: number
  levelStartXp: number
  nextLevelXp: number
}

export interface GameBadge {
  code: string
  emoji: string
  name: string
  description: string
  earned: boolean
  progress: number
  target: number
  earnedAt: string | null
}

export interface WeekSummary {
  start: string
  end: string
  xp: number
  focusMinutes: number
  quizzes: number
  cards: number
  studyDays: number
  globalRank: number | null
  players: number
}

export interface GameProfile {
  nickname: string
  level: GameLevel
  levelProgressPercent: number
  week: WeekSummary
  longestStreak: number
  badges: GameBadge[]
  newlyEarned: string[]
}

export interface LeagueEntry {
  rank: number
  memberId: number
  nickname: string
  xp: number
  me: boolean
}

export interface League {
  start: string
  end: string
  scope: 'GLOBAL' | 'STUDY'
  players: number
  top: LeagueEntry[]
  me: LeagueEntry | null
}

export type ChallengeMetric = 'FOCUS_MINUTES' | 'QUIZZES' | 'CARDS' | 'XP'

export interface ChallengeProgress {
  memberId: number
  nickname: string
  value: number
  percent: number
  done: boolean
  me: boolean
}

export interface StudyChallenge {
  id: number
  title: string
  metric: ChallengeMetric
  metricLabel: string
  unit: string
  target: number
  startDate: string
  endDate: string
  status: 'UPCOMING' | 'ACTIVE' | 'ENDED'
  daysLeft: number
  creatorId: number
  canDelete: boolean
  completed: number
  participants: number
  mine: ChallengeProgress | null
  members: ChallengeProgress[]
}

// ── 학습 분석 리포트 ──

export interface HourStat {
  hour: number
  focusMinutes: number
  focusRate: number | null
  postureScore: number | null
}

export interface DayStat {
  weekday: number
  label: string
  focusMinutes: number
  studyDays: number
  days: number
}

export interface LengthStat {
  label: string
  sessions: number
  focusRate: number | null
  postureScore: number | null
}

export interface SubjectTrend {
  subjectId: number | null
  name: string
  color: string | null
  minutes: number
  previousMinutes: number
  sharePercent: number
}

export interface WeekStat {
  start: string
  focusMinutes: number
  studyDays: number
  postureScore: number | null
  quizPercent: number | null
  quizzes: number
  recallPercent: number | null
  reviews: number
  current: boolean
}

export interface WeeklyReport {
  start: string
  end: string
  focusMinutes: number
  previousFocusMinutes: number
  changePercent: number | null
  studyDays: number
  goalDays: number
  sessions: number
  averageSessionMinutes: number
  dailyMinutes: number[]
  bestDay: string | null
  postureScore: number | null
  previousPostureScore: number | null
  quizPercent: number | null
  reviews: number
  topSubject: string | null
}

export interface Insight {
  tone: 'good' | 'warn' | 'info'
  emoji: string
  title: string
  detail: string
}

export interface LearningReport {
  from: string
  to: string
  totalMinutes: number
  sessions: number
  hours: HourStat[]
  weekdays: DayStat[]
  heatmap: { minutes: number[][]; max: number }
  lengths: LengthStat[]
  subjects: SubjectTrend[]
  issues: { code: string; label: string; count: number }[]
  weeks: WeekStat[]
  weekly: WeeklyReport
  insights: Insight[]
}

// ── 운영: 시스템 상태 ──

export interface SystemSample {
  at: string
  requests: number
  serverErrors: number
  clientErrors: number
  meanMs: number | null
  withinSloPercent: number | null
  heapUsedMb: number
  cpuPercent: number
  dbActive: number
  dbPending: number
  aiCalls: number
  aiFailures: number
  loginFailures: number
  rateLimited: number
}

export interface SystemSnapshot {
  current: {
    at: string
    uptimeMinutes: number
    heapUsedMb: number
    heapMaxMb: number
    cpuPercent: number
    threads: number
    gcPauses: number
    gcPauseMs: number
    dbActive: number
    dbIdle: number
    dbPending: number
    dbMax: number
    requests: number
    serverErrors: number
    withinSloPercent: number | null
    sloMs: number
  }
  samples: SystemSample[]
  endpoints: {
    method: string
    uri: string
    requests: number
    serverErrors: number
    clientErrors: number
    meanMs: number
    maxMs: number
    withinSloPercent: number | null
  }[]
  caches: { name: string; hits: number; misses: number; hitPercent: number | null }[]
  ai: Record<string, number>
  logins: Record<string, number>
}

// ── 함께 집중 (시각은 모두 epoch 밀리초) ──────────────────

export type TogetherPhaseKind = 'FOCUS' | 'BREAK' | 'DONE'

export interface TogetherSession {
  id: number
  hostId: number
  hostNickname: string
  focusMinutes: number
  breakMinutes: number
  rounds: number
  startedAt: number
  endsAt: number
  phase: TogetherPhaseKind
  round: number
  phaseEndsAt: number
}

export interface TogetherParticipant {
  memberId: number
  nickname: string
  away: boolean
  joinedAt: number
}

export interface TogetherState {
  session: TogetherSession | null
  participants: TogetherParticipant[]
  serverTime: number
}

// ── 시험 대비 ─────────────────────────────────────────

export type PrepTaskKind = 'MOCK_EXAM' | 'NEW_CONCEPTS' | 'WEAK_DRILL' | 'CARD_REVIEW' | 'FINAL_REVIEW' | 'EXAM_DAY'

export interface PrepTask {
  kind: PrepTaskKind
  title: string
  concepts: string[]
  minutes: number
  /** 모의고사 회차 (다른 할 일은 0) */
  round: number
  done: boolean
}

export interface PrepDay {
  date: string
  dDay: number
  tasks: PrepTask[]
}

export interface ExamPrep {
  exam: { id: number; title: string; examDate: string; dDay: number; notebookId: number | null; notebookTitle: string | null }
  /** 확인한 개념이 없으면 null (진단 모의고사 먼저) */
  readiness: number | null
  counts: { mastered: number; learning: number; weak: number; untested: number }
  concepts: ConceptMastery[]
  untested: string[]
  mocks: { round: number; quizId: number; createdAt: string; percent: number | null }[]
  /** 노트북을 고르기 전에는 null */
  plan: { readiness: number | null; headline: string; days: PrepDay[] } | null
}

// ── 계정 보안 ──────────────────────────────────────────

/** 비밀번호는 맞았지만 2단계 인증이 남은 로그인 */
export interface TwoFactorChallenge {
  twoFactorRequired: true
  challenge: string
  expiresIn: number
}

export type LoginResponse = TokenResponse | TwoFactorChallenge

export function isTwoFactorChallenge(r: LoginResponse): r is TwoFactorChallenge {
  return 'twoFactorRequired' in r && r.twoFactorRequired === true
}

export interface TwoFactorStatus {
  enabled: boolean
  enabledAt: string | null
  recoveryCodesLeft: number
}

export interface TwoFactorSetup {
  secret: string
  otpauthUri: string
}

export interface RecoveryCodes {
  codes: string[]
}

export interface SessionView {
  id: string
  device: string
  ip: string
  startedAt: string
  lastUsedAt: string
  current: boolean
}

// ── 운영: 제품 지표 ─────────────────────────────────────

export type ActivityFeature = 'FOCUS' | 'TOGETHER' | 'REVIEW' | 'NOTEBOOK' | 'STUDY' | 'PLAN'

export interface ProductMetrics {
  today: string
  overview: { dau: number; wau: number; mau: number; stickiness: number }
  daily: { date: string; active: number; newcomers: number }[]
  funnel: { from: string; to: string; steps: { key: string; label: string; members: number; rate: number }[] }
  /** rates[k]: 가입 k주 뒤 재방문 비율, 아직 오지 않은 주는 null. partialWeek: 진행 중인 주 (-1 이면 없음) */
  cohorts: { weekStart: string; size: number; rates: (number | null)[]; partialWeek: number }[]
  features: { feature: ActivityFeature; label: string; members: number; share: number; previousMembers: number }[]
}
