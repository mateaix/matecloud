import { createContentLoader } from 'vitepress'

export interface TaggedDoc {
  url: string
  title: string
  description: string
  tags: string[]
  section: string
}

export interface TagCount {
  name: string
  count: number
}

export interface TagsData {
  docs: TaggedDoc[]
  tagCounts: TagCount[]
}

const SECTION_NAMES: Record<string, string> = {
  guide: '指南',
  agent: '智能体平台',
  architecture: '架构设计',
  starters: 'Starters',
  cli: 'CLI 工具',
  frontend: '前端开发',
  ai: 'AI Starter',
  deploy: '部署运维',
}

declare const data: TagsData
export { data }

export default createContentLoader('**/*.md', {
  transform(rawData): TagsData {
    const docs: TaggedDoc[] = []
    const counts = new Map<string, number>()

    for (const page of rawData) {
      if (page.url === '/' || page.url === '/guide/tags' || page.url === '/guide/tags.html') {
        continue
      }
      const rawTags = page.frontmatter?.tags
      if (!Array.isArray(rawTags) || rawTags.length === 0) {
        continue
      }
      const tags = rawTags
        .filter((t): t is string => typeof t === 'string' && t.trim().length > 0)
        .map((t) => t.trim())
      if (tags.length === 0) continue

      const seg = page.url.split('/').filter(Boolean)[0] || 'guide'
      const cleanUrl = page.url.replace(/\.html$/, '')
      const title =
        typeof page.frontmatter?.title === 'string' && page.frontmatter.title.trim()
          ? page.frontmatter.title.trim()
          : cleanUrl
      const description =
        typeof page.frontmatter?.description === 'string'
          ? page.frontmatter.description.trim()
          : ''

      for (const tag of tags) {
        counts.set(tag, (counts.get(tag) || 0) + 1)
      }

      docs.push({
        url: cleanUrl,
        title,
        description,
        tags,
        section: SECTION_NAMES[seg] || seg.toUpperCase(),
      })
    }

    docs.sort((a, b) => a.url.localeCompare(b.url))
    const tagCounts = Array.from(counts.entries())
      .map(([name, count]) => ({ name, count }))
      .sort((a, b) => b.count - a.count || a.name.localeCompare(b.name, 'zh-CN'))

    return { docs, tagCounts }
  },
})
