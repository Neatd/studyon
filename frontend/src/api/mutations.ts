import { useMutation, useQueryClient } from '@tanstack/react-query'
import { enqueue, isRetryable, newClientId } from '@/lib/outbox'
import { useAuthStore } from '@/stores/auth'
import { api } from './client'
import { keys } from './queries'
import { isTwoFactorChallenge } from './types'
import type {
  AttemptResult,
  ChallengeMetric,
  CategoryCode,
  ChunkView,
  CoachReport,
  Difficulty,
  Exam,
  Flashcard,
  Member,
  NotebookSource,
  NotebookSummary,
  PostDetail,
  PostureIssueCode,
  QuestionType,
  QuizView,
  ReportReason,
  ReportTargetType,
  ReviewGrade,
  SharedQuiz,
  StudyChallenge,
  StudyDetail,
  StudyGuide,
  StudyLog,
  StudyPlan,
  StudyRequest,
  Subject,
  TokenResponse,
  LoginResponse,
  RecoveryCodes,
  TwoFactorSetup,
  TogetherState,
  ExamPrep,
  VideoToken,
} from './types'

// ── 인증 ──────────────────────────────────────────────

/** 비밀번호 로그인. 2단계 인증이 켜진 계정이면 토큰 대신 challenge 가 온다. */
export function useLogin() {
  const setSession = useAuthStore((s) => s.setSession)
  return useMutation({
    mutationFn: async (body: { email: string; password: string }) =>
      (await api.post<LoginResponse>('/auth/login', body)).data,
    onSuccess: (data) => {
      if (!isTwoFactorChallenge(data)) setSession(data.accessToken, data.member)
    },
  })
}

/** 로그인 2단계: 인증 앱 6자리 코드 또는 복구 코드 */
export function useTwoFactorLogin() {
  const setSession = useAuthStore((s) => s.setSession)
  return useMutation({
    mutationFn: async (body: { challenge: string; code: string }) =>
      (await api.post<TokenResponse>('/auth/2fa', body)).data,
    onSuccess: (data) => setSession(data.accessToken, data.member),
  })
}

// ── 계정 보안 ──────────────────────────────────────────

export function useTwoFactorSetup() {
  return useMutation({
    mutationFn: async () => (await api.post<TwoFactorSetup>('/me/security/2fa/setup')).data,
  })
}

export function useEnableTwoFactor() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: async (code: string) => (await api.post<RecoveryCodes>('/me/security/2fa/enable', { code })).data,
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.twoFactor }),
  })
}

export function useDisableTwoFactor() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: async (code: string) => {
      await api.post('/me/security/2fa/disable', { code })
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.twoFactor }),
  })
}

export function useRegenerateRecoveryCodes() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: async (code: string) => (await api.post<RecoveryCodes>('/me/security/2fa/recovery-codes', { code })).data,
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.twoFactor }),
  })
}

export function useRevokeSession() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: async (id: string) => {
      await api.delete(`/me/security/sessions/${encodeURIComponent(id)}`)
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.sessions }),
  })
}

export function useRevokeOtherSessions() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: async () => (await api.delete<{ revoked: number }>('/me/security/sessions')).data,
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.sessions }),
  })
}

export function useSignup() {
  return useMutation({
    mutationFn: async (body: {
      email: string
      password: string
      nickname: string
      interests: CategoryCode[]
      agreeTerms: boolean
      agreePrivacy: boolean
      ageOver14: boolean
      agreeMarketing: boolean
    }) =>
      (await api.post<Member>('/auth/signup', body)).data,
  })
}

export function useLogout() {
  const clear = useAuthStore((s) => s.clear)
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => {
      await api.post('/auth/logout')
    },
    onSettled: () => {
      clear()
      queryClient.clear()
    },
  })
}

// ── 회원 ──────────────────────────────────────────────

export function useUpdateProfile() {
  const setMember = useAuthStore((s) => s.setMember)
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { nickname: string; interests: CategoryCode[] }) =>
      (await api.patch<Member>('/members/me', body)).data,
    onSuccess: (member) => {
      setMember(member)
      queryClient.setQueryData(keys.me, member)
    },
  })
}

export function useConsent() {
  const setMember = useAuthStore((s) => s.setMember)
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { agreeTerms: boolean; agreePrivacy: boolean; ageOver14: boolean; agreeMarketing: boolean }) =>
      (await api.post<Member>('/members/me/consent', body)).data,
    onSuccess: (member) => {
      setMember(member)
      queryClient.setQueryData(keys.me, member)
    },
  })
}

export function useUpdateGoal() {
  const setMember = useAuthStore((s) => s.setMember)
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (dailyGoalMinutes: number) =>
      (await api.patch<Member>('/members/me/goal', { dailyGoalMinutes })).data,
    onSuccess: (member) => {
      setMember(member)
      queryClient.setQueryData(keys.me, member)
      return queryClient.invalidateQueries({ queryKey: keys.goalStatus })
    },
  })
}

