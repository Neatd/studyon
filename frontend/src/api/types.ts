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

export type PostureIssueCode = 'SHOULDER_TILT' | 'HEAD_TILT' | 'HEAD_SIDE' | 'HEAD_DOWN' | 'TOO_CLOSE' | 'SLOUCH'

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

export type NotificationType = 'STUDY_JOINED' | 'NEW_POST' | 'GOAL_ACHIEVED' | 'STREAK'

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
