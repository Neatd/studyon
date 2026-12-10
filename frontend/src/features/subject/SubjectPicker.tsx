import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useCreateSubject } from '@/api/mutations'
import { subjectsQuery } from '@/api/queries'
import { Button, Input, Select } from '@/components/ui'
import { nextSubjectColor } from './subjectColors'

const NEW = '__new__'

/** 집중 세션의 과목 선택 (+ 그 자리에서 새 과목 추가) */
export function SubjectPicker({
  value,
  onChange,
  disabled,
}: {
  value: number | undefined
  onChange: (id: number | undefined) => void
  disabled?: boolean
}) {
  const { data: subjects = [] } = useQuery(subjectsQuery)
  const create = useCreateSubject()
  const [adding, setAdding] = useState(false)
  const [name, setName] = useState('')

  const onAdd = () => {
    const trimmed = name.trim()
    if (!trimmed) return
    create.mutate(
      { name: trimmed, color: nextSubjectColor(subjects.map((s) => s.color)) },
      {
        onSuccess: (subject) => {
          onChange(subject.id)
          setAdding(false)
          setName('')
        },
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )
  }

  if (adding) {
    return (
      <div className="flex items-center gap-2">
        <Input
          autoFocus
          className="py-1.5 text-sm"
          placeholder="예: 정보처리기사, 토익 RC"
          maxLength={30}
          value={name}
          onChange={(e) => setName(e.target.value)}
          onKeyDown={(e) => e.key === 'Enter' && onAdd()}
          aria-label="새 과목 이름"
        />
        <Button size="sm" onClick={onAdd} loading={create.isPending}>
          추가
        </Button>
        <Button size="sm" variant="ghost" onClick={() => setAdding(false)}>
          취소
        </Button>
      </div>
    )
  }

  return (
    <label className="flex items-center justify-center gap-2 text-sm text-slate-600">
      과목
      <Select
        className="w-auto min-w-36 py-1.5 text-sm"
        value={value ?? ''}
        disabled={disabled}
        aria-label="과목"
        onChange={(e) => {
          if (e.target.value === NEW) setAdding(true)
          else onChange(e.target.value ? Number(e.target.value) : undefined)
        }}
      >
        <option value="">선택 안 함</option>
        {subjects.map((s) => (
          <option key={s.id} value={s.id}>
            {s.name}
          </option>
        ))}
        <option value={NEW}>+ 새 과목 추가</option>
      </Select>
    </label>
  )
}