export function useChangePassword() {
  return useMutation({
    mutationFn: async (body: { currentPassword: string; newPassword: string }) => {
      await api.patch('/members/me/password', body)
    },
  })
}

export function useWithdraw() {
  const clear = useAuthStore((s) => s.clear)
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => {
      await api.delete('/members/me')
    },
    onSuccess: () => {
      clear()
      queryClient.clear()
    },
  })
}

// ── 스터디 ────────────────────────────────────────────

export function useCreateStudy() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: StudyRequest) => (await api.post<StudyDetail>('/studies', body)).data,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.studies }),
  })
}

export function useUpdateStudy(studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: StudyRequest) => (await api.patch<StudyDetail>(`/studies/${studyId}`, body)).data,
    onSuccess: (study) => {
      queryClient.setQueryData(keys.study(studyId), study)
      return queryClient.invalidateQueries({ queryKey: keys.studies })
    },
  })
}

export function useDeleteStudy(studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => {
      await api.delete(`/studies/${studyId}`)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.studies }),
  })
}

export function useJoinByInvite() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (code: string) => (await api.post<StudyDetail>(`/invites/${code}/join`)).data,
    onSuccess: (study) => {
      queryClient.setQueryData(keys.study(study.id), study)
      return queryClient.invalidateQueries({ queryKey: keys.studies })
    },
  })
}

export function useInviteCode(studyId: number) {
  return useMutation({
    mutationFn: async (regenerate: boolean) =>
      (await api.post<{ code: string }>(`/studies/${studyId}/invite-code${regenerate ? '/regenerate' : ''}`)).data,
  })
}

export function useJoinStudy() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (studyId: number) => (await api.post<StudyDetail>(`/studies/${studyId}/members`)).data,
    onSuccess: (study) => {
      queryClient.setQueryData(keys.study(study.id), study)
      return queryClient.invalidateQueries({ queryKey: keys.studies })
    },
  })
}

export function useLeaveStudy(studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => {
      await api.delete(`/studies/${studyId}/members/me`)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.studies }),
  })
}

// ── 게시글 ────────────────────────────────────────────

export function useCreatePost(studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { title: string; content: string }) =>
      (await api.post<PostDetail>(`/studies/${studyId}/posts`, body)).data,
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: ['studies', studyId, 'posts'] }),
        queryClient.invalidateQueries({ queryKey: keys.feed }),
      ]),
  })
}

export function useUpdatePost(postId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { title: string; content: string }) =>
      (await api.patch<PostDetail>(`/posts/${postId}`, body)).data,
    onSuccess: (post) => {
      queryClient.setQueryData(keys.post(postId), post)
      return queryClient.invalidateQueries({ queryKey: ['studies', post.studyId, 'posts'] })
    },
  })
}

export function useDeletePost(postId: number, studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => {
      await api.delete(`/posts/${postId}`)
    },
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: ['studies', studyId, 'posts'] }),
        queryClient.invalidateQueries({ queryKey: keys.feed }),
      ]),
  })
}

// ── 학습 기록 / 화상방 ─────────────────────────────────

/** 저장 결과: 서버에 저장됨, 또는 연결이 없어 이 기기에 보관함 (연결되면 OfflineSync 가 올림) */
export type RecordResult = { queued: false; log: StudyLog } | { queued: true }

export function useRecordStudyLog() {
  const queryClient = useQueryClient()
  return useMutation({
    // 기본값('online')이면 오프라인일 때 요청을 멈춰 두고 기다린다 → 그 대신 바로 시도하고 실패하면 기기에 보관
    networkMode: 'always',
    mutationFn: async (body: {
      studyId?: number
      startedAt: string
      endedAt: string
      focusSeconds: number
      postureWarnings: number
      postureScore?: number
      postureIssues?: Partial<Record<PostureIssueCode, number>>
      subjectId?: number
    }): Promise<RecordResult> => {
      const withId = { ...body, clientId: newClientId() }
      try {
        return { queued: false, log: (await api.post<StudyLog>('/study-logs', withId)).data }
      } catch (e) {
        const member = useAuthStore.getState().member
        // 연결 끊김·서버 오류면 이 기기에 보관 (잘못된 기록 같은 4xx 는 그대로 실패)
        if (member && isRetryable(e) && enqueue(member.id, withId)) return { queued: true }
        throw e
      }
    },
    onSuccess: (result) =>
      result.queued
        ? undefined
        : Promise.all([
            queryClient.invalidateQueries({ queryKey: ['study-logs'] }),
            queryClient.invalidateQueries({ queryKey: ['subjects', 'stats'] }),
            queryClient.invalidateQueries({ queryKey: ['rankings'] }),
          ]),
  })
}

