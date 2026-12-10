import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useCreateExam, useCreateSubject, useUpdateGoal, useUpdateProfile } from '@/api/mutations'
import { subjectsQuery } from '@/api/queries'
import type { CategoryCode } from '@/api/types'
import { CategoryChips } from '@/components/CategoryChips'
import { Button, Card, Input } from '@/components/ui'
import { RecommendedStudies } from '@/features/recommend/RecommendedStudies'
import { SUBJECT_COLORS } from '@/features/subject/subjectColors'
import { formatDuration } from '@/lib/format'
import { useAuthStore } from '@/stores/auth'

const GOALS = [30, 60, 120, 180, 240, 360]
const STEPS = ['관심 분야', '과목·시험', '스터디'] as const

/** 가입 직후 3단계 온보딩: 관심 분야·목표 → 첫 과목/시험 → 추천 스터디 */
export default function OnboardingPage() {
  const [step, setStep] = useState(0)
  const navigate = useNavigate()
  const finish = () => navigate('/', { replace: true })

  return (
    <div className="mx-auto max-w-xl pt-4">
      <ol className="flex items-center justify-center gap-2 text-xs font-semibold">
        {STEPS.map((label, i) => (
          <li key={label} className="flex items-center gap-2">
            <span
              className={clsx(
                'flex size-6 items-center justify-center rounded-full',
                i <= step ? 'bg-brand-600 text-white' : 'bg-slate-200 text-slate-500',
              )}
            >
              {i + 1}
            </span>
            <span className={i === step ? 'text-slate-900' : 'text-slate-400'}>{label}</span>
            {i < STEPS.length - 1 && <span className="w-6 border-t border-slate-200" />}
          </li>
        ))}
      </ol>

      {step === 0 && <InterestStep onNext={() => setStep(1)} />}
      {step === 1 && <SubjectStep onNext={() => setStep(2)} />}
      {step === 2 && (
        <div className="mt-6 space-y-4">
          <div className="text-center">
            <h1 className="text-2xl font-bold">함께할 스터디를 골라보세요</h1>
            <p className="mt-1 text-sm text-slate-500">관심 분야와 이번 주 활동량으로 골랐어요. 나중에 가입해도 돼요.</p>
          </div>
          <RecommendedStudies compact limit={3} />
          <Button className="w-full" size="lg" onClick={finish}>
            StudyOn 시작하기
          </Button>
        </div>
      )}

      {step < 2 && (
        <button type="button" onClick={finish} className="mt-4 block w-full text-center text-sm text-slate-400 hover:underline">
          건너뛰고 바로 시작하기
        </button>
      )}
    </div>
  )
}

function InterestStep({ onNext }: { onNext: () => void }) {
  const member = useAuthStore((s) => s.member)
  const [interests, setInterests] = useState<CategoryCode[]>(member?.interests ?? [])
  const [goal, setGoal] = useState(120)
  const profile = useUpdateProfile()
  const updateGoal = useUpdateGoal()

  const onSubmit = async () => {
    if (!member) return
    try {
      await profile.mutateAsync({ nickname: member.nickname, interests })
      await updateGoal.mutateAsync(goal)
      onNext()
    } catch (e) {
      toast.error(getErrorMessage(e))
    }
  }

  return (
    <div className="mt-6 space-y-4">
      <div className="text-center">
        <h1 className="text-2xl font-bold">어떤 공부를 하고 있나요?</h1>
        <p className="mt-1 text-sm text-slate-500">관심 분야에 맞는 스터디를 추천해드려요.</p>
      </div>
      <Card className="space-y-6">
        <CategoryChips value={interests} onChange={setInterests} />
        <div>
          <p className="text-sm font-semibold text-slate-700">하루 목표 공부 시간</p>
          <div className="mt-2 flex flex-wrap gap-2">
            {GOALS.map((m) => (
              <button
                key={m}
                type="button"
                onClick={() => setGoal(m)}
                className={clsx(
                  'rounded-full px-3 py-1.5 text-sm font-medium ring-1',
                  goal === m ? 'bg-brand-600 text-white ring-brand-600' : 'text-slate-600 ring-slate-200 hover:bg-slate-50',
                )}
              >
                {formatDuration(m * 60)}
              </button>
            ))}
          </div>
        </div>
        <Button className="w-full" size="lg" onClick={onSubmit} loading={profile.isPending || updateGoal.isPending}>
          다음
        </Button>
      </Card>
    </div>
  )
}

function SubjectStep({ onNext }: { onNext: () => void }) {
  const { data: subjects = [] } = useQuery(subjectsQuery)
  const createSubject = useCreateSubject()
  const createExam = useCreateExam()
  const [name, setName] = useState('')
  const [examTitle, setExamTitle] = useState('')
  const [examDate, setExamDate] = useState('')

  const addSubject = () => {
    const trimmed = name.trim()
    if (!trimmed) return
    createSubject.mutate(
      { name: trimmed, color: SUBJECT_COLORS[subjects.length % SUBJECT_COLORS.length] },
      { onSuccess: () => setName(''), onError: (e) => toast.error(getErrorMessage(e)) },
    )
  }

  const onSubmit = async () => {
    try {
      if (examTitle.trim() && examDate) await createExam.mutateAsync({ title: examTitle.trim(), examDate })
      onNext()
    } catch (e) {
      toast.error(getErrorMessage(e))
    }
  }

  return (
    <div className="mt-6 space-y-4">
      <div className="text-center">
        <h1 className="text-2xl font-bold">무엇을 공부하나요?</h1>
        <p className="mt-1 text-sm text-slate-500">과목을 정하면 과목별로 공부 시간을 모아드려요.</p>
      </div>
      <Card className="space-y-5">
        <div>
          <p className="text-sm font-semibold text-slate-700">과목</p>
          <div className="mt-2 flex gap-2">
            <Input
              placeholder="예: 정보처리기사, 토익 RC, 알고리즘"
              maxLength={30}
              value={name}
              onChange={(e) => setName(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && addSubject()}
              aria-label="과목 이름"
            />
            <Button variant="secondary" onClick={addSubject} loading={createSubject.isPending}>
              추가
            </Button>
          </div>
          {subjects.length > 0 && (
            <div className="mt-3 flex flex-wrap gap-2">
              {subjects.map((s) => (
                <span key={s.id} className="flex items-center gap-1.5 rounded-full bg-slate-100 px-3 py-1 text-sm">
                  <span className="size-2 rounded-full" style={{ backgroundColor: s.color }} />
                  {s.name}
                </span>
              ))}
            </div>
          )}
        </div>
        <div>
          <p className="text-sm font-semibold text-slate-700">
            준비 중인 시험 <span className="font-normal text-slate-400">(선택)</span>
          </p>
          <div className="mt-2 grid gap-2 sm:grid-cols-[1fr_auto]">
            <Input placeholder="시험 이름" maxLength={50} value={examTitle} onChange={(e) => setExamTitle(e.target.value)} aria-label="시험 이름" />
            <Input type="date" value={examDate} onChange={(e) => setExamDate(e.target.value)} aria-label="시험 날짜" />
          </div>
        </div>
        <Button className="w-full" size="lg" onClick={onSubmit} loading={createExam.isPending}>
          다음
        </Button>
      </Card>
    </div>
  )
}
