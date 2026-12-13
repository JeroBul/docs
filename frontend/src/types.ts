export interface FileEntry {
  id: number
  name: string
  relativePath: string
  extension: string
  sizeBytes: number
  mimeType: string
  modifiedAt: string
  indexedAt: string
  tags: string[]
  openUrl: string
}

export interface ScanItem {
  relativePath: string
  name: string
}

export interface Tag {
  id: number
  name: string
}
