<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { api } from './api'
import type { FileEntry, ScanItem, Tag } from './types'

const files = ref<FileEntry[]>([])
const tags = ref<Tag[]>([])
const newFiles = ref<ScanItem[]>([])
const selectedSearchTags = ref<string[]>([])
const searchTagDraft = ref('')
const relatedTagSuggestions = ref<string[]>([])
const searchFocused = ref(false)
const suggestionsLoading = ref(false)
const extension = ref('')
const selectedPaths = ref<string[]>([])
const editingId = ref<number | null>(null)
const tagDraft = ref('')
const editingTags = ref<string[]>([])
const loading = ref(false)
const scanning = ref(false)
const busyAction = ref('')
const error = ref('')
const notice = ref('')

const selectedCount = computed(() => selectedPaths.value.length)
let fileSearchRequestId = 0
const tagSuggestions = computed(() => {
  const search = tagDraft.value.trim().toLocaleLowerCase()
  if (!search) return []
  return tags.value
    .map((tag) => tag.name)
    .filter((name) => name.toLocaleLowerCase().includes(search))
    .filter((name) => !editingTags.value.some((selected) => normalizeTag(selected) === normalizeTag(name)))
    .slice(0, 6)
})

const canCreateTag = computed(() => {
  const draft = tagDraft.value.trim()
  return Boolean(draft) && !tags.value.some((tag) => normalizeTag(tag.name) === normalizeTag(draft))
})

function showError(reason: unknown) {
  error.value = reason instanceof Error ? reason.message : 'Une erreur inattendue est survenue.'
  notice.value = ''
}

async function refreshFiles() {
  const requestId = ++fileSearchRequestId
  const results = await api.search({
    tags: selectedSearchTags.value,
    extension: extension.value.trim().replace(/^\./, ''),
  })
  if (requestId === fileSearchRequestId) files.value = results
}

async function refreshTags() {
  tags.value = await api.tags()
}

async function loadFiles() {
  loading.value = true
  error.value = ''
  try {
    await Promise.all([refreshFiles(), refreshTags()])
  } catch (reason) {
    showError(reason)
  } finally {
    loading.value = false
  }
}

watch(
  [() => selectedSearchTags.value.join('\0'), extension],
  () => {
    loading.value = true
    error.value = ''
    refreshFiles()
      .catch(showError)
      .finally(() => { loading.value = false })
  },
)

let suggestionsTimeout: ReturnType<typeof setTimeout> | undefined
let suggestionsRequestId = 0
watch(
  [searchTagDraft, searchFocused, () => selectedSearchTags.value.join('\0')],
  ([draft, focused]) => {
    if (suggestionsTimeout) clearTimeout(suggestionsTimeout)
    const requestId = ++suggestionsRequestId
    if (!focused) {
      relatedTagSuggestions.value = []
      return
    }

    suggestionsTimeout = setTimeout(async () => {
      suggestionsLoading.value = true
      try {
        const suggestions = await api.relatedTags(selectedSearchTags.value, draft)
        if (requestId === suggestionsRequestId) relatedTagSuggestions.value = suggestions
      } catch (reason) {
        if (requestId === suggestionsRequestId) showError(reason)
      } finally {
        if (requestId === suggestionsRequestId) suggestionsLoading.value = false
      }
    }, 150)
  },
)

function addSearchTag(tag: string) {
  if (selectedSearchTags.value.some((selected) => normalizeTag(selected) === normalizeTag(tag))) return
  selectedSearchTags.value.push(tag)
  searchTagDraft.value = ''
}

function removeSearchTag(tag: string) {
  selectedSearchTags.value = selectedSearchTags.value.filter(
    (selected) => normalizeTag(selected) !== normalizeTag(tag),
  )
}

function handleSearchBlur() {
  window.setTimeout(() => { searchFocused.value = false }, 150)
}

