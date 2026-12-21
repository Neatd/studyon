import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useEffect, useRef, useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useChunk } from '@/api/mutations'
import { notebookMessagesQuery } from '@/api/queries'
import type { ChunkView, Citation, NotebookDetail } from '@/api/types'
import { Button, Card } from '@/components/ui'
import { CitedText } from './CitedText'
import { GeneratedBadge } from './GeneratedBadge'
import { SourceViewer } from './SourceViewer'
import type { AskStream } from './useAskStream'
import { useDictation, useSpeaker } from './voice'

const STARTERS = ['이 자료의 핵심을 5줄로 정리해줘', '시험에 나올 만한 개념은 뭐야?', '헷갈리기 쉬운 개념끼리 비교해줘']

/** 자료에 질문하기 (출처 번호를 누르면 원문 조각을 보여준다) */
const TUTOR_KEY = 'studyon.notebook.tutor'

export function ChatPanel({ notebook, ask }: { notebook: NotebookDetail; ask: AskStream }) {
  const { data: messages = [] } = useQuery(notebookMessagesQuery(notebook.id))
  const chunk = useChunk(notebook.id)
  const [question, setQuestion] = useState('')
  const dictation = useDictation(setQuestion)
  const speaker = useSpeaker()
  useEffect(() => {
    if (dictation.error) toast.error(dictation.error)
  }, [dictation.error])
  const [viewing, setViewing] = useState<ChunkView | null>(null)
  const bottomRef = useRef<HTMLDivElement>(null)
  const empty = notebook.sources.length === 0

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
  }, [messages.length, ask.isPending, ask.streamText])

  // 튜터 모드: 답 대신 질문으로 스스로 떠올리게 (브라우저에 기억)
  const [tutor, setTutor] = useState(() => {
    try {
      return localStorage.getItem(TUTOR_KEY) === '1'
    } catch {
      return false
    }
  })
  const toggleTutor = () =>
    setTutor((on) => {
      try {
        localStorage.setItem(TUTOR_KEY, on ? '0' : '1')
      } catch {
        // 저장할 수 없으면 이번 화면에서만
      }
      return !on
    })

  const send = (q: string) => {
    dictation.stop()
    const text = q.trim()
    if (!text || ask.isPending) return
    setQuestion('')
    void ask.ask(text, tutor)
  }

  const onCite = (c: Citation) =>
    chunk.mutate(c.chunkId, { onSuccess: setViewing, onError: (e) => toast.error(getErrorMessage(e)) })

  return (
    <Card className="flex h-[70vh] min-h-[480px] flex-col p-0">
      <div className="flex-1 space-y-4 overflow-y-auto p-5">
        {messages.length === 0 && (
          <div className="py-10 text-center">
            <p className="text-3xl">💬</p>
            <p className="mt-2 font-semibold">{empty ? '먼저 왼쪽에 자료를 올려주세요' : '자료에 무엇이든 물어보세요'}</p>
            <p className="mt-1 text-xs text-slate-400">답에는 근거가 된 자료와 쪽 번호가 붙어요. 번호를 누르면 원문을 볼 수 있어요.</p>
            {!empty && (
              <div className="mt-4 flex flex-wrap justify-center gap-2">
                {STARTERS.map((s) => (
                  <button key={s} type="button" onClick={() => send(s)} className="rounded-full bg-slate-100 px-3 py-1.5 text-xs hover:bg-slate-200">
                    {s}
                  </button>
                ))}
              </div>
            )}
          </div>
        )}
        {messages.map((m) =>
          m.role === 'USER' ? (
            <div key={m.id} className="flex justify-end">
              <p className="max-w-[85%] rounded-2xl rounded-br-sm bg-brand-600 px-4 py-2 text-sm whitespace-pre-wrap text-white">{m.content}</p>
            </div>
          ) : (
            <div key={m.id} className="max-w-[95%] space-y-2">
              <div className={clsx('rounded-2xl rounded-bl-sm px-4 py-3', m.mode === 'TUTOR' ? 'bg-violet-50 ring-1 ring-violet-100' : 'bg-slate-50')}>
                <CitedText text={m.content} citations={m.citations} onCite={onCite} />
              </div>
              <div className="flex flex-wrap items-center gap-1.5 pl-1">
                {m.mode === 'TUTOR' && <span className="rounded-full bg-violet-100 px-2 py-0.5 text-[11px] font-semibold text-violet-700">🎓 튜터</span>}
                <GeneratedBadge by={m.generatedBy} />
                {speaker.supported && (
                  <button
                    type="button"
                    onClick={() => (speaker.speakingId === m.id ? speaker.stop() : speaker.speak(m.id, m.content))}
                    aria-label={speaker.speakingId === m.id ? '읽기 멈추기' : '답변 읽어 주기'}
                    className="rounded-full px-2 py-0.5 text-[11px] text-slate-500 hover:bg-slate-100"
                  >
                    {speaker.speakingId === m.id ? '⏹ 멈추기' : '🔊 읽어 주기'}
                  </button>
                )}
                {m.citations.map((c) => (
                  <button
                    key={c.index}
                    type="button"
                    onClick={() => onCite(c)}
                    className="rounded-full border border-slate-200 px-2 py-0.5 text-[11px] text-slate-500 hover:border-brand-300 hover:text-brand-700"
                  >
                    [{c.index}] {c.sourceTitle} {c.page}
                  </button>
                ))}
              </div>
            </div>
          ),
        )}
        {ask.isPending &&
          (ask.streamText ? (
            <div className="max-w-[95%] rounded-2xl rounded-bl-sm bg-slate-50 px-4 py-3 text-sm leading-relaxed whitespace-pre-wrap" aria-live="polite">
              {ask.streamText}
              <span className="ml-0.5 inline-block h-4 w-1.5 animate-pulse rounded-sm bg-brand-500 align-text-bottom" aria-hidden />
            </div>
          ) : (
            <p className="animate-pulse text-sm text-slate-400">자료를 찾아 답을 만드는 중…</p>
          ))}
        <div ref={bottomRef} />
      </div>
      <div className="flex items-center justify-between gap-2 border-t border-slate-100 px-3 pt-2 text-xs">
        <button
          type="button"
          role="switch"
          aria-checked={tutor}
          onClick={toggleTutor}
          className={clsx(
            'flex items-center gap-1.5 rounded-full px-2.5 py-1 font-semibold transition',
            tutor ? 'bg-violet-100 text-violet-700' : 'text-slate-500 hover:bg-slate-100',
          )}
        >
          <span className={clsx('inline-block h-3.5 w-6 rounded-full p-0.5 transition', tutor ? 'bg-violet-500' : 'bg-slate-300')}>
            <span className={clsx('block h-2.5 w-2.5 rounded-full bg-white transition', tutor && 'translate-x-2.5')} />
          </span>
          🎓 튜터 모드
        </button>
        <span className="text-slate-400">{tutor ? '답 대신 질문으로 스스로 떠올리게 도와드려요' : '자료를 근거로 바로 답해요'}</span>
      </div>
      <form
        className="flex items-end gap-2 p-3"
        onSubmit={(e) => {
          e.preventDefault()
          send(question)
        }}
      >
        <textarea
          rows={1}
          className="max-h-32 min-h-11 w-full resize-none rounded-xl border border-slate-200 bg-white px-3.5 py-2.5 text-sm outline-none focus:border-brand-500 focus:ring-2 focus:ring-brand-500/20 disabled:bg-slate-50"
          placeholder={
            empty
              ? '자료를 올리면 질문할 수 있어요'
              : dictation.listening
                ? '듣고 있어요… 말을 멈추면 끝나요'
                : tutor
                  ? '개념을 묻거나 튜터의 질문에 답해 보세요'
                  : '질문을 입력하거나 🎤 로 말해 보세요'
          }
          value={question}
          disabled={empty}
          maxLength={1000}
          onChange={(e) => setQuestion(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
              e.preventDefault()
              send(question)
            }
          }}
          aria-label="질문"
        />
        {dictation.supported && !ask.isPending && (
          <button
            type="button"
            disabled={empty}
            onClick={() => (dictation.listening ? dictation.stop() : dictation.start(question))}
            aria-label={dictation.listening ? '받아쓰기 멈추기' : '음성으로 말하기'}
            aria-pressed={dictation.listening}
            className={clsx(
              'flex size-11 shrink-0 items-center justify-center rounded-xl border text-lg transition disabled:opacity-40',
              dictation.listening ? 'animate-pulse border-rose-300 bg-rose-50' : 'border-slate-200 bg-white hover:bg-slate-50',
            )}
          >
            {dictation.listening ? '⏺' : '🎤'}
          </button>
        )}
        {ask.isPending ? (
          <Button type="button" variant="secondary" className="shrink-0" onClick={ask.stop}>
            ■ 멈추기
          </Button>
        ) : (
          <Button type="submit" className="shrink-0" disabled={empty || !question.trim()}>
            보내기
          </Button>
        )}
      </form>
      <SourceViewer chunk={viewing} onClose={() => setViewing(null)} />
    </Card>
  )
}
