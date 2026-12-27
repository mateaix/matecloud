import { defineConfig } from 'vitepress'

const SITE_URL = (process.env.DOCS_SITE_URL || 'https://docs.mate.vip').replace(/\/+$/, '')
const DEFAULT_TITLE = 'MateCloud'
const DEFAULT_DESCRIPTION =
  'MateCloud AI 原生多租户 DDD 微服务平台文档 — Java 21、Spring Boot 4.2、Spring Cloud 2026、Nacos 3、Dubbo 3.3、Spring AI 2.1、Sa-Token、Vue 3 与智能体平台'
const DEFAULT_OG_IMAGE = '/screenshots/agent-chat.png'

export default defineConfig({
  title: DEFAULT_TITLE,
  titleTemplate: ':title · MateCloud 文档',
  description: DEFAULT_DESCRIPTION,
  lang: 'zh-CN',
  cleanUrls: true,
  lastUpdated: true,

  sitemap: {
    hostname: SITE_URL,
  },

  head: [
    ['link', { rel: 'icon', type: 'image/png', href: '/logo.png' }],
    ['meta', { name: 'theme-color', content: '#155aef' }],
    [
      'meta',
      {
        name: 'keywords',
        content:
          'MateCloud,MateClaw,MateOne,MateDive,太一智能体,Spring Boot 4.2,Spring Cloud 2026,Spring AI 2.1,DDD,微服务,智能体平台,mate-agent,Dubbo 3,Nacos 3,Sa-Token,MyBatis-Plus,Vue 3,多租户',
      },
    ],
    ['meta', { property: 'og:site_name', content: 'MateCloud 文档' }],
    ['meta', { property: 'og:locale', content: 'zh_CN' }],
    ['meta', { name: 'twitter:card', content: 'summary_large_image' }],
  ],

  transformHead({ pageData }) {
    const rel = pageData.relativePath || 'index.md'
    const routePath = rel === 'index.md'
      ? '/'
      : '/' + rel.replace(/(^|\/)index\.md$/, '$1').replace(/\.md$/, '')
    const canonical = `${SITE_URL}${routePath}`
    const isHome = pageData.frontmatter.layout === 'home' || routePath === '/'
    const title = pageData.frontmatter.title || pageData.title || DEFAULT_TITLE
    const description = pageData.frontmatter.description || DEFAULT_DESCRIPTION
    const rawImage = typeof pageData.frontmatter.image === 'string' && pageData.frontmatter.image.trim()
      ? pageData.frontmatter.image.trim()
      : DEFAULT_OG_IMAGE
    const imageUrl = /^https?:\/\//i.test(rawImage)
      ? rawImage
      : `${SITE_URL}${rawImage.startsWith('/') ? '' : '/'}${rawImage}`

    const jsonLd = isHome
      ? {
          '@context': 'https://schema.org',
          '@type': 'SoftwareApplication',
          name: 'MateCloud',
          applicationCategory: 'DeveloperApplication',
          operatingSystem: 'Linux, macOS, Windows',
          description,
          url: canonical,
          image: imageUrl,
          inLanguage: 'zh-CN',
          license: 'https://www.apache.org/licenses/LICENSE-2.0',
          publisher: {
            '@type': 'Organization',
            name: 'MateCloud',
            url: 'https://github.com/mateaix/matecloud',
          },
        }
      : {
          '@context': 'https://schema.org',
          '@type': 'TechArticle',
          headline: title,
          description,
          url: canonical,
          image: imageUrl,
          inLanguage: 'zh-CN',
          author: {
            '@type': 'Organization',
            name: 'MateCloud',
          },
          publisher: {
            '@type': 'Organization',
            name: 'MateCloud',
            url: 'https://github.com/mateaix/matecloud',
          },
        }

    return [
      ['link', { rel: 'canonical', href: canonical }],
      ['meta', { property: 'og:type', content: isHome ? 'website' : 'article' }],
      ['meta', { property: 'og:title', content: isHome ? 'MateCloud · AI 原生多租户 DDD 微服务平台' : `${title} · MateCloud 文档` }],
      ['meta', { property: 'og:description', content: description }],
      ['meta', { property: 'og:url', content: canonical }],
      ['meta', { property: 'og:image', content: imageUrl }],
      ['meta', { name: 'twitter:title', content: isHome ? 'MateCloud · AI 原生多租户 DDD 微服务平台' : `${title} · MateCloud 文档` }],
      ['meta', { name: 'twitter:description', content: description }],
      ['meta', { name: 'twitter:image', content: imageUrl }],
      ['script', { type: 'application/ld+json' }, JSON.stringify(jsonLd)],
    ]
  },

  themeConfig: {
    logo: '/logo.png',

    nav: [
      { text: '指南', link: '/guide/introduction', activeMatch: '^/guide/(?!ecosystem)' },
      {
        text: '智能体',
        activeMatch: '^/(agent|ai)/',
        items: [
          { text: '智能体平台 (mate-agent)', link: '/agent/overview' },
          { text: '对话与协作', link: '/agent/chat' },
          { text: '模型管理与大模型接入', link: '/agent/models' },
          { text: 'AI Starter 集成 (Spring AI)', link: '/ai/overview' },
        ],
      },
      { text: '架构', link: '/architecture/overview', activeMatch: '/architecture/' },
      { text: 'Starters', link: '/starters/overview', activeMatch: '/starters/' },
      { text: 'CLI', link: '/cli/overview', activeMatch: '/cli/' },
      { text: '前端', link: '/frontend/overview', activeMatch: '/frontend/' },
      { text: '部署', link: '/deploy/docker', activeMatch: '/deploy/' },
      {
        text: '生态',
        activeMatch: '^/guide/ecosystem',
        items: [
          { text: 'Mate 生态与太一商业版', link: '/guide/ecosystem' },
          { text: 'MateClaw · 数字员工平台 (太一开源版)', link: 'https://github.com/mateaix/mateclaw' },
          { text: 'MateOne · 多 CLI 研发工作台', link: 'https://github.com/mateaix/mateone' },
          { text: 'MateDive · Rust 桌面智能体', link: 'https://github.com/mateaix/matedive' },
          { text: '太一智能体商业版 (mate.vip)', link: 'https://mate.vip' },
        ],
      },
      { text: 'Gitee', link: 'https://gitee.com/matevip/matecloud' },
    ],

    sidebar: {
      '/guide/': [
        {
          text: '开始',
          items: [
            { text: '简介', link: '/guide/introduction' },
            { text: '快速开始', link: '/guide/quick-start' },
            { text: '产品预览', link: '/guide/showcase' },
            { text: '项目结构', link: '/guide/project-structure' },
            { text: '配置体系', link: '/guide/configuration' },
          ],
        },
        {
          text: '基础',
          items: [
            { text: '编码规范', link: '/guide/conventions' },
            { text: '错误码', link: '/guide/error-codes' },
            { text: '新建业务模块', link: '/guide/new-module' },
            { text: '菜单配置', link: '/guide/menu-config' },
          ],
        },
        {
          text: '生态与商业版',
          items: [
            { text: 'Mate 生态与太一商业版', link: '/guide/ecosystem' },
          ],
        },
      ],
      '/agent/': [
        {
          text: '智能体平台 (mate-agent)',
          items: [
            { text: '平台总览', link: '/agent/overview' },
            { text: '对话与协作', link: '/agent/chat' },
            { text: '模型管理与大模型接入', link: '/agent/models' },
            { text: '专家、团队与扩展生态', link: '/agent/experts' },
            { text: '审批、知识与安全治理', link: '/agent/governance' },
          ],
        },
      ],
      '/architecture/': [
        {
          text: '架构设计',
          items: [
            { text: '总体架构', link: '/architecture/overview' },
            { text: 'DDD 四层结构', link: '/architecture/ddd' },
            { text: 'CQRS 模式', link: '/architecture/cqrs' },
            { text: '多租户', link: '/architecture/multi-tenant' },
          ],
        },
      ],
      '/starters/': [
        {
          text: 'Starter 指南',
          items: [
            { text: '总览', link: '/starters/overview' },
            { text: 'mate-ds-starter', link: '/starters/ds' },
            { text: 'mate-web-starter', link: '/starters/web' },
            { text: 'mate-cache-starter', link: '/starters/cache' },
            { text: 'mate-sa-token-starter', link: '/starters/sa-token' },
            { text: 'mate-mq-starter', link: '/starters/mq' },
            { text: 'mate-security-starter', link: '/starters/security' },
            { text: 'mate-file-starter', link: '/starters/file' },
            { text: 'mate-tenant-starter', link: '/starters/tenant' },
            { text: 'mate-ai-starter', link: '/starters/ai' },
          ],
        },
      ],
      '/cli/': [
        {
          text: 'CLI 工具',
          items: [
            { text: '总览', link: '/cli/overview' },
            { text: '脚手架命令', link: '/cli/scaffold' },
            { text: '服务管理', link: '/cli/service' },
            { text: 'Nacos 配置', link: '/cli/config' },
            { text: 'AI 命令', link: '/cli/ai' },
            { text: 'MCP Server', link: '/cli/mcp' },
          ],
        },
      ],
      '/frontend/': [
        {
          text: '前端开发',
          items: [
            { text: '总览', link: '/frontend/overview' },
            { text: '项目结构', link: '/frontend/structure' },
            { text: '开发指南', link: '/frontend/dev-guide' },
            { text: '组件库', link: '/frontend/components' },
          ],
        },
      ],
      '/ai/': [
        {
          text: 'AI Starter 集成',
          items: [
            { text: '总览', link: '/ai/overview' },
            { text: '@Tool 注解', link: '/ai/tool-annotation' },
            { text: 'LLM 提供商', link: '/ai/providers' },
            { text: 'MCP 协议', link: '/ai/mcp' },
          ],
        },
      ],
      '/deploy/': [
        {
          text: '部署运维',
          items: [
            { text: 'Docker Compose', link: '/deploy/docker' },
            { text: '生产部署', link: '/deploy/production' },
            { text: '数据库迁移', link: '/deploy/database' },
          ],
        },
      ],
    },

    socialLinks: [
      { icon: 'github', link: 'https://github.com/mateaix/matecloud' },
    ],

    footer: {
      message: 'Released under the Apache 2.0 License.',
      copyright: 'Copyright © 2024-2026 MateCloud Contributors',
    },

    search: {
      provider: 'local',
      options: {
        translations: {
          button: {
            buttonText: '搜索文档',
            buttonAriaLabel: '搜索文档',
          },
          modal: {
            noResultsText: '未找到相关文档',
            resetButtonTitle: '清除查询条件',
            footer: {
              selectText: '选择',
              navigateText: '切换',
              closeText: '关闭',
            },
          },
        },
      },
    },

    editLink: {
      pattern: 'https://github.com/mateaix/matecloud/edit/dev/mate-ui/apps/docs/:path',
      text: '在 GitHub 上编辑此页',
    },

    lastUpdated: {
      text: '最后更新',
    },

    outline: {
      level: [2, 3],
      label: '页面导航',
    },

    docFooter: {
      prev: '上一篇',
      next: '下一篇',
    },
  },
})