function handleSearchKeydown(event: KeyboardEvent) {
  if (event.key === 'Enter' && relatedTagSuggestions.value.length) {
    event.preventDefault()
    addSearchTag(relatedTagSuggestions.value[0])
  } else if (event.key === 'Backspace' && !searchTagDraft.value && selectedSearchTags.value.length) {
    selectedSearchTags.value.pop()
  } else if (event.key === 'Escape') {
    searchTagDraft.value = ''
    searchFocused.value = false
  }
}

async function scanFiles() {
  scanning.value = true
  error.value = ''
  notice.value = ''
  try {
    newFiles.value = await api.scan()
    selectedPaths.value = []
    notice.value = newFiles.value.length
      ? `${newFiles.value.length} nouveau${newFiles.value.length > 1 ? 'x' : ''} fichier${newFiles.value.length > 1 ? 's' : ''} trouvé${newFiles.value.length > 1 ? 's' : ''}.`
      : 'Aucun nouveau fichier à indexer.'
  } catch (reason) {
    showError(reason)
  } finally {
    scanning.value = false
  }
}

function togglePath(path: string) {
  selectedPaths.value = selectedPaths.value.includes(path)
    ? selectedPaths.value.filter((item) => item !== path)
    : [...selectedPaths.value, path]
}

async function indexSelected() {
  if (!selectedPaths.value.length) return
  busyAction.value = 'index'
  error.value = ''
  try {
    const indexed = await api.index(selectedPaths.value)
    notice.value = `${indexed.length} fichier${indexed.length > 1 ? 's' : ''} indexé${indexed.length > 1 ? 's' : ''}.`
    newFiles.value = newFiles.value.filter((item) => !selectedPaths.value.includes(item.relativePath))
    selectedPaths.value = []
    await loadFiles()
  } catch (reason) {
    showError(reason)
  } finally {
    busyAction.value = ''
  }
}

async function indexEverything() {
  busyAction.value = 'all'
  error.value = ''
  try {
    const indexed = await api.indexAll()
    newFiles.value = []
    selectedPaths.value = []
    notice.value = indexed.length
      ? `${indexed.length} fichier${indexed.length > 1 ? 's' : ''} indexé${indexed.length > 1 ? 's' : ''}.`
      : 'Aucun nouveau fichier à indexer.'
    await loadFiles()
  } catch (reason) {
    showError(reason)
  } finally {
    busyAction.value = ''
  }
}

function startEditing(file: FileEntry) {
  editingId.value = file.id
  editingTags.value = [...file.tags]
  tagDraft.value = ''
}

function normalizeTag(name: string) {
  return name.trim().toLocaleLowerCase().replace(/\s+/g, '-')
}

function addTag(name = tagDraft.value) {
  const tag = name.trim()
  if (!tag || editingTags.value.some((selected) => normalizeTag(selected) === normalizeTag(tag))) return
  editingTags.value.push(tag)
  tagDraft.value = ''
}

function handleTagInputKeydown(event: KeyboardEvent) {
  if (event.key === 'Enter') {
    event.preventDefault()
    addTag(tagSuggestions.value[0] ?? tagDraft.value)
  } else if (event.key === 'Backspace' && !tagDraft.value && editingTags.value.length) {
    editingTags.value.pop()
  } else if (event.key === 'Escape') {
    tagDraft.value = ''
  }
}

async function saveTags(file: FileEntry) {
  busyAction.value = `tags-${file.id}`
  error.value = ''
  try {
    await api.updateTags(file.id, editingTags.value)
    editingId.value = null
    editingTags.value = []
    tagDraft.value = ''
    notice.value = 'Tags mis à jour.'
    await loadFiles()
  } catch (reason) {
    showError(reason)
  } finally {
    busyAction.value = ''
  }
}

