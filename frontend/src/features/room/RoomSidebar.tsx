import { useChat, useParticipantAttributes, useParticipants } from '@livekit/components-react'
import { clsx } from 'clsx'
import type { Participant } from 'livekit-client'
import { type FormEvent, type ReactNode, useEffect, useRef, useState } from 'react'
import { Button, Card, Input } from '@/components/ui'

/**
 * 화상방 사이드바: 스터디원 집중/자세 현황 + 채팅
 * 상태는 LiveKit participant attributes 로 공유한다 (영상 분석 결과가 아니라 good/bad 같은 요약값만 전송).
 */
export function RoomSidebar() {
  const [tab, setTab] = useState<'members' | 'chat'>('members')
  // 채팅 탭이 닫혀 있어도 메시지를 놓치지 않도록 사이드바에서 한 번만 구독한다
  const chat = useChat()
  const { chatMessages } = chat
  const [seen, setSeen] = useState(0)
  const unread = tab === 'chat' ? 0 : chatMessages.length - seen

  const openTab = (next: 'members' | 'chat') => {
    if (next === 'chat') setSeen(chatMessages.length)
    setTab(next)
  }

  return (
    <Card className="flex h-[70vh] flex-col p-0">
      <div className="flex border-b border-slate-100">
        <TabButton active={tab === 'members'} onClick={() => openTab('members')}>
          스터디원 현황
        </TabButton>
        <TabButton active={tab === 'chat'} onClick={() => openTab('chat')}>
          채팅{unread > 0 && <span className="ml-1 rounded-full bg-rose-500 px-1.5 text-xs text-white">{unread}</span>}
        </TabButton>
      </div>
      {tab === 'members' ? <MemberStatusList /> : <ChatPanel chat={chat} onSeen={setSeen} />}
    </Card>
  )
}

function TabButton({ active, onClick, children }: { active: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button
      onClick={onClick}
      className={clsx(
        'flex-1 border-b-2 px-3 py-3 text-sm font-semibold transition-colors',
        active ? 'border-brand-600 text-brand-700' : 'border-transparent text-slate-500 hover:text-slate-700',
      )}
    >
      {children}
    </button>
  )
}

function MemberStatusList() {
  const participants = useParticipants()
  return (
    <ul className="flex-1 divide-y divide-slate-100 overflow-y-auto">
      {participants.map((p) => (
        <MemberStatusRow key={p.identity} participant={p} />
      ))}
    </ul>
  )
}

function MemberStatusRow({ participant }: { participant: Participant }) {
  const { attributes } = useParticipantAttributes({ participant })
  const focus = attributes?.focus ?? 'idle'
  const posture = attributes?.posture ?? 'unknown'
  const minutes = Number(attributes?.elapsedMin ?? 0)
  const name = participant.name || participant.identity

  const focusLabel = focus === 'running' ? `집중 중 · ${minutes}분` : focus === 'paused' ? '잠깐 휴식' : '대기 중'
  return (
    <li className="flex items-center gap-3 px-4 py-3">
      <div className="flex size-9 items-center justify-center rounded-full bg-brand-100 text-sm font-bold text-brand-700">
        {name.slice(0, 1)}
      </div>
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium">
          {name}
          {participant.isLocal && <span className="ml-1 text-xs text-brand-600">(나)</span>}
        </p>
        <p className="text-xs text-slate-500">{focusLabel}</p>
      </div>
      {focus === 'running' && (
        <span
          title={posture === 'good' ? '바른 자세' : posture === 'bad' ? '자세 교정 필요' : '자세 확인 중'}
          className={clsx(
            'rounded-full px-2 py-0.5 text-xs font-semibold',
            posture === 'good' && 'bg-emerald-50 text-emerald-700',
            posture === 'bad' && 'bg-rose-50 text-rose-700',
            posture === 'unknown' && 'bg-slate-100 text-slate-500',
          )}
        >
          {posture === 'good' ? '자세 좋음' : posture === 'bad' ? '자세 주의' : '확인 중'}
        </span>
      )}
    </li>
  )
}

const timeFormatter = new Intl.DateTimeFormat('ko-KR', { hour: '2-digit', minute: '2-digit' })

function ChatPanel({ chat, onSeen }: { chat: ReturnType<typeof useChat>; onSeen: (count: number) => void }) {
  const { chatMessages, send, isSending } = chat
  const [text, setText] = useState('')
  const listRef = useRef<HTMLUListElement>(null)

  useEffect(() => {
    onSeen(chatMessages.length)
    listRef.current?.scrollTo({ top: listRef.current.scrollHeight })
  }, [chatMessages.length, onSeen])

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault()
    const message = text.trim()
    if (!message) return
    setText('')
    await send(message)
  }

  return (
    <>
      <ul ref={listRef} className="flex-1 space-y-3 overflow-y-auto px-4 py-3">
        {chatMessages.length === 0 && <li className="py-8 text-center text-sm text-slate-400">스터디원에게 인사해 보세요 👋</li>}
        {chatMessages.map((m) => {
          const mine = m.from?.isLocal
          return (
            <li key={m.id} className={clsx('flex flex-col', mine ? 'items-end' : 'items-start')}>
              <span className="text-[11px] text-slate-400">
                {mine ? '나' : m.from?.name || m.from?.identity || '알 수 없음'} · {timeFormatter.format(m.timestamp)}
              </span>
              <span
                className={clsx(
                  'mt-0.5 max-w-[85%] whitespace-pre-wrap break-words rounded-2xl px-3 py-1.5 text-sm',
                  mine ? 'bg-brand-600 text-white' : 'bg-slate-100 text-slate-800',
                )}
              >
                {m.message}
              </span>
            </li>
          )
        })}
      </ul>
      <form onSubmit={onSubmit} className="flex gap-2 border-t border-slate-100 p-3">
        <Input value={text} onChange={(e) => setText(e.target.value)} maxLength={500} placeholder="메시지 입력" />
        <Button type="submit" size="sm" loading={isSending} className="shrink-0">
          전송
        </Button>
      </form>
    </>
  )
}
