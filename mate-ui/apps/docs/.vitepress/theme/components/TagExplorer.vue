<template>
  <div class="mc-tag-explorer">
    <div class="mc-tag-bar" role="tablist" aria-label="文档标签筛选">
      <button
        type="button"
        role="tab"
        class="mc-tag-pill"
        :class="{ active: activeTag === '' }"
        :aria-selected="activeTag === ''"
        @click="selectTag('')"
      >
        <span>全部</span>
        <span class="mc-tag-count">{{ allDocs.length }}</span>
      </button>
      <button
        v-for="item in tagCounts"
        :key="item.name"
        type="button"
        role="tab"
        class="mc-tag-pill"
        :class="{ active: activeTag === item.name }"
        :aria-selected="activeTag === item.name"
        @click="selectTag(item.name)"
      >
        <span># {{ item.name }}</span>
        <span class="mc-tag-count">{{ item.count }}</span>
      </button>
    </div>

    <div class="mc-tag-summary">
      <span v-if="activeTag">
        当前筛选：<strong># {{ activeTag }}</strong> · 共 {{ filteredDocs.length }} 篇文档
      </span>
      <span v-else>
        共收录 <strong>{{ tagCounts.length }}</strong> 个主题标签 · <strong>{{ allDocs.length }}</strong> 篇精选文档
      </span>
      <button v-if="activeTag" type="button" class="mc-tag-clear" @click="selectTag('')">
        清除筛选 ×
      </button>
    </div>

    <div v-if="filteredDocs.length > 0" class="mc-tag-results">
      <article v-for="doc in filteredDocs" :key="doc.url" class="mc-tag-row">
        <div class="mc-tag-row-meta">
          <span class="mc-tag-sec">// {{ doc.section }}</span>
          <div class="mc-tag-row-chips">
            <button
              v-for="t in doc.tags"
              :key="t"
              type="button"
              class="mc-mini-chip"
              :class="{ active: activeTag === t }"
              @click="selectTag(t)"
            >
              # {{ t }}
            </button>
          </div>
        </div>
        <a :href="doc.url" class="mc-tag-row-title">{{ doc.title }}</a>
        <p v-if="doc.description" class="mc-tag-row-desc">{{ doc.description }}</p>
      </article>
    </div>

    <p v-else class="mc-tag-empty">未找到匹配标签「{{ activeTag }}」的文档。</p>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { data as tagsData } from '../../data/tags.data'

const allDocs = tagsData.docs
const tagCounts = tagsData.tagCounts
const activeTag = ref('')

const filteredDocs = computed(() => {
  if (!activeTag.value) return allDocs
  return allDocs.filter((doc) => doc.tags.includes(activeTag.value))
})

function selectTag(tag: string) {
  activeTag.value = tag
  if (typeof window === 'undefined') return
  const url = new URL(window.location.href)
  if (tag) {
    url.searchParams.set('tag', tag)
  } else {
    url.searchParams.delete('tag')
  }
  window.history.replaceState({}, '', url.toString())
}

onMounted(() => {
  const params = new URLSearchParams(window.location.search)
  const initial = params.get('tag')
  if (initial && tagCounts.some((t) => t.name === initial)) {
    activeTag.value = initial
  }
})
</script>

<style scoped>
.mc-tag-explorer {
  margin-top: 22px;
}

.mc-tag-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--vp-c-divider);
}

.mc-tag-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 11px;
  border-radius: 4px;
  border: 1px solid var(--vp-c-border);
  background: var(--vp-c-bg-alt);
  color: var(--vp-c-text-2);
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  transition: border-color 0.14s ease, color 0.14s ease, background-color 0.14s ease;
}

.mc-tag-pill:hover {
  border-color: var(--vp-c-brand-1);
  color: var(--vp-c-brand-1);
}

.mc-tag-pill.active {
  border-color: var(--vp-c-brand-1);
  background: var(--vp-c-brand-1);
  color: #fff;
}

.mc-tag-count {
  font-family: var(--vp-font-family-mono);
  font-size: 11px;
  opacity: 0.72;
}

.mc-tag-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 0 6px;
  font-size: 13px;
  color: var(--vp-c-text-2);
}

.mc-tag-clear {
  border: none;
  background: transparent;
  color: var(--vp-c-brand-1);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
}

.mc-tag-clear:hover {
  text-decoration: underline;
}

.mc-tag-results {
  display: flex;
  flex-direction: column;
}

.mc-tag-row {
  padding: 18px 0;
  border-bottom: 1px solid var(--vp-c-divider);
}

.mc-tag-row-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
}

.mc-tag-sec {
  font-family: var(--vp-font-family-mono);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.06em;
  color: var(--vp-c-text-3);
}

.mc-tag-row-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.mc-mini-chip {
  padding: 1px 7px;
  border-radius: 3px;
  border: 1px solid var(--vp-c-border);
  background: transparent;
  color: var(--vp-c-text-2);
  font-family: var(--vp-font-family-mono);
  font-size: 11px;
  cursor: pointer;
  transition: border-color 0.14s ease, color 0.14s ease;
}

.mc-mini-chip:hover,
.mc-mini-chip.active {
  border-color: var(--vp-c-brand-1);
  color: var(--vp-c-brand-1);
}

.mc-tag-row-title {
  display: inline-block;
  font-size: 17px;
  font-weight: 700;
  line-height: 1.38;
  color: var(--vp-c-text-1);
  border-bottom: none !important;
  margin-bottom: 4px;
}

.mc-tag-row-title:hover {
  color: var(--vp-c-brand-1);
}

.mc-tag-row-desc {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--vp-c-text-2);
}

.mc-tag-empty {
  padding: 28px 0;
  color: var(--vp-c-text-3);
  font-size: 14px;
}
</style>