async function removeEntry(file: FileEntry) {
  if (!window.confirm(`Retirer « ${file.name} » de l’index ? Le fichier sur le disque ne sera pas supprimé.`)) return
  busyAction.value = `remove-${file.id}`
  error.value = ''
  try {
    await api.remove(file.id)
    notice.value = 'Entrée retirée de l’index ; le fichier est conservé sur le disque.'
    await loadFiles()
  } catch (reason) {
    showError(reason)
  } finally {
    busyAction.value = ''
  }
}

function formatSize(bytes: number) {
  if (bytes < 1024) return `${bytes} o`
  const units = ['Ko', 'Mo', 'Go', 'To']
  let size = bytes / 1024
  let unit = 0
  while (size >= 1024 && unit < units.length - 1) {
    size /= 1024
    unit++
  }
  return `${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 }).format(size)} ${units[unit]}`
}

function formatDate(value: string) {
  return new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium' }).format(new Date(value))
}

onMounted(loadFiles)
</script>

<template>
  <div class="app-shell">
    <header class="topbar">
      <a class="brand" href="#" aria-label="Documents, accueil">
        <span class="brand-mark" aria-hidden="true">D</span>
        <span>documents<span class="brand-dot">.</span></span>
      </a>
      <span class="connection"><span class="connection-dot"></span>Bibliothèque locale</span>
    </header>

    <main>
      <section class="intro">
        <div>
          <p class="eyebrow">VOTRE ESPACE DOCUMENTAIRE</p>
          <h1>Tous vos documents,<br /><span>à portée de main.</span></h1>
          <p class="intro-copy">Retrouvez, classez et ouvrez les fichiers de votre bibliothèque.</p>
        </div>
        <div class="intro-art" aria-hidden="true">
          <span class="art-sheet sheet-back"></span>
          <span class="art-sheet sheet-front"><i></i><i></i><i></i></span>
          <span class="art-sparkle">✳</span>
        </div>
      </section>

      <div v-if="error" class="alert alert-error" role="alert">
        <span>{{ error }}</span>
        <button class="alert-close" aria-label="Fermer" @click="error = ''">×</button>
      </div>
      <div v-if="notice" class="alert alert-success" role="status">
        <span>{{ notice }}</span>
        <button class="alert-close" aria-label="Fermer" @click="notice = ''">×</button>
      </div>

      <section class="library-panel">
        <div class="panel-heading">
          <div>
            <p class="eyebrow">BIBLIOTHÈQUE</p>
            <h2>Vos fichiers <span class="count">{{ files.length }}</span></h2>
          </div>
          <button class="button button-outline" :disabled="scanning" @click="scanFiles">
            <span class="button-icon">⌕</span>
            {{ scanning ? 'Analyse…' : 'Scanner le dossier' }}
          </button>
        </div>

        <div class="filters">
          <label class="search-field">
            <span class="search-icon" aria-hidden="true"></span>
            <div class="search-tag-picker">
              <span
                v-for="(tag, index) in selectedSearchTags"
                :key="`${normalizeTag(tag)}-${index}`"
                class="tag-chip tag-chip-editable search-tag-chip"
              >
                {{ tag }}
                <button type="button" :aria-label="`Retirer le filtre ${tag}`" @click="removeSearchTag(tag)">×</button>
              </span>
              <input
                v-model="searchTagDraft"
                type="search"
                autocomplete="off"
                placeholder="Rechercher par tag…"
                @focus="searchFocused = true"
                @blur="handleSearchBlur"
                @keydown="handleSearchKeydown"
              />
              <div v-if="searchFocused && (searchTagDraft.trim() || selectedSearchTags.length)" class="tag-suggestions search-suggestions" role="listbox" aria-label="Tags associés">
                <span v-if="suggestionsLoading" class="suggestion-empty">Recherche des tags associés…</span>
                <button
                  v-for="suggestion in relatedTagSuggestions"
                  :key="suggestion"
                  type="button"
                  role="option"
                  class="tag-suggestion"
                  @mousedown.prevent="addSearchTag(suggestion)"
                >
                  <span class="suggestion-plus">+</span>{{ suggestion }}
                  <span class="suggestion-hint">{{ selectedSearchTags.length ? 'Tag associé' : 'Tag existant' }}</span>
                </button>
                <span v-if="!suggestionsLoading && !relatedTagSuggestions.length" class="suggestion-empty">
                  {{ selectedSearchTags.length ? 'Aucun autre tag associé' : 'Aucun tag correspondant' }}
                </span>
              </div>
            </div>
          </label>
          <label class="extension-field">
            <span class="sr-only">Filtrer par extension</span>
            <span aria-hidden="true">.</span>
            <input v-model="extension" placeholder="pdf" />
          </label>
        </div>

        <div class="results-bar">
          <span>{{ loading ? 'Chargement…' : `${files.length} résultat${files.length > 1 ? 's' : ''}` }}</span>
          <span v-if="files.length === 100" class="results-hint">Affichage limité aux 100 premiers résultats</span>
        </div>

        <div v-if="!loading && files.length" class="file-list">
          <article v-for="file in files" :key="file.id" class="file-card">
            <div class="file-icon" :class="`file-${file.extension || 'other'}`">
              <span>{{ file.extension ? file.extension.slice(0, 4) : 'FILE' }}</span>
            </div>
            <div class="file-info">
              <h3 :title="file.name">{{ file.name }}</h3>
              <p class="file-path" :title="file.relativePath">{{ file.relativePath }}</p>
              <div class="file-meta">
                <span>{{ formatSize(file.sizeBytes) }}</span>
                <span class="meta-separator">·</span>
                <span>{{ formatDate(file.modifiedAt) }}</span>
              </div>
              <div v-if="editingId === file.id" class="tag-editor">
                <label :for="`tags-${file.id}`">Tags du document</label>
                <div class="tag-picker">
                  <div class="tag-input-area">
                    <span v-for="(tag, index) in editingTags" :key="`${normalizeTag(tag)}-${index}`" class="tag-chip tag-chip-editable">
                      {{ tag }}
                      <button type="button" :aria-label="`Supprimer le tag ${tag}`" @click="editingTags.splice(index, 1)">×</button>
                    </span>
                    <input
                      :id="`tags-${file.id}`"
                      v-model="tagDraft"
                      autocomplete="off"
                      placeholder="Saisir un tag…"
                      @keydown="handleTagInputKeydown"
                    />
                  </div>
                  <div v-if="tagDraft.trim()" class="tag-suggestions" role="listbox" aria-label="Suggestions de tags">
                    <button
                      v-for="suggestion in tagSuggestions"
                      :key="suggestion"
                      type="button"
                      role="option"
                      class="tag-suggestion"
                      @click="addTag(suggestion)"
                    >
                      <span class="suggestion-plus">+</span>{{ suggestion }}
                      <span class="suggestion-hint">Tag existant</span>
                    </button>
                    <button v-if="canCreateTag" type="button" class="tag-suggestion tag-suggestion-create" @click="addTag()">
                      <span class="suggestion-plus">+</span>Créer « {{ tagDraft.trim() }} »
                    </button>
                    <span v-if="!tagSuggestions.length && !canCreateTag" class="suggestion-empty">Ce tag est déjà ajouté.</span>
                  </div>
                </div>
                <p class="tag-editor-hint">Choisissez une suggestion ou appuyez sur Entrée pour ajouter le tag.</p>
                <div class="tag-editor-actions">
                  <button type="button" class="button button-dark button-small" :disabled="busyAction === `tags-${file.id}`" @click="saveTags(file)">Enregistrer</button>
                  <button type="button" class="text-button" @click="editingId = null; editingTags = []; tagDraft = ''">Annuler</button>
                </div>
              </div>
              <div v-else class="tag-row">
                <span v-for="tag in file.tags" :key="tag" class="tag-chip">{{ tag }}</span>
                <span v-if="!file.tags.length" class="no-tags">Aucun tag</span>
              </div>
            </div>
            <div class="file-actions">
              <a class="icon-button" :href="file.openUrl" target="_blank" rel="noopener noreferrer" :aria-label="`Ouvrir ${file.name}`" title="Ouvrir le fichier">
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 3h7v7M10 14 21 3M19 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h6" /></svg>
              </a>
              <button class="icon-button" :aria-label="`Modifier les tags de ${file.name}`" title="Modifier les tags" @click="startEditing(file)">
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L8 18l-4 1 1-4Z" /></svg>
              </button>
              <button class="icon-button icon-danger" :aria-label="`Retirer ${file.name} de l’index`" title="Retirer de l’index" :disabled="busyAction === `remove-${file.id}`" @click="removeEntry(file)">
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 6h18M8 6V4h8v2m3 0-1 14H6L5 6m4 4v6m6-6v6" /></svg>
              </button>
            </div>
          </article>
        </div>
        <div v-else-if="!loading" class="empty-state">
          <div class="empty-icon" aria-hidden="true">⌕</div>
          <h3>{{ selectedSearchTags.length || extension ? 'Aucun résultat trouvé' : 'Votre bibliothèque est vide' }}</h3>
          <p>{{ selectedSearchTags.length || extension ? 'Essayez d’autres tags ou retirez certains filtres.' : 'Scannez le dossier pour découvrir les fichiers à indexer.' }}</p>
          <button v-if="!selectedSearchTags.length && !extension" class="button button-outline" :disabled="scanning" @click="scanFiles">
            {{ scanning ? 'Analyse…' : 'Scanner le dossier' }}
          </button>
        </div>
      </section>

      <section class="scan-panel">
        <div class="scan-heading">
          <div class="scan-icon" aria-hidden="true">
            <svg viewBox="0 0 24 24"><path d="M12 16V4m0 0L7 9m5-5 5 5M5 14v5a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-5" /></svg>
          </div>
          <div>
            <h2>Nouveaux fichiers</h2>
            <p>Les fichiers détectés dans votre dossier ne sont pas encore indexés.</p>
          </div>
        </div>
        <div v-if="newFiles.length" class="new-file-list">
          <label v-for="file in newFiles" :key="file.relativePath" class="new-file">
            <input :checked="selectedPaths.includes(file.relativePath)" type="checkbox" @change="togglePath(file.relativePath)" />
            <span class="new-file-name">{{ file.name }}</span>
            <span class="new-file-path">{{ file.relativePath }}</span>
          </label>
        </div>
        <div v-else class="scan-empty">{{ scanning ? 'Recherche des fichiers…' : 'Aucun nouveau fichier détecté. Lancez un scan pour vérifier.' }}</div>
        <div class="scan-footer">
          <span v-if="newFiles.length">{{ selectedCount }} sélectionné{{ selectedCount > 1 ? 's' : '' }} sur {{ newFiles.length }}</span>
          <span v-else></span>
          <div class="scan-actions">
            <button v-if="newFiles.length" class="text-button" @click="selectedPaths = newFiles.map((file) => file.relativePath)">Tout sélectionner</button>
            <button class="button button-outline button-small" :disabled="!selectedCount || busyAction !== ''" @click="indexSelected">
              {{ busyAction === 'index' ? 'Indexation…' : 'Indexer la sélection' }}
            </button>
            <button class="button button-green button-small" :disabled="busyAction !== ''" @click="indexEverything">
              {{ busyAction === 'all' ? 'Indexation…' : 'Tout indexer' }}
            </button>
          </div>
        </div>
      </section>

      <footer class="footer">
        <span>Documents organisés simplement.</span>
        <span>API locale <span class="footer-dot">·</span> Port 8080</span>
      </footer>
    </main>
  </div>
</template>
