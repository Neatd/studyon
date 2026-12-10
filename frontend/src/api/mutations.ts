import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useAuthStore } from '@/stores/auth'
import { api } from './client'
import { keys } from './queries'
import type {
  CategoryCode,
  CoachReport,
  Exam,
  Member,
  PostDetail,
  PostureIssueCode,
  ReportReason,
  ReportTargetType,
  StudyDetail,
  StudyLog,
  StudyRequest,
  Subject,
  TokenResponse,
  VideoToken,
} from './types'

// ── 인증 ──────────────────────────────────────────────

export function useLogin() {
  const setSession = useAuthStore((s) => s.setSession)
  return useMutation({
    mutationFn: async (body: { email: string; password: string }) =>
      (await api.post<TokenResponse>('/auth/login', body)).data,
    onSuccess: (data) => setSession(data.accessToken, data.member),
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

export function useRecordStudyLog() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: {
      studyId?: number
      startedAt: string
      endedAt: string
      focusSeconds: number
      postureWarnings: number
      postureScore?: number
      postureIssues?: Partial<Record<PostureIssueCode, number>>
      subjectId?: number
    }) => (await api.post<StudyLog>('/study-logs', body)).data,
    onSuccess: () =>
      Promise.all([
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
