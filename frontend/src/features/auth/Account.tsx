import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { Brand, ThemePicker } from '../../app/Theme'
import { Field, Page } from '../../shared/UI'
import { authenticate, useSession } from './session'

export function Account({ register = false }: { register?: boolean }) {
  const title = register ? 'Create account' : 'Sign in'
  const { state } = useLocation()
  const navigate = useNavigate()
  const { expired } = useSession()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const request = useRef<AbortController | null>(null)
  useEffect(() => () => request.current?.abort(), [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (request.current) return
    const data = new FormData(event.currentTarget)
    const password = String(data.get('password'))
    if (!password.trim() || !String(data.get('username')).trim())
      return setError('Enter your username and password.')
    if (register && new TextEncoder().encode(password).length > 72)
      return setError('Password exceeds 72 UTF-8 bytes. Use fewer characters.')
    const controller = new AbortController()
    request.current = controller
    setBusy(true)
    setError('')
    try {
      const message = await authenticate(register, data, controller.signal)
      if (controller.signal.aborted) return
      if (message) setError(message)
      else if (register) navigate('/login', { replace: true, state: { from: state?.from, created: data.get('username') } })
    } catch {
      if (!controller.signal.aborted) setError('Could not reach the account service. Please try again.')
    } finally {
      request.current = null
      setBusy(false)
    }
  }

  return (
    <main className="account">
      <Brand />
      <section className="panel">
        <Page title={title}>
          {!register && state?.created && <p role="status">Account created. Sign in to continue.</p>}
          {!register && !state?.created && expired && <p role="status">Session expired or invalid. Sign in again.</p>}
          <form onSubmit={submit} aria-busy={busy}>
            <Field label="Username">
              <input name="username" required autoComplete="username" defaultValue={state?.created}
                pattern={register ? '[A-Za-z][A-Za-z0-9_]{2,29}' : undefined} />
            </Field>
            {register && <>
              <p>Use 3–30 letters, digits or underscores, starting with a letter.</p>
              <Field label="Full name"><input name="fullName" required minLength={3} maxLength={64} autoComplete="name" /></Field>
              <Field label="Email"><input name="email" required type="email" maxLength={255} autoComplete="email" /></Field>
            </>}
            <Field label="Password">
              <input name="password" required type="password" minLength={register ? 12 : undefined}
                autoComplete={register ? 'new-password' : 'current-password'} />
            </Field>
            {register && <p>Use at least 12 characters, up to 72 UTF-8 bytes.</p>}
            {error && <p role="alert">{error}</p>}
            <button className="primary" disabled={busy}>{busy ? 'Please wait…' : title}</button>
          </form>
          <Link to={register ? '/login' : '/register'} state={{ from: state?.from }}>
            {register ? 'Sign in' : 'Create account'}
          </Link>
        </Page>
      </section>
      <ThemePicker />
    </main>
  )
}
