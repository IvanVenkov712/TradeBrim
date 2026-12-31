import { Client, ReconnectionTimeMode } from '@stomp/stompjs'
import { parse } from 'lossless-json'
import { createContext, useEffect, useState } from 'react'
import { client, sessionToken } from './features/auth/session'
import { orderEvent, type OrderEvent } from './features/orders/orderNotifications'

type Connection = {
  subscribePrice: (asset: string, receive: (body: string) => void) => () => void
}

export const Realtime = createContext<Connection | null>(null)

function refreshPortfolio(portfolioId?: string) {
  void client.invalidateQueries({
    queryKey: ['portfolios'],
    predicate: ({ queryKey: [, path] }) => !portfolioId || path === 'all' ||
      path === portfolioId || path === portfolioId + '/positions',
  })
}

function refreshOrder(id: string) {
  void client.invalidateQueries({ queryKey: ['orders', 'history'] })
  void client.invalidateQueries({ queryKey: ['orders', 'detail', id] })
  void client.invalidateQueries({ queryKey: ['trades', id] })
}

function decode(body: string): unknown {
  try {
    return parse(body)
  } catch {
    return null
  }
}

function isOrderEvent(event: object): event is OrderEvent {
  if ('order' in event) {
    const order = event.order
    return !!order && typeof order === 'object' && 'id' in order && typeof order.id === 'string'
  }
  if ('trade' in event) {
    const trade = event.trade
    return !!trade && typeof trade === 'object' && 'orderId' in trade && typeof trade.orderId === 'string' &&
      'asset' in trade && typeof trade.asset === 'string' && 'side' in trade &&
      (trade.side === 'BUY' || trade.side === 'SELL') && 'executionQuantity' in trade && 'executionPrice' in trade
  }
  return 'orderId' in event && typeof event.orderId === 'string' &&
    'rejectionReason' in event && typeof event.rejectionReason === 'string'
}

export function useRealtime() {
  const token = sessionToken()
  const [connection, setConnection] = useState<Connection | null>(null)
  useEffect(() => {
    if (!token) return
    const url = new URL('/ws', location.href)
    url.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
    let disposed = false
    let current: Connection | null = null
    const seen = new Set<string>()
    const followUps = new Map<string, number>()

    function receive(body: string, destination: 'orders' | 'portfolio') {
      const event = decode(body)
      if (!event || typeof event !== 'object' || !('eventId' in event) ||
        typeof event.eventId !== 'string' || seen.has(event.eventId)) return
      seen.add(event.eventId)
      if (seen.size > 1000) seen.delete(seen.values().next().value!)
      if (destination === 'portfolio') {
        if ('portfolioId' in event && typeof event.portfolioId === 'string') refreshPortfolio(event.portfolioId)
        return
      }
      if (!isOrderEvent(event)) return
      const payload = 'order' in event ? event.order : 'trade' in event ? event.trade : event
      const id = 'id' in payload ? payload.id : payload.orderId
      const portfolioId = 'portfolioId' in payload ? payload.portfolioId : undefined
      refreshOrder(id)
      refreshPortfolio(portfolioId)
      // Order and Portfolio consume the same event independently of Realtime.
      window.clearTimeout(followUps.get(id))
      followUps.set(id, window.setTimeout(() => {
        followUps.delete(id)
        if (disposed || sessionToken() !== token) return
        refreshOrder(id)
        refreshPortfolio(portfolioId)
      }, 5000))
      orderEvent(event)
    }

    const socket = new Client({
      brokerURL: url.href,
      connectHeaders: { Authorization: 'Bearer ' + token },
      connectionTimeout: 10000,
      reconnectDelay: 2000,
      reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
      maxReconnectDelay: 30000,
      onConnect: () => {
        if (disposed || sessionToken() !== token) return
        const active = () => !disposed && current === connection && sessionToken() === token && socket.connected
        const connection: Connection = {
          subscribePrice(asset, receivePrice) {
            if (!active()) return () => {}
            const subscription = socket.subscribe('/topic/prices/' + asset, message => {
              if (active()) receivePrice(message.body)
            })
            return () => {
              if (active()) subscription.unsubscribe()
            }
          },
        }
        current = connection
        socket.subscribe('/user/queue/orders', message => {
          if (active()) receive(message.body, 'orders')
        })
        socket.subscribe('/user/queue/portfolio', message => {
          if (active()) receive(message.body, 'portfolio')
        })
        setConnection(connection)
        void client.invalidateQueries({ queryKey: ['orders'] })
        void client.invalidateQueries({ queryKey: ['trades'] })
        refreshPortfolio()
      },
      onWebSocketClose: () => {
        current = null
        if (!disposed) setConnection(null)
      },
    })
    socket.activate()
    return () => {
      disposed = true
      followUps.forEach(timer => window.clearTimeout(timer))
      setConnection(value => value === current ? null : value)
      void socket.deactivate({ force: true })
    }
  }, [token])
  return token ? connection : null
}
