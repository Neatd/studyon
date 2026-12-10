import { Card, PageHeader } from '@/components/ui'
import { EFFECTIVE_DATE, PRIVACY, TERMS, type LegalSection } from './legalContent'

function LegalDocument({ title, sections }: { title: string; sections: LegalSection[] }) {
  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader title={title} description={`시행일 ${EFFECTIVE_DATE}`} />
      <Card className="space-y-6 p-6 sm:p-8">
        {sections.map((section) => (
          <section key={section.title}>
            <h2 className="font-bold text-slate-900">{section.title}</h2>
            <ul className="mt-2 list-disc space-y-1.5 pl-5 text-sm leading-relaxed text-slate-600">
              {section.body.map((line) => (
                <li key={line}>{line}</li>
              ))}
            </ul>
          </section>
        ))}
      </Card>
    </div>
  )
}

export function TermsPage() {
  return <LegalDocument title="이용약관" sections={TERMS} />
}

export function PrivacyPage() {
  return <LegalDocument title="개인정보 처리방침" sections={PRIVACY} />
}
