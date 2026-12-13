import type { FileEntry, ScanItem, Tag } from './types'

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      ...(init?.body ? { 'Content-Type': 'application/json' } : {}),
      ...init?.headers,
    },
  })

  if (!response.ok) {
    const detail = await response.text()
    throw new Error(detail || `La requête a échoué (${response.status}).`)
  }

  if (response.status === 204) return undefined as T
  return response.json() as Promise<T>
}

export const api = {
  search(params: { q?: string; tag?: string; extension?: string }) {
    const query = new URLSearchParams({ page: '0', size: '100' })
    if (params.q) query.set('q', params.q)
    if (params.tag) query.set('tag', params.tag)
    if (params.extension) query.set('extension', params.extension)
    return request<FileEntry[]>(`/api/files?${query}`)
  },

  tags() {
    return request<Tag[]>('/api/tags')
  },

  scan() {
    return request<ScanItem[]>('/api/scan')
  },

  index(relativePaths: string[]) {
    return request<FileEntry[]>('/api/files/index', {
      method: 'POST',
      body: JSON.stringify({ relativePaths }),
    })
  },

  indexAll() {
    return request<FileEntry[]>('/api/files/index-all', { method: 'POST' })
  },

  updateTags(id: number, tags: string[]) {
    return request<FileEntry>(`/api/files/${id}/tags`, {
      method: 'PUT',
      body: JSON.stringify({ tags }),
    })
  },

  remove(id: number) {
    return request<void>(`/api/files/${id}`, { method: 'DELETE' })
  },
}
