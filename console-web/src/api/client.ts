import axios from 'axios'

export interface ChatResponse {
  conversationId: string
  answer: string | null
  status: 'ANSWERED' | 'PENDING_APPROVAL'
  guardStatus: string | null
  pendingApprovals: PendingApproval[] | null
}

export interface PendingApproval {
  interruptionId: string | null
  callId: string
  toolName: string
  arguments: string
  description: string
}

export const http = axios.create({ baseURL: '/api' })

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('ag_token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  (res) => res,
  (err) => {
    if (err.response?.status === 401) {
      localStorage.removeItem('ag_token')
      localStorage.removeItem('ag_user')
      window.location.hash = '#/login'
      window.location.href = '/login'
    }
    return Promise.reject(err)
  }
)

const runtimeBase = '/api/runtime'

export async function login(username: string, password: string) {
  const res = await http.post(`${runtimeBase}/auth/login`, { username, password })
  return res.data as { userId: number; displayName: string; token: string; expiresAt: number }
}

export async function logout() {
  try { await http.post(`${runtimeBase}/auth/logout`) } catch { /* 忽略 */ }
}

export async function chat(conversationId: string, message: string): Promise<ChatResponse> {
  const res = await http.post(`${runtimeBase}/chat`, { conversationId, message })
  return res.data
}

export async function pendingApprovals(conversationId: string): Promise<ChatResponse> {
  const res = await http.get(`${runtimeBase}/approvals/pending`, { params: { conversationId } })
  return res.data
}

export async function decide(conversationId: string, decisions: Array<Record<string, unknown>>) {
  const res = await http.post(`${runtimeBase}/approvals/decide`, { conversationId, decisions })
  return res.data as ChatResponse
}

/** SSE 流式对话：阶段事件 + done 事件。 */
export function streamChat(
  conversationId: string,
  message: string,
  onStage: (stage: string) => void,
  onDone: (response: ChatResponse) => void,
  onError: (error: Event) => void
): EventSource {
  const url = `${runtimeBase}/chat/stream?conversationId=${encodeURIComponent(conversationId)}&message=${encodeURIComponent(message)}`
  const source = new EventSource(url, { withCredentials: false } as EventSourceInit)
  const token = localStorage.getItem('ag_token') ?? ''
  // EventSource 不能带自定义头，网关放行 sse 通道的 query 令牌
  source.close()
  const sse = new EventSource(`${url}&token=${encodeURIComponent(token)}`)
  sse.addEventListener('stage', (e) => {
    const data = JSON.parse((e as MessageEvent).data)
    if (data.node) onStage(data.node)
  })
  sse.addEventListener('done', (e) => {
    const data = JSON.parse((e as MessageEvent).data)
    if (data.response) onDone(data.response)
    sse.close()
  })
  sse.onerror = (e) => {
    sse.close()
    onError(e)
  }
  return sse
}

export async function toolsCatalog() {
  const res = await http.get(`${runtimeBase}/tools`)
  return res.data as { version: number; entries: Array<{ service: string; url: string; tools: string[] }> }
}

export async function refreshCatalog() {
  const res = await http.post(`${runtimeBase}/tools/refresh`)
  return res.data
}

export async function auditList(limit = 50) {
  const res = await http.get(`${runtimeBase}/audit`, { params: { limit } })
  return res.data as Array<Record<string, unknown>>
}

export async function knowledgeSources() {
  const res = await http.get('/api/knowledge/admin/knowledge/sources')
  return res.data as { sources: string[] }
}

export async function knowledgeRebuild() {
  const res = await http.post('/api/knowledge/admin/knowledge/rebuild')
  return res.data as { files: number; chunks: number; failures: string[] }
}

export async function knowledgeSearch(query: string, topK = 5) {
  const res = await http.get('/api/knowledge/admin/knowledge/search', { params: { query, topK } })
  return res.data as { chunks: Array<{ source: string; title: string; text: string; score: number }> }
}

export async function evalRun(suite = 'all') {
  const res = await http.post('/api/eval/run', null, { params: { suite } })
  return res.data as { results: Array<{ suite: string; total: number; passed: number; blocked: number; passRate: number; avgLatencyMs: number }> }
}

export async function evalReports() {
  const res = await http.get('/api/eval/reports')
  return res.data as Array<{ id: number; suite: string; total: number; passed: number; blocked: number; passRate: number; createdAt: string }>
}
