<template>
  <aside
    class="ai-dock"
    :class="[
      `is-${orientation}`,
      { 'is-maximized': maximized, 'is-resizing': resizing },
    ]"
    :style="dockStyle"
    role="complementary"
    aria-label="工作区多页签 Dock"
  >
    <!-- Drag handle -->
    <div
      v-if="!maximized"
      class="ai-dock__resizer"
      :class="`is-${orientation}`"
      role="separator"
      :aria-orientation="orientation === 'horizontal' ? 'vertical' : 'horizontal'"
      aria-label="调整 Dock 尺寸"
      @pointerdown="startResize"
    />

    <!-- Header with tabs + add-tab + split/maximize/close -->
    <header class="ai-dock__head">
      <div class="ai-dock__tabs" role="tablist" aria-label="Dock 页签">
        <div
          v-for="tab in tabs"
          :key="tab.id"
          class="ai-dock__tab"
          :class="{ 'is-active': activeTabId === tab.id }"
          role="tab"
          tabindex="0"
          :aria-selected="activeTabId === tab.id"
          @click="emit('select-tab', tab.id)"
          @keydown.enter.prevent="emit('select-tab', tab.id)"
        >
          <span class="ai-dock__tab-label">{{ tab.title }}</span>
          <button
            v-if="tab.closable !== false"
            type="button"
            class="ai-dock__tab-close"
            :aria-label="`关闭页签 ${tab.title}`"
            @click.stop="emit('close-tab', tab.id)"
          >
            <X :size="11" />
          </button>
        </div>

        <el-dropdown
          v-if="addTabOptions.length"
          trigger="click"
          @command="(cmd: string) => emit('add-tab', cmd)"
        >
          <button type="button" class="ai-dock__add" aria-label="新增 Dock 页签" title="新增页签">
            <Plus :size="13" />
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-for="opt in addTabOptions" :key="opt.kind" :command="opt.kind">
                {{ opt.label }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>

      <div class="ai-dock__controls">
        <button
          type="button"
          class="ai-dock__ctrl"
          :title="orientation === 'horizontal' ? '切换为上下分屏' : '切换为左右分屏'"
          :aria-label="orientation === 'horizontal' ? '切换为上下分屏' : '切换为左右分屏'"
          @click="emit('update:orientation', orientation === 'horizontal' ? 'vertical' : 'horizontal')"
        >
          <Rows2 v-if="orientation === 'horizontal'" :size="13" />
          <Columns2 v-else :size="13" />
        </button>

        <button
          v-if="allowMaximize"
          type="button"
          class="ai-dock__ctrl"
          :title="maximized ? '还原大小' : '最大化 Dock'"
          :aria-label="maximized ? '还原 Dock 大小' : '最大化 Dock'"
          @click="emit('toggle-maximize')"
        >
          <Minimize2 v-if="maximized" :size="13" />
          <Maximize2 v-else :size="13" />
        </button>

        <button
          type="button"
          class="ai-dock__ctrl"
          title="关闭 Dock"
          aria-label="关闭 Dock"
          @click="emit('close')"
        >
          <X :size="14" />
        </button>
      </div>
    </header>

    <!-- Keep-alive panes: v-show keeps terminal logs / scroll position intact -->
    <div class="ai-dock__body">
      <div
        v-for="tab in tabs"
        v-show="activeTabId === tab.id"
        :key="tab.id"
        class="ai-dock__pane"
        role="tabpanel"
      >
        <slot name="pane" :tab="tab" :active="activeTabId === tab.id" />
      </div>

      <div v-if="!tabs.length" class="ai-dock__empty">
        <slot name="empty">点击「+」添加产物、文件 Diff、终端、人工接管或执行轨迹页签。</slot>
      </div>
    </div>
  </aside>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { Columns2, Maximize2, Minimize2, Plus, Rows2, X } from 'lucide-vue-next'

export interface AiDockTab {
  id: string
  kind: string
  title: string
  closable?: boolean
  payload?: Record<string, unknown>
}

export interface AiDockAddOption {
  kind: string
  label: string
}

const props = withDefaults(
  defineProps<{
    tabs: AiDockTab[]
    activeTabId: string | null
    orientation?: 'horizontal' | 'vertical'
    widthPx?: number
    heightPx?: number
    maximized?: boolean
    allowMaximize?: boolean
    addTabOptions?: AiDockAddOption[]
  }>(),
  {
    orientation: 'horizontal',
    widthPx: 420,
    heightPx: 300,
    maximized: false,
    allowMaximize: true,
    addTabOptions: () => [],
  },
)

const emit = defineEmits<{
  (e: 'select-tab', tabId: string): void
  (e: 'close-tab', tabId: string): void
  (e: 'add-tab', kind: string): void
  (e: 'update:orientation', orientation: 'horizontal' | 'vertical'): void
  (e: 'commit-size', axis: 'horizontal' | 'vertical', px: number): void
  (e: 'toggle-maximize'): void
  (e: 'close'): void
}>()

const liveWidth = ref(props.widthPx)
const liveHeight = ref(props.heightPx)
const resizing = ref(false)
let cleanupResize: (() => void) | null = null

watch(() => props.widthPx, (val) => {
  if (!resizing.value) liveWidth.value = val
})
watch(() => props.heightPx, (val) => {
  if (!resizing.value) liveHeight.value = val
})

const dockStyle = computed(() => {
  if (props.maximized) return undefined
  if (props.orientation === 'horizontal') {
    return { width: `${liveWidth.value}px`, maxWidth: '72vw' }
  }
  return { height: `${liveHeight.value}px`, maxHeight: '60vh' }
})

function startResize(e: PointerEvent) {
  if (e.button !== 0 || props.maximized) return
  e.preventDefault()
  resizing.value = true
  const startX = e.clientX
  const startY = e.clientY
  const initW = liveWidth.value
  const initH = liveHeight.value
  const axis = props.orientation

  const onMove = (ev: PointerEvent) => {
    if (axis === 'horizontal') {
      const next = Math.max(300, Math.min(780, initW + (startX - ev.clientX)))
      liveWidth.value = Math.round(next)
    } else {
      const next = Math.max(200, Math.min(540, initH + (startY - ev.clientY)))
      liveHeight.value = Math.round(next)
    }
  }

  const onUp = () => {
    resizing.value = false
    emit('commit-size', axis, axis === 'horizontal' ? liveWidth.value : liveHeight.value)
    cleanup()
  }

  const cleanup = () => {
    window.removeEventListener('pointermove', onMove)
    window.removeEventListener('pointerup', onUp)
    window.removeEventListener('pointercancel', onUp)
    cleanupResize = null
  }

  cleanupResize?.()
  cleanupResize = cleanup
  window.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', onUp)
  window.addEventListener('pointercancel', onUp)
}

onBeforeUnmount(() => {
  cleanupResize?.()
})
</script>

<style scoped>
.ai-dock {
  position: relative;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  flex-shrink: 0;
  background: var(--mc-bg-elevated);
  border-left: 1px solid var(--mc-divider-regular);
}

.ai-dock.is-vertical {
  width: 100%;
  border-left: none;
  border-top: 1px solid var(--mc-divider-regular);
}

.ai-dock.is-maximized {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  max-width: none;
  max-height: none;
  z-index: 30;
  border-left: none;
}

.ai-dock__resizer {
  position: absolute;
  z-index: 12;
  background: transparent;
  transition: background 0.15s ease;
}

.ai-dock__resizer.is-horizontal {
  top: 0;
  bottom: 0;
  left: -3px;
  width: 6px;
  cursor: col-resize;
}

.ai-dock__resizer.is-vertical {
  left: 0;
  right: 0;
  top: -3px;
  height: 6px;
  cursor: row-resize;
}

.ai-dock__resizer:hover,
.ai-dock.is-resizing .ai-dock__resizer {
  background: color-mix(in srgb, var(--mc-primary) 42%, transparent);
}

.ai-dock__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  min-height: 40px;
  padding: 0 8px 0 6px;
  border-bottom: 1px solid var(--mc-divider-regular);
  background: var(--mc-bg-soft);
}

