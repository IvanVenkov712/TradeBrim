import { parse } from 'lossless-json'
import { orderEvent, type OrderEvent } from './features/orders/orderNotifications'
import { Client } from '@stomp/stompjs'
import { createContext, useEffect, useState } from 'react'
import { client, sessionToken } from './features/auth/session'

export const Realtime = createContext<{ socket: Client } | null>(null)

function refreshOrder(body: string) {
  const event = parse(body) as OrderEvent
  orderEvent(event)
  const id = event.order?.id ?? event.trade?.orderId ?? event.orderId
  void client.invalidateQueries({ queryKey: ['orders', 'history'] })
  if (id) {
    void client.invalidateQueries({ queryKey: ['orders', 'detail', id] })
    void client.invalidateQueries({ queryKey: ['trades', id] })
  }
}

function refreshOrders() {
  void client.invalidateQueries({ queryKey: ['orders'] })
  void client.invalidateQueries({ queryKey: ['trades'] })
}

export function useRealtime() {
  const token = sessionToken()
  const [connection, setConnection] = useState<{ socket: Client } | null>(null)
  useEffect(() => {
    if (!token) return
    const url = new URL('/ws', location.href)
    url.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
    const socket = new Client({
      brokerURL: url.href,
      connectHeaders: { Authorization: 'Bearer ' + token },
      connectionTimeout: 10000,
      reconnectDelay: 5000,
      onConnect: () => {
        if (sessionToken() !== token) return
        socket.subscribe('/user/queue/orders', message => {
          if (sessionToken() === token) refreshOrder(message.body)
        })
        setConnection({ socket })
        refreshOrders()
      },
      onWebSocketClose: () => {
        setConnection(current => current?.socket === socket ? null : current)
      },
    })
    socket.activate()
    return () => {
      void socket.deactivate({ force: true })
    }
  }, [token])
  return connection?.socket.connected ? connection : null
}
