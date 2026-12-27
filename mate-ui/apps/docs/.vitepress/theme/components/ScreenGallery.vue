<template>
  <div class="sg-wrap">
    <div
      class="sg-grid"
      :class="`sg-cols-${columns}`"
    >
      <figure
        v-for="(item, idx) in items"
        :key="item.src + idx"
        class="sg-card"
        @click="open(idx)"
      >
        <div class="sg-chrome">
          <span class="sg-dot r" />
          <span class="sg-dot y" />
          <span class="sg-dot g" />
          <span class="sg-chrome-title">{{ item.title }}</span>
          <span v-if="item.tag" class="sg-tag">{{ item.tag }}</span>
        </div>
        <div class="sg-media">
          <img
            :src="item.src"
            :alt="item.caption || item.title"
            loading="lazy"
            decoding="async"
          />
          <span class="sg-zoom">点击放大</span>
        </div>
        <figcaption v-if="item.caption" class="sg-caption">
          {{ item.caption }}
        </figcaption>
      </figure>
    </div>

    <ClientOnly>
      <Teleport to="body">
        <div
          v-if="activeIndex !== null && items[activeIndex]"
          class="sg-lightbox"
          role="dialog"
          aria-modal="true"
          @click.self="close"
        >
          <button
            type="button"
            class="sg-lb-close"
            aria-label="关闭预览"
            @click="close"
          >
            ×
          </button>
          <button
            v-if="items.length > 1"
            type="button"
            class="sg-lb-nav prev"
            aria-label="上一张"
            @click.stop="prev"
          >
            ‹
          </button>
          <div class="sg-lb-inner">
            <img
              :src="items[activeIndex].src"
              :alt="items[activeIndex].caption || items[activeIndex].title"
            />
            <div class="sg-lb-meta">
              <strong>{{ items[activeIndex].title }}</strong>
              <span v-if="items[activeIndex].caption">{{ items[activeIndex].caption }}</span>
              <span v-if="items.length > 1" class="sg-lb-count">{{ activeIndex + 1 }} / {{ items.length }}</span>
            </div>
          </div>
          <button
            v-if="items.length > 1"
            type="button"
            class="sg-lb-nav next"
            aria-label="下一张"
            @click.stop="next"
          >
            ›
          </button>
        </div>
      </Teleport>
    </ClientOnly>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'

export interface ScreenItem {
  src: string
  title: string
  caption?: string
  tag?: string
}

const props = withDefaults(
  defineProps<{
    items: ScreenItem[]
    columns?: 1 | 2 | 3
  }>(),
  {
    columns: 2,
  },
)

const activeIndex = ref<number | null>(null)

function open(idx: number) {
  activeIndex.value = idx
}

function close() {
  activeIndex.value = null
}

function prev() {
  if (activeIndex.value === null) return
  activeIndex.value = (activeIndex.value - 1 + props.items.length) % props.items.length
}

function next() {
  if (activeIndex.value === null) return
  activeIndex.value = (activeIndex.value + 1) % props.items.length
}

function onKeydown(e: KeyboardEvent) {
  if (activeIndex.value === null) return
  if (e.key === 'Escape') close()
  else if (e.key === 'ArrowLeft') prev()
  else if (e.key === 'ArrowRight') next()
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
})
</script>

<style scoped>
.sg-wrap {
  margin: 20px 0 28px;
}

.sg-grid {
  display: grid;
  gap: 16px;
}

.sg-cols-1 {
  grid-template-columns: 1fr;
}

.sg-cols-2 {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.sg-cols-3 {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

@media (max-width: 768px) {
  .sg-cols-2,
  .sg-cols-3 {
    grid-template-columns: 1fr;
  }
}

.sg-card {
  margin: 0;
  border-radius: 12px;
  border: 1px solid var(--vp-c-border);
  background: var(--vp-c-bg-elv);
  overflow: hidden;
  cursor: zoom-in;
  transition: border-color 0.2s ease, box-shadow 0.2s ease, transform 0.2s ease;
  box-shadow: var(--vp-shadow-1);
}

.sg-card:hover {
  border-color: var(--vp-c-brand-1);
  box-shadow: var(--vp-shadow-3);
  transform: translateY(-2px);
}

.sg-chrome {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  border-bottom: 1px solid var(--vp-c-divider);
  background: var(--vp-c-bg-alt);
}

.sg-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.sg-dot.r { background: #f04438; opacity: 0.75; }
.sg-dot.y { background: #f79009; opacity: 0.75; }
.sg-dot.g { background: #17b26a; opacity: 0.75; }

.sg-chrome-title {
  margin-left: 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--vp-c-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sg-tag {
  margin-left: auto;
  font-size: 11px;
  line-height: 1.4;
  padding: 1px 7px;
  border-radius: 999px;
  background: var(--vp-c-brand-soft);
  color: var(--vp-c-brand-1);
  white-space: nowrap;
}

.sg-media {
  position: relative;
  background: var(--vp-c-bg-soft);
  overflow: hidden;
}

.sg-media img {
  display: block;
  width: 100%;
  height: auto;
  aspect-ratio: 16 / 10;
  object-fit: cover;
  object-position: top left;
}

.sg-cols-1 .sg-media img {
  aspect-ratio: auto;
  max-height: 620px;
  object-fit: contain;
  background: var(--vp-c-bg-soft);
}

.sg-zoom {
  position: absolute;
  right: 10px;
  bottom: 10px;
  font-size: 11px;
  padding: 3px 9px;
  border-radius: 999px;
  background: rgba(16, 24, 40, 0.72);
  color: #fff;
  opacity: 0;
  transition: opacity 0.2s ease;
  pointer-events: none;
}

.sg-card:hover .sg-zoom {
  opacity: 1;
}

.sg-caption {
  padding: 10px 14px;
  font-size: 12.5px;
  line-height: 1.5;
  color: var(--vp-c-text-2);
  border-top: 1px solid var(--vp-c-divider);
}

.sg-lightbox {
  position: fixed;
  inset: 0;
  z-index: 9999;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 28px;
  background: rgba(9, 13, 22, 0.86);
  backdrop-filter: blur(6px);
}

.sg-lb-inner {
  max-width: min(1320px, 92vw);
  max-height: 90vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}

.sg-lb-inner img {
  max-width: 100%;
  max-height: 80vh;
  border-radius: 10px;
  box-shadow: 0 24px 60px rgba(0, 0, 0, 0.45);
  background: #fff;
}

.sg-lb-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 10px;
  font-size: 13px;
  color: rgba(255, 255, 255, 0.88);
}

.sg-lb-count {
  padding: 1px 8px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.16);
  font-size: 12px;
}

.sg-lb-close {
  position: fixed;
  top: 18px;
  right: 22px;
  width: 40px;
  height: 40px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.24);
  background: rgba(16, 24, 40, 0.65);
  color: #fff;
  font-size: 24px;
  line-height: 1;
  cursor: pointer;
}

.sg-lb-nav {
  position: fixed;
  top: 50%;
  transform: translateY(-50%);
  width: 44px;
  height: 44px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.24);
  background: rgba(16, 24, 40, 0.65);
  color: #fff;
  font-size: 28px;
  line-height: 1;
  cursor: pointer;
}

.sg-lb-nav.prev { left: 20px; }
.sg-lb-nav.next { right: 20px; }
</style>