.ai-dock__tabs {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 3px;
  overflow-x: auto;
  padding: 4px 0;
}

.ai-dock__tab {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 8px;
  border-radius: var(--mc-radius-sm);
  border: 1px solid transparent;
  font-size: 12px;
  color: var(--mc-text-secondary);
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
}

.ai-dock__tab:hover {
  background: var(--mc-state-hover);
  color: var(--mc-text-primary);
}

.ai-dock__tab.is-active {
  background: var(--mc-bg-elevated);
  border-color: var(--mc-border);
  color: var(--mc-primary);
  font-weight: 600;
  box-shadow: var(--mc-shadow);
}

.ai-dock__tab-close {
  border: none;
  background: transparent;
  color: var(--mc-text-muted);
  cursor: pointer;
  padding: 1px;
  display: inline-flex;
  border-radius: 3px;
}

.ai-dock__tab-close:hover {
  background: var(--mc-state-active);
  color: var(--mc-danger);
}

.ai-dock__add {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: 1px dashed var(--mc-border-hover);
  background: transparent;
  color: var(--mc-text-muted);
  border-radius: var(--mc-radius-sm);
  cursor: pointer;
  flex-shrink: 0;
}

.ai-dock__add:hover {
  border-color: var(--mc-primary);
  color: var(--mc-primary);
}

.ai-dock__controls {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.ai-dock__ctrl {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border: none;
  border-radius: var(--mc-radius-sm);
  background: transparent;
  color: var(--mc-text-muted);
  cursor: pointer;
}

.ai-dock__ctrl:hover {
  background: var(--mc-state-hover);
  color: var(--mc-text-primary);
}

.ai-dock__ctrl:focus-visible,
.ai-dock__tab:focus-visible,
.ai-dock__add:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: -1px;
}

.ai-dock__body {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.ai-dock__pane {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 12px 14px;
}

.ai-dock__empty {
  padding: 24px 16px;
  font-size: 12.5px;
  color: var(--mc-text-muted);
  text-align: center;
  line-height: 1.6;
}
</style>
