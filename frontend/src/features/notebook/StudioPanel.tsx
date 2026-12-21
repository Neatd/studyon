import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useGenerateCards, useGenerateGuide, useGenerateQuiz } from '@/api/mutations'
import { dueCardsQuery, notebookCardsQuery, notebookGuideQuery, notebookQuizzesQuery } from '@/api/queries'
import type { Difficulty, NotebookDetail, QuestionType } from '@/api/types'
import { Button, Card, Input, LinkButton } from '@/components/ui'
import { formatDate } from '@/lib/format'
import { ShareQuizPanel } from '@/features/studyquiz/ShareQuizPanel'
import { AudioSummary } from './AudioSummary'
import { GeneratedBadge } from './GeneratedBadge'
import { MasteryTab } from './MasteryTab'
import { MindMapView } from './MindMapView'

type Tab = 'guide' | 'quiz' | 'cards' | 'mastery'

/** 스튜디오: 자료로 학습 가이드 · 문제집 · 암기 카드 만들기 */
export function StudioPanel({ notebook, onAsk }: { notebook: NotebookDetail; onAsk: (q: string) => void }) {
  const [tab, setTab] = useState<Tab>('guide')
  const disabled = notebook.sources.length === 0
  return (
    <Card className="space-y-4 p-4">
      <div className="flex gap-1 rounded-xl bg-slate-100 p-1">
        {(
          [
            ['guide', '📑 가이드'],
            ['quiz', '📝 문제집'],
            ['cards', '🃏 카드'],
            ['mastery', '🎯 숙련도'],
          ] as const
        ).map(([key, label]) => (
          <button
            key={key}
            type="button"
            onClick={() => setTab(key)}
            className={clsx('flex-1 rounded-lg py-1.5 text-xs font-semibold', tab === key ? 'bg-white shadow-sm' : 'text-slate-500')}
          >
            {label}
          </button>
        ))}
      </div>
      {disabled ? (
        <p className="py-8 text-center text-sm text-slate-400">자료를 올리면 만들 수 있어요.</p>
      ) : tab === 'guide' ? (
        <GuideTab notebookId={notebook.id} title={notebook.title} onAsk={onAsk} />
      ) : tab === 'quiz' ? (
        <QuizTab notebookId={notebook.id} />
      ) : tab === 'mastery' ? (
        <MasteryTab notebookId={notebook.id} />
      ) : (
        <CardsTab notebookId={notebook.id} />
      )}
    </Card>
  )
}

function GuideTab({ notebookId, title, onAsk }: { notebookId: number; title: string; onAsk: (q: string) => void }) {
  const { data: guide, isPending } = useQuery(notebookGuideQuery(notebookId))
  const [mindMapOpen, setMindMapOpen] = useState(false)
  const generate = useGenerateGuide(notebookId)
  const run = () => generate.mutate(undefined, { onError: (e) => toast.error(getErrorMessage(e)) })

  if (isPending) return null
  if (!guide) {
    return (
      <div className="space-y-3 py-4 text-center">
        <p className="text-sm text-slate-500">자료 전체를 요약하고 핵심·용어·생각해 볼 질문과 마인드맵을 만들어요.</p>
        <Button onClick={run} loading={generate.isPending}>
          학습 가이드 만들기
        </Button>
      </div>
    )
  }
  return (
    <div className="space-y-4 text-sm">
      <div className="flex items-center justify-between">
        <GeneratedBadge by={guide.generatedBy} />
        <Button size="sm" variant="ghost" onClick={run} loading={generate.isPending}>
          다시 만들기
        </Button>
      </div>
      <AudioSummary guide={guide} title={title} />
      {guide.mindMap ? (
        <button
          type="button"
          onClick={() => setMindMapOpen(true)}
          className="flex w-full items-center gap-3 rounded-lg border border-brand-200 px-3 py-2.5 text-left hover:bg-brand-50"
        >
          <span className="text-xl">🧠</span>
          <span className="min-w-0 flex-1">
            <span className="block font-semibold">마인드맵 보기</span>
            <span className="block truncate text-xs text-slate-500">
              {guide.mindMap.topic} · {guide.mindMap.children.map((c) => c.topic).join(' · ')}
            </span>
          </span>
        </button>
      ) : (
        <p className="rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-500">가이드를 다시 만들면 마인드맵이 함께 생겨요.</p>
      )}
      {mindMapOpen && guide.mindMap && (
        <MindMapView
          root={guide.mindMap}
          onClose={() => setMindMapOpen(false)}
          onAsk={(q) => {
            setMindMapOpen(false)
            onAsk(q)
          }}
        />
      )}
      <section>
        <h3 className="font-bold">요약</h3>
        <p className="mt-1 leading-relaxed text-slate-600">{guide.summary}</p>
      </section>
      <section>
        <h3 className="font-bold">핵심 정리</h3>
        <ul className="mt-1 list-disc space-y-1 pl-5 text-slate-600">
          {guide.keyPoints.map((p) => (
            <li key={p}>{p}</li>
          ))}
        </ul>
      </section>
      {guide.terms.length > 0 && (
        <section>
          <h3 className="font-bold">용어</h3>
          <dl className="mt-1 space-y-1.5">
            {guide.terms.map((t) => (
              <div key={t.term} className="rounded-lg bg-slate-50 px-3 py-2">
                <dt className="font-semibold">{t.term}</dt>
                <dd className="text-slate-600">{t.definition}</dd>
              </div>
            ))}
          </dl>
        </section>
      )}
      {guide.questions.length > 0 && (
        <section>
          <h3 className="font-bold">생각해 볼 질문</h3>
          <div className="mt-1 space-y-1.5">
            {guide.questions.map((q) => (
              <button
                key={q}
                type="button"
                onClick={() => onAsk(q)}
                className="block w-full rounded-lg border border-slate-200 px-3 py-2 text-left hover:border-brand-300 hover:bg-brand-50"
              >
                {q} <span className="text-xs text-brand-600">→ 물어보기</span>
              </button>
            ))}
          </div>
        </section>
      )}
    </div>
  )
}

