<template>
  <article
    class="mate-catalog-card"
    :class="{ 'is-clickable': clickable, 'is-disabled': disabled }"
    @click="clickable && emit('click')"
  >
    <header class="mcc-header" :class="{ 'is-centered': !code }">
      <div class="mcc-icon">
        <slot name="icon" />
      </div>
      <div class="mcc-title-block">
        <div class="mcc-title-row">
          <h3 class="mcc-title" :title="title">{{ title }}</h3>
          <slot name="status" />
        </div>
        <div v-if="code" class="mcc-id-row">
          <code class="mcc-code">{{ code }}</code>
          <MateCopyButton :content="code" :size="13" />
        </div>
      </div>
      <div class="mcc-header-actions" @click.stop>
        <slot name="header-actions" />
      </div>
    </header>

    <p
      v-if="description"
      class="mcc-desc"
      :class="{ 'is-compact': compact, 'has-body': Boolean($slots.body) }"
      :title="description"
    >
      {{ description }}
    </p>

    <div v-if="$slots.body" class="mcc-body">
      <slot name="body" />
    </div>

    <footer class="mcc-footer" @click.stop>
      <div class="mcc-footer-left">
        <slot name="footer-left" />
      </div>
      <div class="mcc-footer-right">
        <slot name="footer-right" />
      </div>
    </footer>
  </article>
</template>

<script setup lang="ts">
import MateCopyButton from '../MateCopyButton/MateCopyButton.vue'

withDefaults(defineProps<{
  title: string
  code?: string
  description?: string
  compact?: boolean
  clickable?: boolean
  disabled?: boolean
}>(), {
  compact: false,
  clickable: false,
  disabled: false,
})

const emit = defineEmits<{
  (e: 'click'): void
}>()
</script>

<style scoped>
.mate-catalog-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  background: var(--mc-bg-elevated, #ffffff);
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 12px;
  overflow: hidden;
  transition: border-color 0.18s ease, box-shadow 0.18s ease, transform 0.18s ease;
}

.mate-catalog-card:hover {
  border-color: var(--mc-primary-light-3, #84adff);
  box-shadow: var(--mc-shadow-md, 0 4px 8px -2px rgba(16, 24, 40, 0.06));
}

.mate-catalog-card.is-clickable { cursor: pointer; }
.mate-catalog-card.is-disabled { opacity: 0.72; }

.mcc-header {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 18px 18px 0;
}

.mcc-header.is-centered { align-items: center; }

.mcc-icon {
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
  color: var(--mc-primary, #155aef);
}

.mcc-title-block {
  flex: 1;
  min-width: 0;
}

.mcc-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.mcc-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  line-height: 22px;
  color: var(--mc-text-primary, #0f172a);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mcc-id-row {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-top: 2px;
}

.mcc-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 11px;
  color: var(--mc-text-muted, #64748b);
}

.mcc-header-actions {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 6px;
}

.mcc-desc {
  margin: 10px 18px 14px;
  font-size: 13px;
  line-height: 1.5;
  color: var(--mc-text-secondary, #354052);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  word-break: break-word;
}

.mcc-desc.has-body {
  margin-bottom: 0;
}

.mcc-desc.is-compact {
  margin-top: 8px;
}

.mcc-body {
  padding: 10px 18px 14px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.mcc-footer {
  margin-top: auto;
  min-height: 44px;
  padding: 9px 16px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  row-gap: 6px;
  column-gap: 10px;
  background: var(--mc-bg-soft, #f9fafb);
  border-top: 1px solid var(--mc-border, #eaecf0);
}

.mcc-footer-left {
  display: flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
  flex-shrink: 0;
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
}

.mcc-footer-right {
  margin-left: auto;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
}

.mcc-footer-right :deep(.el-button + .el-button) {
  margin-left: 0;
}
</style>
