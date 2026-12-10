import { useQuery } from '@tanstack/react-query'
import { providersQuery } from '@/api/queries'

const PROVIDERS: Record<string, { label: string; className: string }> = {
  google: { label: 'Google로 계속하기', className: 'bg-white text-slate-700 ring-1 ring-slate-200 hover:bg-slate-50' },
  kakao: { label: '카카오로 계속하기', className: 'bg-[#FEE500] text-[#191919] hover:brightness-95' },
}

/**
 * 소셜 로그인 버튼 — 서버에 키가 설정된 공급자만 보인다.
 * 버튼은 백엔드의 OAuth 시작 주소로 이동하는 일반 링크 (전체 페이지 이동이 필요하므로 fetch 가 아님)
 */
export function SocialLoginButtons() {
  const { data: providers = [] } = useQuery(providersQuery)
  if (providers.length === 0) return null
  const base = import.meta.env.VITE_API_BASE_URL ?? '/api'

  return (
    <div className="space-y-2">
      <div className="flex items-center gap-3 text-xs text-slate-400">
        <span className="h-px flex-1 bg-slate-200" />
        또는
        <span className="h-px flex-1 bg-slate-200" />
      </div>
      {providers
        .filter((p) => PROVIDERS[p])
        .map((p) => (
          <a
            key={p}
            href={`${base}/oauth2/authorization/${p}`}
            className={`flex w-full items-center justify-center rounded-xl px-4 py-3 text-sm font-semibold transition ${PROVIDERS[p].className}`}
          >
            {PROVIDERS[p].label}
          </a>
        ))}
    </div>
  )
}
