const iconModules = import.meta.glob<string>('@/assets/connector-icons/*.{svg,png}', {
  eager: true,
  import: 'default',
})

const iconMap: Record<string, string> = {}
for (const [path, url] of Object.entries(iconModules)) {
  const file = path.split('/').pop() || ''
  const key = file.replace(/\.(svg|png)$/i, '').toLowerCase()
  if (key && (!iconMap[key] || file.endsWith('.svg'))) {
    iconMap[key] = url
  }
}

export const CONNECTOR_COLORS: Record<string, string> = {
  github: '#181717',
  gitlab: '#fc6d26',
  gitea: '#609926',
  cnb: '#0052d9',
  jira: '#0052cc',
  linear: '#5e6ad2',
  sentry: '#362d59',
  context7: '#059669',
  feishu: '#3370ff',
  wecom: '#07c160',
  dingtalk: '#0089ff',
  slack: '#4a154b',
  'tencent-docs': '#1d6eff',
  'tencent-meeting': '#006eff',
  kdocs: '#d93025',
  'tencent-lexiang': '#2b7de9',
  'tencent-weiyun': '#2980ff',
  notion: '#111827',
  confluence: '#172b4d',
  yuque: '#25b864',
  ragflow: '#165dff',
  weknora: '#0ea5e9',
  'youdao-note': '#e11d48',
  obsidian: '#7c3aed',
  openalex: '#0f766e',
  prometheus: '#e6522c',
  grafana: '#f46800',
  nacos: '#2388ff',
  kubernetes: '#326ce5',
  alibabacloud: '#ff6a00',
  dida365: '#4772fa',
  fetch: '#0284c7',
  'postgres-ro': '#336791',
  caldav: '#ea580c',
  'qq-mail': '#2563eb',
  amap: '#0284c7',
  'baidu-map': '#3385ff',
  tavily: '#0d9488',
  'brave-search': '#fb542b',
  firecrawl: '#f97316',
  dify: '#155eef',
  'custom-mcp': '#6366f1',
}

export const CONNECTOR_CATEGORY_LABELS: Record<string, string> = {
  all: '全部',
  office: '办公协作',
  knowledge: '知识文档',
  engineering: '研发工程',
  ops: '运维观测',
  productivity: '效率工具',
  calendar: '日程邮件',
  travel: '出行地图',
  media: '资讯搜索',
  self_hosted: '自托管引擎',
  custom: '自定义 MCP',
}

export function getConnectorIcon(kind?: string): string {
  if (!kind) return ''
  return iconMap[kind.trim().toLowerCase()] || ''
}

export function getConnectorColor(kind?: string): string {
  if (!kind) return '#155aef'
  return CONNECTOR_COLORS[kind.trim().toLowerCase()] || '#155aef'
}

export function getConnectorCategoryLabel(code?: string): string {
  if (!code) return '其他'
  return CONNECTOR_CATEGORY_LABELS[code.toLowerCase()] || code
}
