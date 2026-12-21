import { useCallback, useEffect, useRef, useState } from 'react'

// ── 순수 함수 (테스트) ──

/** 말하기 시작 전에 써 둔 글 뒤에 받아쓴 문장을 붙인다 */
export function mergeTranscript(base: string, spoken: string): string {
  const s = spoken.trim()
  if (!s) return base
  const b = base.trimEnd()
  return b ? `${b} ${s}` : s
}

/** 읽어 줄 문장: 인용 번호 [1], 마크다운 기호, 남는 공백을 뺀다 */
export function speakableText(text: string): string {
  return text
    .replace(/\[\d+(?:,\s*\d+)*\]/g, '')
    .replace(/[*#`>_~]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
}

// ── 받아쓰기 (Web Speech API: Chrome·Edge·Safari) ──

interface RecognitionResult {
  isFinal: boolean
  0: { transcript: string }
}
interface RecognitionEvent {
  resultIndex: number
  results: ArrayLike<RecognitionResult>
}
interface Recognition {
  lang: string
  interimResults: boolean
  continuous: boolean
  onresult: ((e: RecognitionEvent) => void) | null
  onerror: ((e: { error: string }) => void) | null
  onend: (() => void) | null
  start: () => void
  stop: () => void
}
type RecognitionCtor = new () => Recognition

function recognitionCtor(): RecognitionCtor | null {
  if (typeof window === 'undefined') return null
  const w = window as unknown as { SpeechRecognition?: RecognitionCtor; webkitSpeechRecognition?: RecognitionCtor }
  return w.SpeechRecognition ?? w.webkitSpeechRecognition ?? null
}

/**
 * 말로 질문하기. 음성은 브라우저(크롬은 Google 음성 인식)가 글자로 바꾸고, 서버에는 글자만 간다.
 * onText 는 "말하기 전 글 + 지금까지 받아쓴 문장" 전체를 넘긴다.
 */
export function useDictation(onText: (text: string) => void) {
  const Ctor = recognitionCtor()
  const [listening, setListening] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const recRef = useRef<Recognition | null>(null)

  const stop = useCallback(() => recRef.current?.stop(), [])

  const start = useCallback(
    (base: string) => {
      if (!Ctor || recRef.current) return
      const rec = new Ctor()
      rec.lang = 'ko-KR'
      rec.interimResults = true
      rec.continuous = false // 말을 멈추면 끝 (짧은 질문용)
      let finalText = ''
      rec.onresult = (e) => {
        let interim = ''
        for (let i = e.resultIndex; i < e.results.length; i++) {
          const r = e.results[i]
          if (r.isFinal) finalText += r[0].transcript
          else interim += r[0].transcript
        }
        onText(mergeTranscript(base, finalText + interim))
      }
      rec.onerror = (e) =>
        setError(
          e.error === 'not-allowed' || e.error === 'service-not-allowed'
            ? '마이크 권한을 허용해 주세요.'
            : e.error === 'no-speech'
              ? '말소리가 들리지 않았어요.'
              : '음성 인식이 잠시 안 돼요.',
        )
      rec.onend = () => {
        recRef.current = null
        setListening(false)
      }
      setError(null)
      recRef.current = rec
      setListening(true)
      rec.start()
    },
    [Ctor, onText],
  )

  useEffect(() => () => recRef.current?.stop(), [])
  return { supported: Ctor !== null, listening, error, start, stop }
}

// ── 읽어 주기 (speechSynthesis) ──

export function useSpeaker() {
  const supported = typeof window !== 'undefined' && 'speechSynthesis' in window
  const [speakingId, setSpeakingId] = useState<number | null>(null)

  const stop = useCallback(() => {
    if (!supported) return
    window.speechSynthesis.cancel()
    setSpeakingId(null)
  }, [supported])

  const speak = useCallback(
    (id: number, text: string) => {
      if (!supported) return
      window.speechSynthesis.cancel()
      const u = new SpeechSynthesisUtterance(speakableText(text))
      u.lang = 'ko-KR'
      const voice = window.speechSynthesis.getVoices().find((v) => v.lang.startsWith('ko'))
      if (voice) u.voice = voice
      u.onend = () => setSpeakingId((cur) => (cur === id ? null : cur))
      u.onerror = () => setSpeakingId((cur) => (cur === id ? null : cur))
      setSpeakingId(id)
      window.speechSynthesis.speak(u)
    },
    [supported],
  )

  useEffect(() => () => window.speechSynthesis?.cancel(), [])
  return { supported, speakingId, speak, stop }
}
