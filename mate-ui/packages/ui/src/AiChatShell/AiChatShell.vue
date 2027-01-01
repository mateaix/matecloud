<template>
  <div
    class="ai-shell"
    :class="{
      'is-dock-open': dockOpen,
      'is-dock-vertical': dockOrientation === 'vertical',
      'is-mobile-nav-open': mobileNavOpen,
    }"
  >
    <!-- Desktop left rail -->
    <aside
      v-if="!sidebarCollapsed"
      class="ai-shell__sidebar"
      :style="{ width: `${localSidebarWidth}px` }"
    >
      <slot name="sidebar" />
    </aside>

    <!-- Sidebar drag handle -->
    <div
      v-if="!sidebarCollapsed"
      class="ai-shell__resizer"
      role="separator"
      aria-orientation="vertical"
      aria-label="调整侧边栏宽度"
      @pointerdown="startResizeSidebar"
    />

    <!-- Stage: main column + split dock (horizontal row or vertical column) -->
    <div class="ai-shell__stage" :class="{ 'is-vertical': dockOrientation === 'vertical' }">
      <!-- Center main column -->
      <div class="ai-shell__main">
        <!-- Mobile compact top bar -->
        <div class="ai-shell__mobile-bar">
          <button
            type="button"
            class="ai-shell__icon-btn"
            aria-label="打开会话导航"
            @click="mobileNavOpen = true"
          >
            <Menu :size="16" />
          </button>
          <div class="ai-shell__mobile-brand">
            <slot name="brand">MateCloud</slot>
          </div>
          <slot name="mobile-actions" />
        </div>

        <slot name="header" />
        <div class="ai-shell__body">
          <slot />
        </div>
        <slot name="composer" />
      </div>

      <!-- Dock slot (horizontal right or vertical bottom) -->
      <div v-if="dockOpen" class="ai-shell__dock">
        <slot name="dock" />
      </div>
    </div>

    <!-- Mobile slide-out drawer for sidebar -->
    <Transition name="ai-drawer-fade">
      <div v-if="mobileNavOpen" class="ai-shell__backdrop" @click="mobileNavOpen = false">
        <aside class="ai-shell__mobile-drawer" role="dialog" aria-modal="true" aria-label="会话导航" @click.stop>
          <div class="ai-shell__mobile-drawer-head">
            <slot name="brand"><strong>导航</strong></slot>
            <button
              type="button"
              class="ai-shell__icon-btn"
              aria-label="关闭会话导航"
              @click="mobileNavOpen = false"
            >
              <X :size="16" />
            </button>
          </div>
          <div class="ai-shell__mobile-drawer-body">
            <slot name="sidebar" />
          </div>
        </aside>
      </div>
    </Transition>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Menu, X } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    sidebarWidth?: number
    sidebarMinWidth?: number
    sidebarMaxWidth?: number
    sidebarCollapsed?: boolean
    dockOpen?: boolean
    dockOrientation?: 'horizontal' | 'vertical'
  }>(),
  {
    sidebarWidth: 268,
    sidebarMinWidth: 220,
    sidebarMaxWidth: 420,
    sidebarCollapsed: false,
    dockOpen: false,
    dockOrientation: 'horizontal',
  },
)

const emit = defineEmits<{
  (e: 'update:sidebarWidth', width: number): void
}>()

const localSidebarWidth = ref(props.sidebarWidth)
const mobileNavOpen = ref(false)
let activeCleanup: (() => void) | null = null

watch(
  () => props.sidebarWidth,
  (val) => {
    localSidebarWidth.value = val
  },
)

function startResizeSidebar(e: PointerEvent) {
  if (e.button !== 0) return
  e.preventDefault()
  const startX = e.clientX
  const startW = localSidebarWidth.value

  const onMove = (ev: PointerEvent) => {
    const next = Math.max(
      props.sidebarMinWidth,
      Math.min(props.sidebarMaxWidth, startW + (ev.clientX - startX)),
    )
    localSidebarWidth.value = Math.round(next)
  }

  const onUp = () => {
    emit('update:sidebarWidth', localSidebarWidth.value)
    cleanup()
  }

  const cleanup = () => {
    window.removeEventListener('pointermove', onMove)
    window.removeEventListener('pointerup', onUp)
    window.removeEventListener('pointercancel', onUp)
    activeCleanup = null
  }

  activeCleanup?.()
  activeCleanup = cleanup
  window.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', onUp)
  window.addEventListener('pointercancel', onUp)
}

function onKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape' && mobileNavOpen.value) {
    mobileNavOpen.value = false
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  activeCleanup?.()
})

defineExpose({
  closeMobileNav: () => {
    mobileNavOpen.value = false
  },
})
</script>

<style scoped>
.ai-shell {
  position: relative;
  display: flex;
  flex-direction: row;
  width: 100%;
  height: 100%;
  min-height: 520px;
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius-lg);
  overflow: hidden;
  background: var(--mc-bg-elevated);
}

.ai-shell__sidebar {
  flex-shrink: 0;
  min-width: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: var(--mc-bg-soft);
  border-right: 1px solid var(--mc-divider-regular);
}

.ai-shell__resizer {
  width: 4px;
  margin-left: -2px;
  margin-right: -2px;
  cursor: col-resize;
  z-index: 4;
  background: transparent;
  transition: background 0.15s ease;
}

.ai-shell__resizer:hover {
  background: color-mix(in srgb, var(--mc-primary) 40%, transparent);
}

.ai-shell__stage {
  position: relative;
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: row;
}

.ai-shell__stage.is-vertical {
  flex-direction: column;
}

.ai-shell__main {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  background: var(--mc-bg-elevated);
}

.ai-shell__body {
  position: relative;
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.ai-shell__dock {
  display: flex;
  min-width: 0;
  min-height: 0;
  flex-shrink: 0;
}

.ai-shell__mobile-bar {
  display: none;
  height: 44px;
  padding: 0 10px;
  align-items: center;
  gap: 8px;
  border-bottom: 1px solid var(--mc-divider-regular);
  background: var(--mc-bg-elevated);
}

.ai-shell__mobile-brand {
  flex: 1;
  min-width: 0;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--mc-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-shell__icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius-sm);
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  cursor: pointer;
}

.ai-shell__icon-btn:hover {
  border-color: var(--mc-primary);
  color: var(--mc-primary);
}

.ai-shell__backdrop {
  position: fixed;
  inset: 0;
  z-index: 2000;
  background: color-mix(in srgb, var(--mc-text-primary) 35%, transparent);
  display: flex;
}

.ai-shell__mobile-drawer {
  width: min(300px, 84vw);
  height: 100%;
  background: var(--mc-bg-soft);
  border-right: 1px solid var(--mc-border);
  box-shadow: var(--mc-shadow-lg);
  display: flex;
  flex-direction: column;
}

.ai-shell__mobile-drawer-head {
  height: 46px;
  padding: 0 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--mc-divider-regular);
}

.ai-shell__mobile-drawer-body {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.ai-drawer-fade-enter-active,
.ai-drawer-fade-leave-active {
  transition: opacity 0.18s ease;
}

.ai-drawer-fade-enter-from,
.ai-drawer-fade-leave-to {
  opacity: 0;
}

@media (max-width: 960px) {
  .ai-shell__sidebar,
  .ai-shell__resizer {
    display: none;
  }

  .ai-shell__mobile-bar {
    display: flex;
  }
}
</style>
