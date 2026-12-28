import { Link } from 'react-router'
import { Brand, ThemePicker } from '../../app/Theme'
import { Field, Page } from '../../shared/UI'

export function Account({ register = false }: { register?: boolean }) {
  const title = register ? 'Create account' : 'Sign in'
  return (
    <main className="account">
      <Link to="/portfolios"><Brand /></Link>
      <section className="panel">
        <Page title={title}>
          <Field label="Username"><input autoComplete="username" /></Field>
          {register && <>
            <Field label="Full name"><input autoComplete="name" /></Field>
            <Field label="Email"><input type="email" autoComplete="email" /></Field>
          </>}
          <Field label="Password">
            <input type="password" autoComplete={register ? 'new-password' : 'current-password'} />
          </Field>
          <button className="primary" disabled>{title}</button>
          <p>Account access is disabled in this preview.</p>
          <Link to={register ? '/login' : '/register'}>{register ? 'Sign in' : 'Create account'}</Link>
        </Page>
      </section>
      <Link to="/portfolios">Back to workspace</Link>
      <ThemePicker />
    </main>
  )
}
