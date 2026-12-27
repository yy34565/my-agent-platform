import { getToken } from './request'

export interface SseFrame {
  type: 'message' | 'done' | 'error' | 'heartbeat' | 'rag'
  content: string
}

/** 后端 SSE 帧统一为 event: message，JSON data 内用 type 区分 */
export function openSse(
  path: string,
  onFrame: (frame: SseFrame, es: EventSource) => void,
  onClose?: () => void
): EventSource {
  // axios 有 baseURL: '/api'，原生 EventSource 没有，这里统一补齐前缀
  const apiPath = path.startsWith('/api/') ? path : '/api' + path
  const sep = apiPath.includes('?') ? '&' : '?'
  const url = apiPath + sep + 'token=' + encodeURIComponent(getToken())
  const es = new EventSource(url)
  es.addEventListener('message', (ev: MessageEvent) => {
    try {
      const frame = JSON.parse(ev.data) as SseFrame
      onFrame(frame, es)
    } catch {
      onFrame({ type: 'message', content: ev.data }, es)
    }
  })
  es.onerror = () => {
    es.close()
    onClose?.()
  }
  return es
}
