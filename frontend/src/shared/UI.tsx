import type { ReactNode } from 'react'
import { ArrowLeft } from 'lucide-react'
import { Link } from 'react-router'

export function Page({ title, back, children }: { title: string; back?: string; children?: ReactNode }) {
  return (
    <>
      {back && <Link className="back" to={back}><ArrowLeft size={16} /> Back to {back.split('?')[0].slice(1)}</Link>}
      <h1 tabIndex={-1}>{title}</h1>
      {children}
    </>
  )
}

export function Field({ label, children }: { label: string; children: ReactNode }) {
  return <label className="field">{label}{children}</label>
}

export function Panel({ title, action, children }: { title: string; action?: ReactNode; children: ReactNode }) {
  return (
    <section className="panel">
      <div className="panel-title"><h2>{title}</h2>{action}</div>
      {children}
    </section>
  )
}

export function Empty({ title, children }: { title: string; children: ReactNode }) {
  return <div className="empty"><h2>{title}</h2><p>{children}</p></div>
}
