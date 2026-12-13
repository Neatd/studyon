import { useEffect, useRef, useState } from 'react'
import type { StudyGuide } from '@/api/types'
import { Button } from '@/components/ui'
import { buildAudioScript } from './audioScript'

const RATES = [0.8, 1, 1.25, 1.5] as const

/**
 * 오디오 요약: 학습 가이드를 브라우저 음성 합성(Web Speech API)으로 읽어 준다.
 * 서버·AI 비용 없이 기기 안에서 읽고, 이동 중에 귀로 복습할 수 있게.
 */
export function AudioSummary({ guide, title }: { guide: StudyGuide; title: string }) {
  const supported = typeof window !== 'undefined' && 'speechSynthesis' in window
  const [state, setState] = useState<'idle' | 'playing' | 'paused'>('idle')
  const [index, setIndex] = useState(0)
  const [rate, setRate] = useState<(typeof RATES)[number]>(1)
  const [total, setTotal] = useState(0)
  const scriptRef = useRef<string[]>([])
  const runRef = useRef(0) // 정지·다시 재생 시 이전 재생의 콜백을 무시

  // 화면을 떠나면 읽기 중지
  useEffect(() => () => window.speechSynthesis?.cancel(), [])

  if (!supported) return null

  const speakFrom = (start: number, run: number) => {
    const lines = scriptRef.current
    if (start >= lines.length) {
      setState('idle')
      setIndex(0)
      return
    }
    const u = new SpeechSynthesisUtterance(lines[start])
    u.lang = 'ko-KR'
    u.rate = rate
    const voice = window.speechSynthesis.getVoices().find((v) => v.lang.startsWith('ko'))
    if (voice) u.voice = voice
    u.onend = () => {
      if (runRef.current !== run) return
      setIndex(start + 1)
      speakFrom(start + 1, run)
    }
    u.onerror = () => {
      if (runRef.current === run) setState('idle')
    }
    setIndex(start)
    window.speechSynthesis.speak(u)
  }

  const play = () => {
    if (state === 'paused') {
      window.speechSynthesis.resume()
      setState('playing')
      return
    }
    window.speechSynthesis.cancel()
    scriptRef.current = buildAudioScript(guide, title)
    setTotal(scriptRef.current.length)
    const run = ++runRef.current
    setState('playing')
    speakFrom(0, run)
  }

  const pause = () => {
    window.speechSynthesis.pause()
    setState('paused')
  }

  const stop = () => {
    runRef.current++
    window.speechSynthesis.cancel()
    setState('idle')
    setIndex(0)
  }

  return (
    <div className="flex flex-wrap items-center gap-2 rounded-lg bg-brand-50 px-3 py-2" aria-label="오디오 요약">
      <span className="text-sm font-semibold text-brand-800">🎧 오디오 요약</span>
      {state === 'playing' ? (
        <Button size="sm" variant="secondary" onClick={pause}>
          ⏸ 일시정지
        </Button>
      ) : (
        <Button size="sm" onClick={play}>
          ▶ {state === 'paused' ? '이어 듣기' : '듣기'}
        </Button>
      )}
      {state !== 'idle' && (
        <Button size="sm" variant="ghost" onClick={stop}>
          ■ 정지
        </Button>
      )}
      <select
        className="rounded-md border border-brand-200 bg-white px-1.5 py-1 text-xs"
        value={rate}
        onChange={(e) => setRate(Number(e.target.value) as (typeof RATES)[number])}
        disabled={state !== 'idle'}
        aria-label="읽기 속도"
      >
        {RATES.map((r) => (
          <option key={r} value={r}>
            {r}배
          </option>
        ))}
      </select>
      {state !== 'idle' && total > 0 && (
        <span className="text-xs text-brand-700 tabular-nums">
          {Math.min(index + 1, total)}/{total}
        </span>
      )}
    </div>
  )
}
