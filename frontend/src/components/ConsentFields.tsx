import type { ReactNode } from 'react'
import { Link } from 'react-router'
import type { ConsentState } from './consent'

/** 가입/동의 화면 공용 체크박스 (전체 동의 + 필수 3개 + 선택 1개) */
export function ConsentFields({ value, onChange }: { value: ConsentState; onChange: (next: ConsentState) => void }) {
  const all = value.agreeTerms && value.agreePrivacy && value.ageOver14 && value.agreeMarketing
  const set = (key: keyof ConsentState, checked: boolean) => onChange({ ...value, [key]: checked })

  return (
    <div className="space-y-2 rounded-xl bg-slate-50 p-4 text-sm">
      <label className="flex items-center gap-2 font-semibold text-slate-800">
        <input
          type="checkbox"
          checked={all}
          onChange={(e) =>
            onChange({ agreeTerms: e.target.checked, agreePrivacy: e.target.checked, ageOver14: e.target.checked, agreeMarketing: e.target.checked })
          }
        />
        전체 동의
      </label>
      <hr className="border-slate-200" />
      <Row checked={value.agreeTerms} onChange={(c) => set('agreeTerms', c)}>
        (필수){' '}
        <Link to="/terms" target="_blank" className="underline">
          이용약관
        </Link>
        에 동의합니다
      </Row>
      <Row checked={value.agreePrivacy} onChange={(c) => set('agreePrivacy', c)}>
        (필수){' '}
        <Link to="/privacy" target="_blank" className="underline">
          개인정보 처리방침
        </Link>
        에 동의합니다
      </Row>
      <Row checked={value.ageOver14} onChange={(c) => set('ageOver14', c)}>
        (필수) 만 14세 이상입니다
      </Row>
      <Row checked={value.agreeMarketing} onChange={(c) => set('agreeMarketing', c)}>
        (선택) 이벤트·새 기능 소식을 받겠습니다
      </Row>
    </div>
  )
}

function Row({ checked, onChange, children }: { checked: boolean; onChange: (c: boolean) => void; children: ReactNode }) {
  return (
    <label className="flex items-center gap-2 text-slate-600">
      <input type="checkbox" checked={checked} onChange={(e) => onChange(e.target.checked)} />
      <span>{children}</span>
    </label>
  )
}
