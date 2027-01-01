import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  clampDockSize,
  closeDockTab,
  createDockState,
  hydrateDockPrefs,
  openOrFocusDockTab,
  serializeDockPrefs,
  setDockOrientation,
  toggleDockMaximize,
} from '../dockState.ts'

describe('dockState', () => {
  it('opens, deduplicates, focuses fallback tab on close and closes dock when empty', () => {
    let s = createDockState()
    s = openOrFocusDockTab(s, { id: 'files', kind: 'files', title: '文件' })
    s = openOrFocusDockTab(s, { id: 'terminal', kind: 'terminal', title: '终端' })
    assert.equal(s.open, true)
    assert.equal(s.tabs.length, 2)
    assert.equal(s.activeTabId, 'terminal')

    // Re-open existing tab focuses & updates title without duplicating
    s = openOrFocusDockTab(s, { id: 'files', kind: 'files', title: '文件树' })
    assert.equal(s.tabs.length, 2)
    assert.equal(s.activeTabId, 'files')
    assert.equal(s.tabs[0].title, '文件树')

    s = closeDockTab(s, 'files')
    assert.equal(s.activeTabId, 'terminal')

    s = closeDockTab(s, 'terminal')
    assert.equal(s.open, false)
    assert.equal(s.tabs.length, 0)
  })

  it('clamps sizes, handles orientation/maximize and persists prefs safely', () => {
    assert.equal(clampDockSize('horizontal', 100, 1200), 300)
    assert.equal(clampDockSize('horizontal', 1100, 1200), 860)
    assert.equal(clampDockSize('vertical', 50, 800), 200)

    let s = createDockState()
    s = openOrFocusDockTab(s, { id: 'artifact', kind: 'artifact', title: '产物' })
    s = toggleDockMaximize(s)
    assert.equal(s.maximized, true)
    s = setDockOrientation(s, 'vertical')
    assert.equal(s.orientation, 'vertical')
    assert.equal(s.maximized, false)

    const saved = serializeDockPrefs({ ...s, widthPx: 500, heightPx: 340 })
    const restored = hydrateDockPrefs(saved)
    assert.equal(restored.orientation, 'vertical')
    assert.equal(restored.widthPx, 500)
    assert.equal(restored.heightPx, 340)
    assert.deepEqual(hydrateDockPrefs('not-json'), {})
  })
})