export function useGenerateCoachReport() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => (await api.post<CoachReport>('/coach/reports')).data,
    onSuccess: (report) => queryClient.setQueryData(keys.coachLatest, report),
  })
}

export function useVideoToken() {
  return useMutation({
    mutationFn: async (studyId: number) => (await api.post<VideoToken>(`/studies/${studyId}/video-token`)).data,
  })
}

// ── 과목 / 시험 ───────────────────────────────────────

export function useCreateSubject() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { name: string; color: string }) => (await api.post<Subject>('/subjects', body)).data,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.subjects }),
  })
}

export function useDeleteSubject() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (id: number) => {
      await api.delete(`/subjects/${id}`)
    },
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.subjects }),
        queryClient.invalidateQueries({ queryKey: keys.exams }),
      ]),
  })
}

export function useCreateExam() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { title: string; examDate: string; subjectId?: number }) =>
      (await api.post<Exam>('/exams', body)).data,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.exams }),
  })
}

export function useDeleteExam() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (id: number) => {
      await api.delete(`/exams/${id}`)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.exams }),
  })
}

// ── 알림 ───────────────────────────────────────────────

export function useReadNotification() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (id: number | 'all') => {
      await api.post(id === 'all' ? '/notifications/read-all' : `/notifications/${id}/read`)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.notifications }),
  })
}

export function useWeeklyGoal(studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (minutes: number | null) => {
      await api.put(`/studies/${studyId}/weekly-goal`, { minutes })
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.study(studyId) }),
  })
}

// ── 신고 / 운영 ───────────────────────────────────────

export function useReport() {
  return useMutation({
    mutationFn: async (body: { targetType: ReportTargetType; targetId: number; reason: ReportReason; detail?: string }) => {
      await api.post('/reports', body)
    },
  })
}

export function useResolveReport() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, action }: { id: number; action: 'HIDE' | 'DISMISS' }) =>
      (await api.post<{ resolved: number }>(`/admin/reports/${id}/resolve`, { action })).data,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin'] }),
  })
}

// ── AI 노트북 ─────────────────────────────────────────

export function useCreateNotebook() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { title: string; emoji: string }) => (await api.post<NotebookSummary>('/notebooks', body)).data,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.notebooks }),
  })
}

export function useDeleteNotebook() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (id: number) => {
      await api.delete(`/notebooks/${id}`)
    },
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.notebooks }),
        queryClient.invalidateQueries({ queryKey: ['flashcards'] }),
      ]),
  })
}

export function useUploadPdf(notebookId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (file: File) => {
      const form = new FormData()
      form.append('file', file)
      return (await api.post<NotebookSource>(`/notebooks/${notebookId}/sources/pdf`, form, { timeout: 120_000 })).data
    },
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.notebook(notebookId) }),
        queryClient.invalidateQueries({ queryKey: keys.notebooks }),
      ]),
  })
}

/** 필기·교재 사진 → 브라우저에서 줄인 뒤 올리면 AI 가 글자를 읽어 자료로 저장 */
export function useUploadImages(notebookId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (photos: Blob[]) => {
      const form = new FormData()
      photos.forEach((p, i) => form.append('files', p, `photo-${i + 1}.jpg`))
      return (await api.post<NotebookSource>(`/notebooks/${notebookId}/sources/images`, form, { timeout: 120_000 })).data
    },
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.notebook(notebookId) }),
        queryClient.invalidateQueries({ queryKey: keys.notebooks }),
      ]),
  })
}

export function useAddText(notebookId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { title: string; text: string }) =>
      (await api.post<NotebookSource>(`/notebooks/${notebookId}/sources/text`, body)).data,
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.notebook(notebookId) }),
        queryClient.invalidateQueries({ queryKey: keys.notebooks }),
      ]),
  })
}

export function useDeleteSource(notebookId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (sourceId: number) => {
      await api.delete(`/notebooks/${notebookId}/sources/${sourceId}`)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.notebook(notebookId) }),
  })
}

/** 질문: 보내는 즉시 내 메시지를 목록에 붙이고(낙관적 업데이트), 답이 오면 서버 기록으로 맞춘다 */
export function useChunk(notebookId: number) {
  return useMutation({
    mutationFn: async (chunkId: number) => (await api.get<ChunkView>(`/notebooks/${notebookId}/chunks/${chunkId}`)).data,
  })
}

export function useGenerateGuide(notebookId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => (await api.post<StudyGuide>(`/notebooks/${notebookId}/guide`, null, { timeout: 120_000 })).data,
    onSuccess: (guide) => {
      queryClient.setQueryData(keys.notebookGuide(notebookId), guide)
      return queryClient.invalidateQueries({ queryKey: keys.notebook(notebookId) })
    },
  })
}