const TYPE_LABELS: [QuestionType, string][] = [
  ['MULTIPLE_CHOICE', '객관식'],
  ['TRUE_FALSE', 'OX'],
  ['SHORT_ANSWER', '단답형'],
]
const DIFFICULTIES: [Difficulty, string][] = [
  ['EASY', '쉬움'],
  ['NORMAL', '보통'],
  ['HARD', '어려움'],
]

function QuizTab({ notebookId }: { notebookId: number }) {
  const { data: quizzes = [] } = useQuery(notebookQuizzesQuery(notebookId))
  // 스터디 공유 패널을 펼친 문제집
  const [sharing, setSharing] = useState<number | null>(null)
  const generate = useGenerateQuiz(notebookId)
  const navigate = useNavigate()
  const [count, setCount] = useState(10)
  const [difficulty, setDifficulty] = useState<Difficulty>('NORMAL')
  const [types, setTypes] = useState<QuestionType[]>(['MULTIPLE_CHOICE', 'TRUE_FALSE'])
  const [focus, setFocus] = useState('')

  const toggle = (t: QuestionType) => setTypes((cur) => (cur.includes(t) ? cur.filter((x) => x !== t) : [...cur, t]))
  const run = () =>
    generate.mutate(
      { count, difficulty, types, focus: focus.trim() || undefined },
      {
        onSuccess: (quiz) => {
          if (quiz.generatedBy === 'OFFLINE') toast.info('AI 를 쓸 수 없어 자료 문장으로 빈칸 문제를 만들었어요.')
          navigate(`/quizzes/${quiz.id}`)
        },
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )

  return (
    <div className="space-y-4 text-sm">
      <div className="space-y-3 rounded-xl bg-slate-50 p-3">
        <label className="block">
          <span className="text-xs font-semibold text-slate-600">문제 수 {count}개</span>
          <input type="range" min={3} max={20} value={count} onChange={(e) => setCount(Number(e.target.value))} className="w-full" aria-label="문제 수" />
        </label>
        <div>
          <p className="text-xs font-semibold text-slate-600">난이도</p>
          <div className="mt-1 flex gap-1">
            {DIFFICULTIES.map(([d, label]) => (
              <button
                key={d}
                type="button"
                onClick={() => setDifficulty(d)}
                className={clsx('flex-1 rounded-lg py-1 text-xs', difficulty === d ? 'bg-slate-900 text-white' : 'bg-white ring-1 ring-slate-200')}
              >
                {label}
              </button>
            ))}
          </div>
        </div>
        <div>
          <p className="text-xs font-semibold text-slate-600">유형</p>
          <div className="mt-1 flex gap-3">
            {TYPE_LABELS.map(([t, label]) => (
              <label key={t} className="flex items-center gap-1 text-xs">
                <input type="checkbox" checked={types.includes(t)} onChange={() => toggle(t)} />
                {label}
              </label>
            ))}
          </div>
        </div>
        <Input placeholder="집중할 주제 (선택): 예) 교착상태" value={focus} maxLength={100} onChange={(e) => setFocus(e.target.value)} aria-label="집중할 주제" />
        <Button className="w-full" onClick={run} loading={generate.isPending} disabled={types.length === 0}>
          {generate.isPending ? '문제를 만드는 중… (최대 1분)' : '문제집 만들기'}
        </Button>
      </div>

      <ul className="space-y-1.5">
        {quizzes.map((q) => (
          <li key={q.id}>
            <div className="flex items-center">
              <Link to={`/quizzes/${q.id}`} className="flex min-w-0 flex-1 items-center gap-2 rounded-lg px-2 py-2 hover:bg-slate-50">
                <span className="min-w-0 flex-1">
                  <span className="block truncate font-medium">{q.title}</span>
                  <span className="text-[11px] text-slate-400">
                    {q.questionCount}문제 · {formatDate(q.createdAt)} {q.attempts > 0 && `· ${q.attempts}회 풀이`}
                  </span>
                </span>
                {q.bestScore !== null && (
                  <span className={clsx('text-sm font-bold', q.bestScore >= 80 ? 'text-emerald-600' : 'text-slate-500')}>{q.bestScore}점</span>
                )}
              </Link>
              <button
                type="button"
                className={clsx(
                  'shrink-0 rounded-md px-2 py-1 text-[11px] font-semibold transition',
                  sharing === q.id ? 'bg-brand-100 text-brand-700' : 'text-slate-400 hover:bg-slate-100 hover:text-brand-700',
                )}
                onClick={() => setSharing((cur) => (cur === q.id ? null : q.id))}
                aria-expanded={sharing === q.id}
              >
                👥 공유
              </button>
            </div>
            {sharing === q.id && <ShareQuizPanel quizId={q.id} />}
          </li>
        ))}
      </ul>
    </div>
  )
}

function CardsTab({ notebookId }: { notebookId: number }) {
  const { data: cards = [] } = useQuery(notebookCardsQuery(notebookId))
  const { data: due = [] } = useQuery(dueCardsQuery(notebookId))
  const generate = useGenerateCards(notebookId)
  const [count, setCount] = useState(15)
  const wrong = cards.filter((c) => c.origin === 'WRONG').length

  return (
    <div className="space-y-4 text-sm">
      <div className="grid grid-cols-3 gap-2 text-center">
        <Stat label="전체" value={cards.length} />
        <Stat label="오답 카드" value={wrong} />
        <Stat label="지금 복습" value={due.length} highlight />
      </div>
      {due.length > 0 && (
        <LinkButton to={`/review?notebook=${notebookId}`} className="w-full">
          🔁 {due.length}장 복습하기
        </LinkButton>
      )}
      <div className="space-y-2 rounded-xl bg-slate-50 p-3">
        <label className="block">
          <span className="text-xs font-semibold text-slate-600">새 카드 {count}장</span>
          <input type="range" min={5} max={30} value={count} onChange={(e) => setCount(Number(e.target.value))} className="w-full" aria-label="카드 수" />
        </label>
        <Button
          className="w-full"
          variant="secondary"
          loading={generate.isPending}
          onClick={() =>
            generate.mutate(
              { count },
              {
                onSuccess: (made) => toast.success(made.length ? `카드 ${made.length}장을 만들었어요.` : '새로 만들 카드가 없어요 (이미 있는 카드와 겹쳐요).'),
                onError: (e) => toast.error(getErrorMessage(e)),
              },
            )
          }
        >
          자료로 카드 만들기
        </Button>
      </div>
      <p className="text-xs text-slate-400">문제집에서 틀린 문제는 자동으로 오답 카드가 돼요. 기억한 정도에 따라 1일 → 6일 → 2주… 간격으로 다시 보여줘요.</p>
    </div>
  )
}

function Stat({ label, value, highlight }: { label: string; value: number; highlight?: boolean }) {
  return (
    <div className={clsx('rounded-xl py-2', highlight && value > 0 ? 'bg-brand-50 text-brand-700' : 'bg-slate-50')}>
      <p className="text-lg font-bold">{value}</p>
      <p className="text-[11px] text-slate-500">{label}</p>
    </div>
  )
}
