import { computed, ref } from 'vue'
import {
  clampDockSize,
  closeDockTab,
  createDockState,
  hydrateDockPrefs,
  openOrFocusDockTab,
  selectDockTab,
  serializeDockPrefs,
  setDockOrientation,
  toggleDockMaximize,
  type DockSplitOrientation,
  type DockTabItem,
  type DockTabKind,
  type DockWorkspaceState,
} from './dockState'

const DEFAULT_TAB_TITLES: Record<DockTabKind, string> = {
  artifact: '产物预览',
  files: '文件 & Diff',
  terminal: '沙箱终端',
  handoff: '人工接管',
  trajectory: '执行轨迹',
}

export function useChatDock(storageKey = 'mate_chat_dock_prefs') {
  function readPrefs() {
    if (typeof localStorage === 'undefined') return {}
    try {
      return hydrateDockPrefs(localStorage.getItem(storageKey))
    } catch {
      return {}
    }
  }

  const state = ref<DockWorkspaceState>(createDockState(readPrefs()))

  function savePrefs() {
    if (typeof localStorage === 'undefined') return
    try {
      localStorage.setItem(storageKey, serializeDockPrefs(state.value))
    } catch {
      // Ignore storage errors
    }
  }

  const isOpen = computed(() => state.value.open)
  const tabs = computed(() => state.value.tabs)
  const activeTabId = computed(() => state.value.activeTabId)
  const activeTab = computed(() =>
    state.value.tabs.find((t) => t.id === state.value.activeTabId) ?? null,
  )
  const orientation = computed(() => state.value.orientation)
  const widthPx = computed(() => state.value.widthPx)
  const heightPx = computed(() => state.value.heightPx)
  const maximized = computed(() => state.value.maximized)

  function openTab(tab: DockTabItem) {
    state.value = openOrFocusDockTab(state.value, tab)
  }

  function openKind(kind: DockTabKind, payload?: Record<string, unknown>, title?: string) {
    openTab({
      id: kind,
      kind,
      title: title || DEFAULT_TAB_TITLES[kind],
      closable: true,
      payload,
    })
  }

  function openArtifact(stepId: string, title = '产物预览', payload?: Record<string, unknown>) {
    openTab({
      id: 'artifact',
      kind: 'artifact',
      title,
      closable: true,
      payload: { stepId, ...(payload || {}) },
    })
  }

  function openFiles(filePath?: string) {
    openKind('files', filePath ? { filePath } : undefined)
  }

  function openTerminal() {
    openKind('terminal')
  }

  function openHandoff() {
    openKind('handoff')
  }

  function openTrajectory(stepId?: string) {
    openKind('trajectory', stepId ? { stepId } : undefined)
  }

  function closeTab(tabId: string) {
    state.value = closeDockTab(state.value, tabId)
  }

  function selectTab(tabId: string) {
    state.value = selectDockTab(state.value, tabId)
  }

  function closeDock() {
    state.value = { ...state.value, open: false, maximized: false }
  }

  function toggleDock(defaultKind: DockTabKind = 'artifact') {
    if (state.value.open) {
      closeDock()
      return
    }
    if (state.value.tabs.length > 0) {
      state.value = { ...state.value, open: true }
    } else {
      openKind(defaultKind)
    }
  }

  function setOrientation(next: DockSplitOrientation) {
    state.value = setDockOrientation(state.value, next)
    savePrefs()
  }

  function commitSize(axis: DockSplitOrientation, px: number, containerPx?: number) {
    const clamped = clampDockSize(axis, px, containerPx)
    state.value = axis === 'horizontal'
      ? { ...state.value, widthPx: clamped }
      : { ...state.value, heightPx: clamped }
    savePrefs()
  }

  function toggleMaximize() {
    state.value = toggleDockMaximize(state.value)
  }

  return {
    state,
    isOpen,
    tabs,
    activeTabId,
    activeTab,
    orientation,
    widthPx,
    heightPx,
    maximized,
    openTab,
    openKind,
    openArtifact,
    openFiles,
    openTerminal,
    openHandoff,
    openTrajectory,
    closeTab,
    selectTab,
    closeDock,
    toggleDock,
    setOrientation,
    commitSize,
    toggleMaximize,
  }
}
