export type DockTabKind = 'artifact' | 'files' | 'terminal' | 'handoff' | 'trajectory'
export type DockSplitOrientation = 'horizontal' | 'vertical'

export interface DockTabItem {
  id: string
  kind: DockTabKind
  title: string
  closable?: boolean
  payload?: Record<string, unknown>
}

export interface DockPrefs {
  orientation: DockSplitOrientation
  widthPx: number
  heightPx: number
}

export interface DockWorkspaceState {
  open: boolean
  tabs: DockTabItem[]
  activeTabId: string | null
  orientation: DockSplitOrientation
  widthPx: number
  heightPx: number
  maximized: boolean
}

export const DEFAULT_DOCK_WIDTH_PX = 420
export const DEFAULT_DOCK_HEIGHT_PX = 320
export const DOCK_MIN_WIDTH_PX = 300
export const DOCK_MIN_HEIGHT_PX = 200
export const CHAT_MIN_MAIN_PX = 340

export function createDockState(prefs?: Partial<DockPrefs>): DockWorkspaceState {
  return {
    open: false,
    tabs: [],
    activeTabId: null,
    orientation: prefs?.orientation === 'vertical' ? 'vertical' : 'horizontal',
    widthPx: clampDockSize('horizontal', prefs?.widthPx ?? DEFAULT_DOCK_WIDTH_PX),
    heightPx: clampDockSize('vertical', prefs?.heightPx ?? DEFAULT_DOCK_HEIGHT_PX),
    maximized: false,
  }
}

export function clampDockSize(
  orientation: DockSplitOrientation,
  px: number,
  containerPx?: number,
): number {
  const safePx = Number.isFinite(px)
    ? Math.round(px)
    : orientation === 'horizontal'
      ? DEFAULT_DOCK_WIDTH_PX
      : DEFAULT_DOCK_HEIGHT_PX
  const minPx = orientation === 'horizontal' ? DOCK_MIN_WIDTH_PX : DOCK_MIN_HEIGHT_PX
  const defaultMax = orientation === 'horizontal' ? 760 : 540
  const maxPx = containerPx && containerPx > 0
    ? Math.max(minPx, Math.min(Math.round(containerPx * 0.72), containerPx - CHAT_MIN_MAIN_PX))
    : defaultMax
  return Math.max(minPx, Math.min(maxPx, safePx))
}

export function openOrFocusDockTab(
  state: DockWorkspaceState,
  tab: DockTabItem,
): DockWorkspaceState {
  const existingIdx = state.tabs.findIndex((t) => t.id === tab.id)
  if (existingIdx >= 0) {
    const nextTabs = [...state.tabs]
    nextTabs[existingIdx] = { ...nextTabs[existingIdx], ...tab }
    return {
      ...state,
      open: true,
      tabs: nextTabs,
      activeTabId: tab.id,
    }
  }
  return {
    ...state,
    open: true,
    tabs: [...state.tabs, { closable: true, ...tab }],
    activeTabId: tab.id,
  }
}

export function closeDockTab(
  state: DockWorkspaceState,
  tabId: string,
): DockWorkspaceState {
  const idx = state.tabs.findIndex((t) => t.id === tabId)
  if (idx < 0) return state
  const nextTabs = state.tabs.filter((t) => t.id !== tabId)
  if (nextTabs.length === 0) {
    return {
      ...state,
      open: false,
      tabs: [],
      activeTabId: null,
      maximized: false,
    }
  }
  let nextActive = state.activeTabId
  if (state.activeTabId === tabId) {
    const fallback = nextTabs[Math.min(idx, nextTabs.length - 1)]
    nextActive = fallback ? fallback.id : null
  }
  return {
    ...state,
    tabs: nextTabs,
    activeTabId: nextActive,
  }
}

export function selectDockTab(
  state: DockWorkspaceState,
  tabId: string,
): DockWorkspaceState {
  if (!state.tabs.some((t) => t.id === tabId)) return state
  return {
    ...state,
    open: true,
    activeTabId: tabId,
  }
}

export function setDockOrientation(
  state: DockWorkspaceState,
  orientation: DockSplitOrientation,
): DockWorkspaceState {
  return {
    ...state,
    orientation,
    maximized: orientation === 'vertical' ? false : state.maximized,
  }
}

export function toggleDockMaximize(state: DockWorkspaceState): DockWorkspaceState {
  if (!state.open) return state
  return {
    ...state,
    maximized: !state.maximized,
  }
}

export function serializeDockPrefs(state: DockWorkspaceState): string {
  const prefs: DockPrefs = {
    orientation: state.orientation,
    widthPx: state.widthPx,
    heightPx: state.heightPx,
  }
  return JSON.stringify(prefs)
}

export function hydrateDockPrefs(raw: string | null): Partial<DockPrefs> {
  if (!raw) return {}
  try {
    const parsed = JSON.parse(raw) as Partial<DockPrefs>
    const out: Partial<DockPrefs> = {}
    if (parsed.orientation === 'horizontal' || parsed.orientation === 'vertical') {
      out.orientation = parsed.orientation
    }
    if (typeof parsed.widthPx === 'number' && Number.isFinite(parsed.widthPx)) {
      out.widthPx = clampDockSize('horizontal', parsed.widthPx)
    }
    if (typeof parsed.heightPx === 'number' && Number.isFinite(parsed.heightPx)) {
      out.heightPx = clampDockSize('vertical', parsed.heightPx)
    }
    return out
  } catch {
    return {}
  }
}
