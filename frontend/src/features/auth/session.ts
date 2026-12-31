import { useSyncExternalStore } from 'react'
import { QueryClient } from '@tanstack/react-query'

export const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
type Session = { username: string; token: string; until: number }
const sessionKey = 'tradebrim.session'
let session: Session | null = restoreSession()
let expired = false
let timer: number
const listeners = new Set<() => void>()
if (session) scheduleLogout(session)

function restoreSession(): Session | null {
  try {
    const raw = localStorage.getItem(sessionKey)
    if (!raw) return null
    const saved = JSON.parse(raw)
    if (typeof saved?.username === 'string' && saved.username &&
        typeof saved.token === 'string' && saved.token &&
        Number.isSafeInteger(saved.until) && saved.until > Date.now()) return saved
  } catch {
    // Storage may be disabled or contain invalid JSON.
  }
  clearSavedSession()
  return null
}

function clearSavedSession() {
  try {
    localStorage.removeItem(sessionKey)
  } catch {
    // Logout still works in memory when storage is disabled.
  }
}

function scheduleLogout(active: Session) {
  window.clearTimeout(timer)
  timer = window.setTimeout(() => logout(true), active.until - Date.now())
}

export function sessionToken() {
  return session?.token
}

export function useSession() {
  const current = useSyncExternalStore(listener => {
    listeners.add(listener)
    return () => { listeners.delete(listener) }
  }, () => session)
  return { username: current?.username, expired }
}

export function logout(timeout = false) {
  window.clearTimeout(timer)
  if (!timeout || restoreSession()?.token === session?.token) clearSavedSession()
  session = null
  expired = timeout
  client.clear()
  listeners.forEach(listener => listener())
}

export async function api(path: string, init: RequestInit = {}) {
  const active = session
  if (!active || active.until <= Date.now()) {
    if (active) logout(true)
    throw new Error('Sign in again.')
  }
  const headers = new Headers(init.headers)
  headers.set('Authorization', 'Bearer ' + active.token)
  const response = await fetch('/api/' + path, { ...init, headers, redirect: 'error' })
  if (active !== session) throw new Error('Session changed.')
  if (response.status === 401 || (path === 'users/me' && response.status === 404)) logout(true)
  return response
}

export async function authenticate(register: boolean, fields: FormData, signal: AbortSignal) {
  const started = Date.now()
  const response = await fetch(register ? '/api/auth/register' : '/api/auth/login', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(Object.fromEntries(fields)), signal,
  })
  if (response.status === 409) return 'That username or email is already in use.'
  if (response.status === 401) return 'Invalid username or password.'
  if (response.status === 400) return 'Check your entries and try again.'
  if (!response.ok) return 'Account service unavailable. Please try again.'
  if (register) return

  const { accessToken, expiresIn, tokenType } = await response.json()
  if (!accessToken || tokenType !== 'Bearer' || !Number.isSafeInteger(expiresIn) || expiresIn <= 0)
    return 'Unable to start a session.'
  const until = started + expiresIn * 1000
  const profile = await fetch('/api/users/me', {
    headers: { Authorization: 'Bearer ' + accessToken }, signal, redirect: 'error',
  })
  if (!profile.ok) return 'Unable to verify your account. Sign in again.'
  const { username } = await profile.json()
  signal.throwIfAborted()
  if (!username || until <= Date.now()) return 'Session unavailable. Sign in again.'
  session = { username, token: accessToken, until }
  expired = false
  try {
    localStorage.setItem(sessionKey, JSON.stringify(session))
  } catch {
    clearSavedSession()
  }
  scheduleLogout(session)
  listeners.forEach(listener => listener())
}
