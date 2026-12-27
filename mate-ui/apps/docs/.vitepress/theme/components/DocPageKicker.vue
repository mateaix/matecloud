<template>
  <div v-if="kicker || pageTags.length" class="mc-doc-header-meta">
    <div v-if="kicker" class="mc-doc-kicker" aria-hidden="true">
      <span class="mc-doc-kicker-dot" />
      <span class="mc-doc-kicker-text">{{ kicker }}</span>
      <i class="mc-doc-kicker-rule" />
    </div>
    <div v-if="pageTags.length" class="mc-doc-tags" aria-label="文档标签">
      <a
        v-for="tag in pageTags"
        :key="tag"
        :href="`/guide/tags?tag=${encodeURIComponent(tag)}`"
        class="mc-doc-tag"
      >
        # {{ tag }}
      </a>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useData, useRoute } from 'vitepress'

const ECO_PAGES = new Set([
  'ecosystem',
  'skydive-freefall-alternative',
  'enterprise-agent-architecture',
])

const SECTION_MAP: Record<string, string> = {
  guide: '// GUIDE · 开发指南',
  agent: '// AGENT · 智能体平台',
  architecture: '// ARCHITECTURE · 架构设计',
  starters: '// STARTERS · STARTER 指南',
  cli: '// CLI · 命令行工具',
  frontend: '// FRONTEND · 前端开发',
  ai: '// AI · AI STARTER 集成',
  deploy: '// DEPLOY · 部署运维',
}

const route = useRoute()
const { frontmatter } = useData()

const isSpecialLayout = computed(
  () => frontmatter.value.layout === 'home' || frontmatter.value.layout === 'page',
)

const kicker = computed(() => {
  if (isSpecialLayout.value) return ''
  const clean = route.path.replace(/^\/+|\/+$/g, '').replace(/\.html$/, '')
  if (!clean) return ''
  const [section, slug] = clean.split('/')
  if (section === 'guide' && slug && ECO_PAGES.has(slug)) {
    return '// ECOSYSTEM · 生态与商业版'
  }
  return SECTION_MAP[section] || ''
})

const pageTags = computed(() => {
  if (isSpecialLayout.value) return []
  const raw = frontmatter.value.tags
  if (!Array.isArray(raw)) return []
  return raw.filter((t): t is string => typeof t === 'string' && t.trim().length > 0).map((t) => t.trim())
})
</script>
