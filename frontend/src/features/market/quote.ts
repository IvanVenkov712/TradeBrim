export type Quote = { asset: string; price: string; timestamp: string }
export type Instrument = Quote & { history?: Quote[] }
const historyLimit = 500

export function timestamp(date: Date) {
  return date.toLocaleString('en-US', { timeZone: 'UTC', dateStyle: 'medium', timeStyle: 'medium' })
}

export function newer(previous: Instrument | undefined, incoming: Quote): Instrument {
  if (!previous) return incoming
  const delta = Date.parse(incoming.timestamp) - Date.parse(previous.timestamp)
  if (delta < 0 || (delta === 0 && incoming.price === previous.price)) return previous
  const history = previous.history ?? []
  if (!delta) return { ...incoming, history }
  const { asset, price, timestamp } = previous
  return { ...incoming, history: [...history, { asset, price, timestamp }].slice(1 - historyLimit) }
}