export function useGenerateQuiz(notebookId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { count: number; difficulty: Difficulty; types: QuestionType[]; focus?: string }) =>
      (await api.post<QuizView>(`/notebooks/${notebookId}/quizzes`, body, { timeout: 120_000 })).data,
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.notebookQuizzes(notebookId) }),
        queryClient.invalidateQueries({ queryKey: keys.notebook(notebookId) }),
      ]),
  })
}

export function useSubmitQuiz(quizId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (answers: Record<number, string>) =>
      (await api.post<AttemptResult>(`/quizzes/${quizId}/attempts`, { answers })).data,
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: ['flashcards'] }),
        queryClient.invalidateQueries({ queryKey: ['notebooks'] }),
        // 함께 푸는 문제집 순위·정답률
        queryClient.invalidateQueries({ predicate: (q) => q.queryKey[0] === 'studies' && q.queryKey[2] === 'quizzes' }),
      ]),
  })
}

export function useGeneratePlan() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => (await api.post<StudyPlan>('/planner')).data,
    onSuccess: (plan) => queryClient.setQueryData(keys.planner, plan),
  })
}

export function useShareQuiz(quizId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async ({ studyId, message }: { studyId: number; message?: string }) =>
      (await api.post<SharedQuiz>(`/studies/${studyId}/quizzes`, { quizId, message })).data,
    onSuccess: (_, { studyId }) =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.quizShares(quizId) }),
        queryClient.invalidateQueries({ queryKey: keys.studyQuizzes(studyId) }),
      ]),
  })
}

export function useUnshareQuiz() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async ({ studyId, quizId }: { studyId: number; quizId: number }) => {
      await api.delete(`/studies/${studyId}/quizzes/${quizId}`)
    },
    onSuccess: (_, { studyId, quizId }) =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.quizShares(quizId) }),
        queryClient.invalidateQueries({ queryKey: keys.studyQuizzes(studyId) }),
      ]),
  })
}

export function useGenerateCards(notebookId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { count: number; focus?: string }) =>
      (await api.post<Flashcard[]>(`/notebooks/${notebookId}/flashcards`, body, { timeout: 120_000 })).data,
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.notebookCards(notebookId) }),
        queryClient.invalidateQueries({ queryKey: ['flashcards'] }),
        queryClient.invalidateQueries({ queryKey: keys.notebook(notebookId) }),
      ]),
  })
}

export function useReviewCard() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, grade }: { id: number; grade: ReviewGrade }) =>
      (await api.post<Flashcard>(`/flashcards/${id}/review`, { grade })).data,
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.cardStats }),
        // 오답 카드 복습은 개념 숙련도에도 반영된다
        queryClient.invalidateQueries({ predicate: (q) => q.queryKey[0] === 'notebooks' && q.queryKey[2] === 'mastery' }),
      ]),
  })
}

export function useCreateChallenge(studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { title: string; metric: ChallengeMetric; target: number; days: number }) =>
      (await api.post<StudyChallenge>(`/studies/${studyId}/challenges`, body)).data,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.challenges(studyId) }),
  })
}

export function useDeleteChallenge(studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (challengeId: number) => {
      await api.delete(`/studies/${studyId}/challenges/${challengeId}`)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.challenges(studyId) }),
  })
}

// ── 함께 집중 ─────────────────────────────────────────

/** 시작·멈춤은 응답으로 받은 새 상태를 바로 화면에 반영한다 (SSE 로도 곧 같은 상태가 온다) */
export function useStartTogether(studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { focusMinutes: number; breakMinutes: number; rounds: number }) =>
      (await api.post<TogetherState>(`/studies/${studyId}/together`, body)).data,
    onSuccess: (state) => queryClient.setQueryData(keys.together(studyId), state),
  })
}

export function useStopTogether(studyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => (await api.delete<TogetherState>(`/studies/${studyId}/together`)).data,
    onSuccess: (state) => queryClient.setQueryData(keys.together(studyId), state),
  })
}

export function useTogetherAway(studyId: number) {
  return useMutation({
    mutationFn: async (away: boolean) => {
      await api.put(`/studies/${studyId}/together/away`, { away })
    },
  })
}

// ── 시험 대비 ─────────────────────────────────────────

export function useLinkExamNotebook(examId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (notebookId: number) => (await api.put<ExamPrep>(`/exams/${examId}/notebook`, { notebookId })).data,
    onSuccess: (prep) => queryClient.setQueryData(keys.examPrep(examId), prep),
  })
}

/** 모의고사 15문제 만들기 (AI 로 만들면 최대 1분 정도) */
export function useStartMock(examId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () =>
      (await api.post<{ quizId: number; round: number }>(`/exams/${examId}/mocks`, undefined, { timeout: 120_000 })).data,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.examPrep(examId) }),
  })
}
