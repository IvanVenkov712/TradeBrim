import { useEffect, useRef } from 'react'
import { createChart, CrosshairMode, LineSeries, type IChartApi, type ISeriesApi, type UTCTimestamp } from 'lightweight-charts'
import { RotateCcw } from 'lucide-react'
import { type Instrument } from './quote'

export default function PriceChart({ quote }: { quote: Instrument }) {
  const host = useRef<HTMLDivElement>(null)
  const chart = useRef<IChartApi | null>(null)
  const line = useRef<ISeriesApi<'Line'> | null>(null)
  const first = quote.history?.[0]
  useEffect(() => {
    const element = host.current!
    const api = createChart(element, {
      autoSize: true,
      layout: { attributionLogo: true, fontFamily: 'Inter, sans-serif' },
      crosshair: { mode: CrosshairMode.Normal },
      timeScale: { timeVisible: true, secondsVisible: true, rightOffset: 3 },
      handleScroll: { vertTouchDrag: false },
    })
    const series = api.addSeries(LineSeries, { lineWidth: 2, pointMarkersVisible: true, pointMarkersRadius: 2 })
    chart.current = api
    line.current = series
    function applyTheme() {
      const styles = getComputedStyle(element)
      const color = (name: string) => styles.getPropertyValue(name).trim()
      const grid = { color: color('--border') }
      api.applyOptions({
        layout: { background: { color: color('--surface') }, textColor: color('--muted') },
        grid: { vertLines: grid, horzLines: grid },
        rightPriceScale: { borderColor: grid.color },
        timeScale: { borderColor: grid.color },
      })
      series.applyOptions({ color: color('--primary') })
    }
    applyTheme()
    const observer = new MutationObserver(applyTheme)
    observer.observe(element.closest('.theme')!, { attributes: true, attributeFilter: ['data-theme'] })
    return () => {
      observer.disconnect()
      api.remove()
      chart.current = null
      line.current = null
    }
  }, [])

  useEffect(() => {
    const points = [...(quote.history ?? []), quote]
    line.current?.applyOptions({ priceFormat: { type: 'price', precision: 2, minMove: 0.01 } })
    line.current?.setData(points.map(q => ({
      time: Date.parse(q.timestamp) / 1000 as UTCTimestamp,
      value: Number(q.price),
    })))
  }, [quote])

  return (
    <>
      <div className="plot"><div ref={host} role="img" aria-label={quote.asset + ' observed prices in USD, UTC time'} /></div>
      <div className="chart-note">
        <button onClick={() => chart.current?.timeScale().fitContent()} disabled={!first}>
          <RotateCcw size={14} /> Fit data
        </button>
        {!first && <p role="status">Waiting for another quote to draw the line.</p>}
        <a href="https://www.tradingview.com/">TradingView Lightweight Charts&trade; &copy; 2025 TradingView, Inc.</a>
      </div>
    </>
  )
}
