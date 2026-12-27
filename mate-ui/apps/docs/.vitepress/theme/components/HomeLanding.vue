<template>
  <div class="ml-landing">
    <!-- ==================== 00 · HERO (INK GRID) ==================== -->
    <section class="ml-band ml-ink ml-hero" aria-label="MateCloud 首屏">
      <div class="ml-container ml-hero-grid">
        <div class="ml-hero-copy">
          <div class="ml-kicker ml-kicker-dark">
            <span class="ml-kicker-dot" />
            <span>// AI-NATIVE MICROSERVICE &amp; AGENT OS</span>
          </div>

          <h1 class="ml-hero-title">
            <span class="ml-hero-line">聊天框的时代结束了。</span>
            <span class="ml-hero-line ml-accent-text">让智能体，真正接管生产。</span>
          </h1>

          <p class="ml-hero-lead">
            <strong>25ms</strong> 纯 Rust 桌面接管，<strong>30 款</strong> 编程 CLI 并行协同，
            <strong>8 大</strong> IM 渠道数字员工，以及 <strong>Spring Boot 4.2</strong> 多租户微服务底座——
            每一层都开源，每一环都可审计，直至央国企离线信创投产。
          </p>

          <div class="ml-hero-actions">
            <a href="/guide/quick-start" class="ml-btn ml-btn-brand ml-chamfer">
              快速开始 <span aria-hidden="true">→</span>
            </a>
            <a href="/guide/skydive-freefall-alternative" class="ml-btn ml-btn-ghost-dark ml-chamfer">
              Skydive / Freefall 替代对比
            </a>
            <a href="/guide/ecosystem" class="ml-btn ml-btn-link-dark">
              生态全景 ↗
            </a>
          </div>

          <div class="ml-hero-meta" role="list">
            <span role="listitem"><i class="ml-diamond" />Java 21 · Spring Boot 4.2.1</span>
            <span role="listitem"><i class="ml-diamond" />Spring AI 2.1.1 · Dubbo 3.3.8</span>
            <span role="listitem"><i class="ml-diamond" />Pure Rust · Tauri 2</span>
            <span role="listitem"><i class="ml-diamond" />Apache 2.0</span>
          </div>
        </div>

        <div class="ml-hero-visual">
          <div class="ml-terminal-card ml-chamfer-lg">
            <div class="ml-term-head">
              <span class="ml-term-status"><i class="ml-pulse" />MATE-AGENT // READY_</span>
              <span class="ml-term-tag">:9070 · ONLINE</span>
            </div>
            <div class="ml-term-screen">
              <img
                src="/screenshots/agent-chat.png"
                alt="MateCloud 智能体对话与协作工作台实机预览"
                loading="eager"
                decoding="async"
              />
            </div>
            <div class="ml-term-metrics">
              <div class="ml-metric">
                <span class="ml-metric-val">≤ 25ms</span>
                <span class="ml-metric-lbl">MateDive 指令</span>
              </div>
              <div class="ml-metric">
                <span class="ml-metric-val">30 CLI</span>
                <span class="ml-metric-lbl">16 ACP 暖连接</span>
              </div>
              <div class="ml-metric">
                <span class="ml-metric-val">18+ LLM</span>
                <span class="ml-metric-lbl">加密模型池</span>
              </div>
              <div class="ml-metric">
                <span class="ml-metric-val">L0–L2</span>
                <span class="ml-metric-lbl">HITL 审批</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 倾斜跑马灯过门 -->
    <div class="ml-marquee-wrap" aria-hidden="true">
      <div class="ml-marquee">
        <div class="ml-marquee-track">
          <span v-for="(item, i) in MARQUEE_DOUBLE" :key="i" class="ml-marquee-item">
            <b>{{ item }}</b>
            <i class="ml-marquee-sep">◆</i>
          </span>
        </div>
      </div>
    </div>

    <!-- ==================== 01 · MULTI-SURFACE REAL PREVIEW (PAPER) ==================== -->
    <section class="ml-band ml-paper" id="experience">
      <span class="ml-watermark" aria-hidden="true">01</span>
      <div class="ml-container">
        <div class="ml-section-head">
          <div class="ml-kicker ml-kicker-light">
            <span>// 01 · ONE PLATFORM. EVERY SURFACE.</span>
            <i class="ml-kicker-rule" />
          </div>
          <h2 class="ml-h2">所有终端与集群，<br class="ml-br-sm" />同一套智能体底座。</h2>
          <p class="ml-sub">
            没有概念渲染图。以下全部采集自本地运行的 MateCloud 完整栈（网关 <code>:9010</code> + 智能体 <code>:9070</code> + Vue 3 管理端）。切换标签查看每个核心模块，点击图片可全屏放大。
          </p>
        </div>

        <div class="ml-preview-tabs" role="tablist" aria-label="核心模块实机预览">
          <button
            v-for="(item, idx) in PREVIEWS"
            :key="item.key"
            type="button"
            role="tab"
            class="ml-tab ml-chamfer-sm"
            :class="{ active: activePreview === idx }"
            :aria-selected="activePreview === idx"
            @click="activePreview = idx"
          >
            <span class="ml-tab-num">0{{ idx + 1 }}</span>
            <span>{{ item.label }}</span>
          </button>
        </div>

        <div class="ml-preview-stage ml-chamfer-lg">
          <div class="ml-preview-info">
            <span class="ml-mono-badge">{{ currentPreview.badge }}</span>
            <h3>{{ currentPreview.title }}</h3>
            <p>{{ currentPreview.desc }}</p>
            <ul class="ml-check-list">
              <li v-for="pt in currentPreview.points" :key="pt">{{ pt }}</li>
            </ul>
            <div class="ml-preview-links">
              <a :href="currentPreview.docLink" class="ml-btn ml-btn-brand ml-chamfer">阅读模块文档 →</a>
              <a href="/guide/showcase" class="ml-btn ml-btn-outline-light ml-chamfer">全部 15 张实机截图</a>
            </div>
          </div>
          <div class="ml-preview-shot">
            <ScreenGallery
              :columns="1"
              :items="[{ src: currentPreview.src, title: currentPreview.title, caption: currentPreview.caption, tag: currentPreview.badge }]"
            />
          </div>
        </div>

        <div class="ml-three-cols">
          <div class="ml-col-card">
            <span class="ml-col-idx">01</span>
            <h4>18+ 厂商模型统一纳管</h4>
            <p>OpenAI 兼容、Anthropic 原生、Ollama 本地三协议统一接入；API Key 采用 <code>AES-256-GCM</code> 加密落库，内置 SSRF 防护。</p>
          </div>
          <div class="ml-col-card">
            <span class="ml-col-idx">02</span>
            <h4>RAG / 记忆 / 技能全接线</h4>
            <p>对话实时挂载知识库文档、三层记忆、技能包、外部连接器与附件哈希；多专家并发协作结果可追溯。</p>
          </div>
          <div class="ml-col-card">
            <span class="ml-col-idx">03</span>
            <h4>微服务与单体一键切换</h4>
            <p>生产走 Spring Cloud 2026 + Dubbo 3.3 + Nacos 3；开发测试用 <code>-Pmonolith</code> 单进程秒启，代码零分叉。</p>
          </div>
        </div>

        <div class="ml-reassure-strip">
          <div>
            <strong>数据始终留在你的服务器</strong>
            <span>完整 Docker Compose 私有化交付，请求仅发往你显式配置的模型端点或内网 Ollama。</span>
          </div>
          <div>
            <strong>无需昂贵云订阅即可起步</strong>
            <span>复用已有 API Key 或编程 CLI 登录态，单机零附加费用完成全流程验证。</span>
          </div>
        </div>
      </div>
    </section>

    <!-- ==================== 02 · DECOUPLED HARNESS & MULTI-AGENT (INK GRID) ==================== -->
    <section class="ml-band ml-ink" id="architecture">
      <span class="ml-watermark ml-wm-dark" aria-hidden="true">02</span>
      <div class="ml-container">
        <div class="ml-harness-top">
          <div class="ml-harness-copy">
            <div class="ml-kicker ml-kicker-dark">
              <span>// 02 · DECOUPLED HARNESS · MULTI-AGENT</span>
              <i class="ml-kicker-rule" />
            </div>
            <h2 class="ml-h2 ml-h2-dark">模型会换代，CLI 会轮替，<br />上下文与治理必须留在你手里。</h2>
            <p class="ml-sub ml-sub-dark">
              把执行引擎（Harness）和模型从治理层彻底解耦。不管底层是云端大模型、本地 Ollama 还是 30 款编程 CLI，任务状态、记忆、权限与审计始终收敛在同一根控制总线上。
            </p>
          </div>

          <div class="ml-deck" aria-label="支持的多协议与运行引擎">
            <div class="ml-deck-card d1"><span class="ml-deck-tag">内置</span><b>OpenAI Compat</b><small>18+ 厂商预设</small></div>
            <div class="ml-deck-card d2"><span class="ml-deck-tag">原生</span><b>Anthropic / Ollama</b><small>云端 + 离线零成本</small></div>
            <div class="ml-deck-card d3"><span class="ml-deck-tag">桥接</span><b>MCP / ACP 2.0</b><small>30 CLI · 16 暖连接</small></div>
            <div class="ml-deck-card d4"><span class="ml-deck-tag">内核</span><b>Dubbo 3.3 / RPC</b><small>Spring Cloud 2026</small></div>
          </div>
        </div>

        <div class="ml-router-slot ml-chamfer">
          <span class="ml-router-lbl">UNIFIED CONTEXT BUS</span>
          <div class="ml-router-pills">
            <span>TASK</span>
            <span>MEMORY</span>
            <span>RAG</span>
            <span>SKILLS</span>
            <span>TOOLS</span>
          </div>
        </div>

        <div class="ml-flow-grid">
          <div class="ml-flow-card ml-chamfer">
            <div class="ml-flow-step">01 / PLAN</div>
            <h4>意图拆解与方案预演</h4>
            <p>读取知识库 RAG、分层记忆与只读诊断工具（L0），输出可审查的执行计划与风险等级预判。</p>
            <div class="ml-flow-foot">READ-ONLY · AUTO</div>
          </div>
          <div class="ml-flow-arrow" aria-hidden="true">→</div>
          <div class="ml-flow-card ml-chamfer ml-flow-accent">
            <div class="ml-flow-step">02 / EXECUTE · PARALLEL</div>
            <h4>多专家并发与隔离执行</h4>
            <p>Team-as-Agent 主持人并行调度多位领域专家；本地编码任务在独立 Git Worktree 中运行，互不污染。</p>
            <div class="ml-flow-foot">3+ WORKERS · ISOLATED</div>
          </div>
          <div class="ml-flow-arrow" aria-hidden="true">→</div>
          <div class="ml-flow-card ml-chamfer">
            <div class="ml-flow-step">03 / REVIEW · QUALITY GATE</div>
            <h4>人工审批门禁与回滚预案</h4>
            <p>L2 高风险变更强制触发 Web / IM 审批卡与回滚预案；执行全程记录 Token 成本与 DLP 脱敏轨迹。</p>
            <div class="ml-flow-foot">L2 HITL · AUDITED</div>
          </div>
        </div>

        <div class="ml-blueprint-foot">
          <span>MATECLOUD HOLDS</span>
          <b>CONTEXT</b>
          <i>·</i>
          <b>AUDIT</b>
          <i>·</i>
          <b>APPROVAL</b>
          <i>·</i>
          <b>ROLLBACK</b>
        </div>
      </div>
    </section>

    <!-- ==================== 03 · ZERO LOCK-IN & BENTO (PAPER) ==================== -->
    <section class="ml-band ml-paper" id="toolbox">
      <span class="ml-watermark" aria-hidden="true">03</span>
      <div class="ml-container">
        <div class="ml-section-head">
          <div class="ml-kicker ml-kicker-light">
            <span>// 03 · YOUR MODELS. YOUR CLIS. ZERO LOCK-IN.</span>
            <i class="ml-kicker-rule" />
          </div>
          <h2 class="ml-h2">不用推翻重来。<br class="ml-br-sm" />你已经有的，接着用。</h2>
        </div>

        <div class="ml-access-table ml-chamfer-lg">
          <div class="ml-access-cell">
            <span class="ml-access-k">已有编程 CLI 登录态</span>
            <p>Claude Code / Codex / Gemini CLI 直接在隔离沙箱复用，免额外 API Key。</p>
            <span class="ml-access-tag">MateDive · MateOne</span>
          </div>
          <div class="ml-access-cell">
            <span class="ml-access-k">自备 18 大厂商 API Key</span>
            <p>DeepSeek、通义、智谱、MiniMax、OpenAI、Anthropic 等统一加密纳管。</p>
            <span class="ml-access-tag">mate-agent · :9070</span>
          </div>
          <div class="ml-access-cell">
            <span class="ml-access-k">本地离线模型（零 API 费）</span>
            <p>Ollama / LM Studio / vLLM 内网直连，敏感屏幕与业务数据全程不出机房。</p>
            <span class="ml-access-tag">Air-Gapped Ready</span>
          </div>
          <div class="ml-access-cell">
            <span class="ml-access-k">已有 Spring Bean 业务接口</span>
            <p>标注一行 <code>@Tool</code> + <code>@ToolParam</code>，立即通过 <code>mate --mcp</code> 暴露给任意智能体。</p>
            <span class="ml-access-tag">Spring AI 2.1.1</span>
          </div>
        </div>

        <a href="/guide/skydive-freefall-alternative" class="ml-callout-hot ml-chamfer">
          <div class="ml-callout-left">
            <span class="ml-hot-pill">HOT TOPIC</span>
            <strong>正在评估 OpenAI Skydive 或 Freefall？</strong>
            <span>查看从纯 Rust 桌面智能体（p50 ≤ 25ms）到企业级数字员工全栈的硬核对比与 30 秒选型</span>
          </div>
          <span class="ml-callout-cta">阅读专题对比 →</span>
        </a>

        <div class="ml-bento">
          <article class="ml-bento-card wide">
            <span class="ml-bento-tag">ARCHITECTURE</span>
            <h3>27 个即插即用 Starter · 42 个 Maven 模块</h3>
            <p>7 个核心基座（web / ds / cache / nacos / rpc / sa-token / monitor）+ 11 个业务能力（mq / job / security / tenant / file / sso / menu…）+ 9 个高级扩展（ai / gray / sentinel / seata / sharding / flow / rule / test）。引入即生效，零样板代码。</p>
            <a href="/starters/overview" class="ml-text-link">浏览 Starter 矩阵 →</a>
          </article>
          <article class="ml-bento-card">
            <span class="ml-bento-tag">DOMAIN PURE</span>
            <h3>严格 DDD 四层 + CQRS</h3>
            <p><code>trigger / application / domain / infrastructure</code>，Domain 层零框架依赖，自动化门禁守护架构纯洁度。</p>
            <a href="/architecture/ddd" class="ml-text-link">查看架构规范 →</a>
          </article>
          <article class="ml-bento-card">
            <span class="ml-bento-tag">MCP LOOP</span>
            <h3>CLI + MCP 工程闭环</h3>
            <p>一条命令脚手架模块、逆向代码、巡检 Nacos 与数据库，让 AI 在「观察 → 推理 → 执行 → 反馈」中安全运维。</p>
            <a href="/cli/overview" class="ml-text-link">了解 mate-cli →</a>
          </article>
          <article class="ml-bento-card wide">
            <span class="ml-bento-tag">MULTI-TENANT &amp; AUTH</span>
            <h3>多租户 SaaS + Sa-Token 1.46 企业身份体系</h3>
            <p>支持行级 / Schema / 独立数据源三种隔离模式，内置密码、短信、滑块安全验证与企微 / 钉钉 / 飞书 / LDAP 统一身份源，默认 fail-closed 安全策略。</p>
            <a href="/architecture/multi-tenant" class="ml-text-link">多租户设计方案 →</a>
          </article>
        </div>
      </div>
    </section>

    <!-- ==================== 04 · OPEN ECOSYSTEM FOUR PILLARS (INK GRID) ==================== -->
    <section class="ml-band ml-ink" id="ecosystem">
      <span class="ml-watermark ml-wm-dark" aria-hidden="true">04</span>
      <div class="ml-container">
        <div class="ml-section-head">
          <div class="ml-kicker ml-kicker-dark">
            <span>// 04 · OPEN ECOSYSTEM · FOUR PILLARS</span>
            <i class="ml-kicker-rule" />
          </div>
          <h2 class="ml-h2 ml-h2-dark">不是又一个工具，而是一整套开源 AI 操作系统。</h2>
          <p class="ml-sub ml-sub-dark">
            四款 Apache 2.0 开源项目各自独立、协议互通。你可以只取所需的一块积木，也可以拼成贯穿桌面到云端的完整生产线。
          </p>
        </div>

        <div class="ml-eco-split">
          <div class="ml-eco-four">
            <article v-for="proj in ECOSYSTEM" :key="proj.name" class="ml-eco-tile ml-chamfer">
              <div class="ml-eco-tile-top">
                <span class="ml-eco-tile-tag" :class="proj.tone">{{ proj.tag }}</span>
              </div>
              <h3>{{ proj.name }}</h3>
              <p>{{ proj.desc }}</p>
              <div class="ml-eco-tile-links">
                <a :href="proj.primaryHref" :target="proj.external ? '_blank' : undefined" :rel="proj.external ? 'noopener noreferrer' : undefined" class="ml-eco-a primary">
                  {{ proj.primaryLabel }}
                </a>
                <a :href="proj.secondaryHref" class="ml-eco-a">{{ proj.secondaryLabel }}</a>
              </div>
            </article>
          </div>

          <div class="ml-eco-acc" role="list" aria-label="扩展与开放能力">
            <button
              v-for="(acc, idx) in EXT_ACCORDION"
              :key="acc.code"
              type="button"
              class="ml-acc-item ml-chamfer-sm"
              :class="{ open: openExt === idx }"
              :aria-expanded="openExt === idx"
              @click="openExt = openExt === idx ? -1 : idx"
            >
              <div class="ml-acc-head">
                <span class="ml-acc-code">{{ acc.code }}</span>
                <span class="ml-acc-title">{{ acc.title }}</span>
                <span class="ml-acc-plus" aria-hidden="true">{{ openExt === idx ? '−' : '+' }}</span>
              </div>
              <p v-show="openExt === idx" class="ml-acc-body">{{ acc.body }}</p>
            </button>
          </div>
        </div>

        <div class="ml-quote-row">
          <a href="/guide/ecosystem" class="ml-btn ml-btn-light ml-chamfer">查看生态全景与协同图 →</a>
          <p class="ml-motto">— 开箱即用，绝不开箱即定型。 —</p>
        </div>
      </div>
    </section>

    <!-- ==================== 05 · HONEST SECURITY BOUNDARIES (PAPER) ==================== -->
    <section class="ml-band ml-paper" id="trust">
      <span class="ml-watermark" aria-hidden="true">05</span>
      <div class="ml-container ml-split-sticky">
        <div class="ml-sticky-left">
          <div class="ml-kicker ml-kicker-light">
            <span>// 05 · CONTROL STAYS WITH YOU</span>
            <i class="ml-kicker-rule" />
          </div>
          <h2 class="ml-h2">交给智能体干活，<br />方向盘留在你手里。</h2>
          <p class="ml-sub">
            我们不空喊「绝对安全」。我们把每一个风险点、每一道审批门禁和每一条数据去向摆在明面上，让你自己做决定。
          </p>
          <a href="/guide/enterprise-agent-architecture" class="ml-btn ml-btn-outline-light ml-chamfer">
            阅读企业级架构白皮书 →
          </a>
        </div>

        <div class="ml-trust-list">
          <div v-for="item in TRUST_ITEMS" :key="item.num" class="ml-trust-row">
            <span class="ml-trust-num">{{ item.num }}</span>
            <div>
              <h3>{{ item.title }}</h3>
              <p>{{ item.desc }}</p>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- ==================== MANIFESTO (FULL-BLEED BRAND) ==================== -->
    <section class="ml-band ml-manifesto" aria-label="研发与运维范式宣言">
      <div class="ml-container">
        <div class="ml-manifesto-head">
          <span class="ml-mono-light">// PARADIGM SHIFT · FROM SERIAL TO PARALLEL</span>
          <h2>从串行等待，到全栈智能体并行。</h2>
        </div>
        <div class="ml-manifesto-grid">
          <article v-for="m in MANIFESTO" :key="m.title" class="ml-manifesto-card ml-chamfer">
            <h3>{{ m.title }}</h3>
            <p>{{ m.desc }}</p>
          </article>
        </div>
      </div>
    </section>

    <!-- ==================== 06 · OPEN SOURCE TO ENTERPRISE (INK GRID) ==================== -->
    <section class="ml-band ml-ink" id="editions">
      <span class="ml-watermark ml-wm-dark" aria-hidden="true">06</span>
      <div class="ml-container">
        <div class="ml-section-head">
          <div class="ml-kicker ml-kicker-dark">
            <span>// 06 · OPEN SOURCE TO ENTERPRISE</span>
            <i class="ml-kicker-rule" />
          </div>
          <h2 class="ml-h2 ml-h2-dark">开源免费，企业按需演进。</h2>
          <p class="ml-sub ml-sub-dark">
            软件本身零授权费、零遥测上报。从个人电脑的一条命令，到央国企集团的完全断网投产，同一套架构哲学一贯到底。
          </p>
        </div>

        <div class="ml-tier-grid">
          <article
            v-for="tier in TIERS"
            :key="tier.name"
            class="ml-tier-card ml-chamfer"
            :class="{ featured: tier.featured }"
          >
            <div class="ml-tier-top">
              <span class="ml-tier-code">{{ tier.code }}</span>
              <span v-if="tier.featured" class="ml-tier-flag">商业化旗舰</span>
            </div>
            <h3>{{ tier.name }}</h3>
            <div class="ml-tier-price">{{ tier.price }}</div>
            <p class="ml-tier-desc">{{ tier.desc }}</p>
            <ul class="ml-tier-list">
              <li v-for="f in tier.features" :key="f">{{ f }}</li>
            </ul>
            <a
              :href="tier.href"
              :target="tier.external ? '_blank' : undefined"
              :rel="tier.external ? 'noopener noreferrer' : undefined"
              class="ml-btn ml-chamfer ml-tier-btn"
              :class="tier.featured ? 'ml-btn-brand' : 'ml-btn-ghost-dark'"
            >
              {{ tier.cta }}
            </a>
          </article>
        </div>
      </div>
    </section>

    <!-- ==================== 07 · FAQ (PAPER) ==================== -->
    <section class="ml-band ml-paper" id="faq">
      <span class="ml-watermark" aria-hidden="true">07</span>
      <div class="ml-container ml-split-sticky">
        <div class="ml-sticky-left">
          <div class="ml-kicker ml-kicker-light">
            <span>// 07 · FAQ</span>
            <i class="ml-kicker-rule" />
          </div>
          <h2 class="ml-h2">常见问题</h2>
          <p class="ml-sub">
            直面竞品对比、离线隐私、CLI 复用与商业化边界，没有模糊话术。
          </p>
          <a href="/guide/skydive-freefall-alternative" class="ml-text-link">查看 Skydive / Freefall 完整对比 →</a>
        </div>

        <div class="ml-faq-list">
          <button
            v-for="(item, idx) in FAQS"
            :key="item.q"
            type="button"
            class="ml-faq-item"
            :class="{ open: openFaq === idx }"
            :aria-expanded="openFaq === idx"
            @click="openFaq = openFaq === idx ? -1 : idx"
          >
            <div class="ml-faq-q">
              <span class="ml-faq-num">{{ String(idx + 1).padStart(2, '0') }}</span>
              <span class="ml-faq-text">{{ item.q }}</span>
              <span class="ml-faq-icon" aria-hidden="true">{{ openFaq === idx ? '−' : '+' }}</span>
            </div>
            <p v-show="openFaq === idx" class="ml-faq-a">{{ item.a }}</p>
          </button>
        </div>
      </div>
    </section>

    <!-- ==================== CLOSING CTA (FULL-BLEED BRAND) ==================== -->
    <section class="ml-closing" aria-label="开始使用">
      <div class="ml-container ml-closing-inner">
        <div class="ml-closing-eyebrow">BUILD WITH MATECLOUD</div>
        <h2 class="ml-closing-title">把第一件真正想交出去的工程任务，交给它。</h2>
        <p class="ml-closing-sub">
          5 分钟拉起基础设施与五大核心服务，或从纯 Rust 桌面智能体开始体验。
        </p>
        <div class="ml-closing-actions">
          <a href="/guide/quick-start" class="ml-btn ml-btn-dark ml-chamfer">5 分钟快速开始 →</a>
          <a href="/guide/skydive-freefall-alternative" class="ml-btn ml-btn-outline-white ml-chamfer">Skydive / Freefall 对比</a>
          <a href="https://mate.vip" target="_blank" rel="noopener noreferrer" class="ml-btn ml-btn-link-white">
            太一商业版 mate.vip ↗
          </a>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import ScreenGallery from './ScreenGallery.vue'

const MARQUEE_ITEMS = [
  'SPRING BOOT 4.2.1',
  'SPRING CLOUD 2026',
  'SPRING AI 2.1.1',
  'DUBBO 3.3.8',
  'MATE-AGENT :9070',
  'PURE RUST ≤ 25MS',
  '30 CODING CLIS',
  '18+ LLM PROVIDERS',
  'LLM WIKI · 8 IM',
  'L2 HITL APPROVAL',
  'APACHE 2.0 OPEN SOURCE',
  'AIR-GAPPED READY',
]
const MARQUEE_DOUBLE = [...MARQUEE_ITEMS, ...MARQUEE_ITEMS]

const PREVIEWS = [
  {
    key: 'chat',
    label: '对话与协作',
    badge: 'mate-agent · :9070',
    title: '多轮真实大模型对话与团队协作工作台',
    desc: '三栏工程工作台直连多协议大模型，支持深度思考折叠、Context Chips 接线与多专家并行派工。',
    caption: '对话与协作：实时模型切换器、快捷指令与四张场景卡片',
    src: '/screenshots/agent-chat.png',
    docLink: '/agent/chat',
    points: [
      '实时挂载知识库 RAG、三层记忆、技能包、连接器与 SHA-256 附件',
      '支持 /plan、/remember、/ops、/status 快捷指令与 @成员 点名',
      '团队模式并发调度多位专家，结合只读工具输出汇总结论',
    ],
  },
  {
    key: 'models',
    label: '18+ 模型池',
    badge: 'MULTI-PROTOCOL',
    title: '多协议模型供应商管理与加密密钥池',
    desc: '内置 OpenAI、Anthropic、DeepSeek、通义千问、智谱 GLM、MiniMax、Kimi、Gemini 与本地 Ollama 等 18 大厂商预设。',
    caption: '模型管理：默认模型池、密钥 AES-256-GCM 加密与品牌图标',
    src: '/screenshots/agent-models.png',
    docLink: '/agent/models',
    points: [
      '统一 OpenAI 兼容、Anthropic Messages 与 Ollama 本地协议',
      'API Key 采用 AES-256-GCM 加密存储，编辑留空不覆盖',
      '一键探测、远端模型拉取与 SSRF 内网安全防护',
    ],
  },
  {
    key: 'experts',
    label: '专家与团队',
    badge: 'TEAM-AS-AGENT',
    title: '领域专家、MBTI 人格与扩展生态',
    desc: '集中编排 SRE、DDD、测试、发布与评审专家，支持 Team-as-Agent 团队主持人与分级工具目录。',
    caption: '专家与团队：内置五大领域专家与风险分级标识',
    src: '/screenshots/agent-experts.png',
    docLink: '/agent/experts',
    points: [
      '为每个专家独立绑定默认大模型与 MBTI 16 型人格模板',
      '团队主持人强制禁止直执危险工具，专注规划与汇总',
      '统一管理技能包、连接器、插件与 ACP 外部运行时',
    ],
  },
  {
    key: 'runs',
    label: '任务与审批',
    badge: 'HITL GATE',
    title: '自主任务执行追踪与人工审批门禁',
    desc: '所有高风险变更受 L2 HITL 策略硬约束，每步耗时、Token 用量、回滚预案全程可审计。',
    caption: '任务与审批：运行记录、待审批变更与发布观测',
    src: '/screenshots/agent-runs.png',
    docLink: '/agent/governance',
    points: [
      'L0 自动诊断 / L1 预演可选审批 / L2 强制人工审批+回滚预案',
      '支持飞书、企微、钉钉签名卡片回调审批',
      '实时追踪定时巡检、项目空间与发布观测指标',
    ],
  },
  {
    key: 'governance',
    label: '知识与治理',
    badge: 'RAG & DLP',
    title: '知识库 RAG、三层记忆与 DLP 安全审计',
    desc: '统一管理企业知识切片、工作/长期/会话三层记忆、成本账本与敏感数据脱敏审计日志。',
    caption: '知识与治理：知识库文档、记忆分层、用量与 DLP 审计',
    src: '/screenshots/agent-governance.png',
    docLink: '/agent/governance',
    points: [
      '知识库切片检索带引用来源，降低幻觉风险',
      '支持 Token 用量成本按供应商/专家/任务多维核算',
      'DLP 规则自动识别并脱敏密钥与个人隐私字段',
    ],
  },
  {
    key: 'gray',
    label: '灰度发布',
    badge: 'SPRING CLOUD 2026',
    title: 'Gateway + Dubbo 双链路灰度发布与路由测试',
    desc: '面向微服务集群的灰度流量规则管理与实时命中验证，支持由智能体发起预演与审批切流。',
    caption: '灰度发布：微服务双链路路由策略与验证面板',
    src: '/screenshots/gray-release.png',
    docLink: '/architecture/overview',
    points: [
      '同时覆盖 WebFlux 网关与 Dubbo 3.3 RPC 全链路透传',
      '配合 Sentinel 动态限流熔断与 Seata 分布式事务',
      '内置路由模拟验证面板，降低生产切流风险',
    ],
  },
]

const activePreview = ref(0)
const currentPreview = computed(() => PREVIEWS[activePreview.value])

const ECOSYSTEM = [
  {
    name: 'MateCloud',
    tag: '云端底座 · APACHE 2.0',
    tone: 'blue',
    desc: 'Java 21 + Spring Boot 4.2 + DDD 多租户微服务脚手架，内置 mate-agent 智能体中枢、27 个 Starter 与 18+ 加密模型池。',
    primaryLabel: '快速开始 →',
    primaryHref: '/guide/quick-start',
    secondaryLabel: '架构蓝图',
    secondaryHref: '/architecture/overview',
    external: false,
  },
  {
    name: 'MateClaw（太一开源版）',
    tag: '数字员工 · 单 JAR 部署',
    tone: 'amber',
    desc: '可插拔 Agent Runtime（Native AgentScope + DSH），LLM Wiki 双向知识库、多供应商故障切流与 8 大 IM 渠道触达。',
    primaryLabel: 'claw.mate.vip ↗',
    primaryHref: 'https://claw.mate.vip',
    secondaryLabel: '生态详情',
    secondaryHref: '/guide/ecosystem#mateclaw',
    external: true,
  },
  {
    name: 'MateOne',
    tag: '研发工作台 · RUST + TAURI',
    tone: 'cyan',
    desc: '统一驱动 30 款本机编程 CLI（16 款 ACP 暖连接），Arena 盲测辩论与隔离 Git Worktree 并行协同，个人免 Java。',
    primaryLabel: 'GitHub ↗',
    primaryHref: 'https://github.com/mateaix/mateone',
    secondaryLabel: '了解协同',
    secondaryHref: '/guide/ecosystem#mateone',
    external: true,
  },
  {
    name: 'MateDive',
    tag: '桌面智能体 · PURE RUST',
    tone: 'green',
    desc: '零 Python / 零 JVM 本地优先桌面自主智能体，p50 ≤ 25ms 即时指令、复用现有 CLI 登录态与双按 Esc 急停。',
    primaryLabel: 'GitHub ↗',
    primaryHref: 'https://github.com/mateaix/matedive',
    secondaryLabel: 'Skydive 对比',
    secondaryHref: '/guide/skydive-freefall-alternative',
    external: true,
  },
]

const EXT_ACCORDION = [
  {
    code: 'SKILL',
    title: '可沉淀、可审阅的技能包',
    body: '把团队高频运维 SOP、架构审查规则与领域脚本封装为技能包；MateClaw 更支持逐条审阅或撤回经验教训，恢复快照前预览影响。',
  },
  {
    code: 'MCP',
    title: 'mate --mcp 原生协议桥接',
    body: '任何标注 @Tool 的 Spring Bean 与 mate-cli 运维命令都可暴露为标准 MCP 工具，直接接入 MateDive、MateOne、MateClaw 与 Claude Code。',
  },
  {
    code: 'CHANNEL',
    title: '8 大 IM 渠道与审批回调',
    body: '覆盖钉钉、飞书、企业微信、微信、Telegram、Discord、QQ 与 Slack，单渠道故障隔离；敏感操作可在 IM 中一键审批。',
  },
  {
    code: 'SOURCE',
    title: '100% Apache 2.0 透明源码',
    body: '四款开源项目无遥测 SDK、无暗箱云依赖，支持完全私有化二次开发与自主安全审计，也可按需平滑升级至太一智能体商业版。',
  },
]
const openExt = ref(0)

const TRUST_ITEMS = [
  {
    num: '01',
    title: 'L0 / L1 / L2 风险分级与人工审批',
    desc: '只读诊断自动执行；预演变更按策略确认；生产切流、限流规则与高危命令强制人工审批并附带回滚预案。',
  },
  {
    num: '02',
    title: '物理级急停与隔离执行边界',
    desc: '桌面端 MateDive 移动鼠标即暂停、双按 Esc 全量急停；编码任务运行在独立 Git Worktree，绝不误改主干代码。',
  },
  {
    num: '03',
    title: '数据去向坦诚可见，密钥默认加密',
    desc: '所有 LLM API Key 使用 AES-256-GCM 密文落库，SSRF 策略防护内网探测；请求发往本地 Ollama 还是云端 API 一目了然。',
  },
  {
    num: '04',
    title: '过程、Token 成本与 DLP 全程留痕',
    desc: '每一次工具调用、计划变更与模型花费均可回放审计，敏感密钥与隐私字段在入库与出站前自动脱敏。',
  },
]

const MANIFESTO = [
  { title: '架构师，不再等脚手架。', desc: '一条 mate-cli 命令生成标准 DDD 四层模块、Flyway 迁移与前端动态菜单。' },
  { title: '研发，不再等单终端串行。', desc: '在 MateOne 里同时驱动 30 款 CLI 与多 Worktree 分支，Arena 盲测后只合入最优解。' },
  { title: '运维，不再等半夜救火。', desc: '定时巡检自动汇总指标与日志异常，拟定带回滚预案的修复卡等待 IM 一键确认。' },
  { title: 'CIO，不再等闭源妥协。', desc: '从开源四件套到太一商业版信创离线交付，数据、模型与治理权始终掌握在自己手中。' },
]

const TIERS = [
  {
    code: 'SOLO',
    name: '桌面极客',
    price: '免费开源 · Apache 2.0',
    desc: '零 Java / 零 Python 快速体验极速桌面接管与多 CLI 编程。',
    features: [
      'MateDive 纯 Rust（p50 ≤ 25ms）',
      'MateOne 30 款 CLI / 16 ACP',
      '复用已有登录态或本地 Ollama',
      '零遥测、双按 Esc 急停',
    ],
    cta: '查看替代对比 →',
    href: '/guide/skydive-freefall-alternative',
    external: false,
    featured: false,
  },
  {
    code: 'TEAM',
    name: '敏捷数字员工',
    price: '免费开源 · Apache 2.0',
    desc: '单 JAR 快速为团队上线可审批、有记忆的数字员工。',
    features: [
      'MateClaw（太一开源版）',
      'Native + DSH 双引擎运行态',
      'LLM Wiki 双向知识库与引用',
      '8 大 IM 渠道 + 自动故障切流',
    ],
    cta: '访问 claw.mate.vip ↗',
    href: 'https://claw.mate.vip',
    external: true,
    featured: false,
  },
  {
    code: 'PLATFORM',
    name: '企业研发底座',
    price: '免费开源 · Apache 2.0',
    desc: '把多租户微服务与可控智能体中枢写进自家业务系统。',
    features: [
      'MateCloud 42 模块 / 27 Starter',
      'Spring Boot 4.2 + Dubbo 3.3',
      'mate-agent 18+ 加密模型池',
      'L2 HITL 审批与 DLP 审计',
    ],
    cta: '5 分钟快速开始 →',
    href: '/guide/quick-start',
    external: false,
    featured: false,
  },
  {
    code: 'ENTERPRISE',
    name: '太一智能体商业版',
    price: '商业授权 · 专属交付',
    desc: '面向央国企、集团型企业与高合规行业的数字员工旗舰。',
    features: [
      '企业本体中心与 ERP/OA 融合',
      '岗位化数字员工与智能体网络',
      '太一工作桌面端统一组织管控',
      '国产信创全栈 + 断网离线 + SLA',
    ],
    cta: '访问官方门户 mate.vip ↗',
    href: 'https://mate.vip',
    external: true,
    featured: true,
  },
]

const FAQS = [
  {
    q: 'MateCloud、MateClaw、MateOne、MateDive 四者是什么关系？必须全部部署吗？',
    a: '不需要。四者均独立开源并遵循 Apache 2.0 协议：MateDive 是纯 Rust 桌面智能体（p50 ≤ 25ms），MateOne 是 30 款编程 CLI 协同工作台，MateClaw（太一开源版）是单 JAR 多渠道数字员工平台，MateCloud 是多租户 DDD 微服务与 L2 审批底座。按需取用任意一款，需要联动时通过 MCP、OpenAI/Anthropic/Ollama 兼容协议与 ACP JSON-RPC 2.0 无缝打通。',
  },
  {
    q: '正在对比 OpenAI Skydive 和开源爆款 Freefall，应该怎么选？',
    a: 'OpenAI Skydive 体验出色但锁定闭源订阅；Freefall 是热门单机开源替代（MIT）。如果你想要零 Python / 零 JVM、p50 ≤ 25ms、可直接复用 Claude Code / Codex / Gemini CLI 登录态的纯 Rust 桌面执行体，选择 MateDive；若还要打通团队审批、8 渠道数字员工与企业微服务，请组合 MateOne + MateClaw + MateCloud。',
  },
  {
    q: '可以全程离线使用本地模型、零 API 成本运行吗？',
    a: '可以。MateDive 与 MateOne 原生支持 Ollama、LM Studio、vLLM；MateClaw 与 MateCloud 的模型池也原生支持 Ollama 内网协议并配备 SSRF 安全策略，敏感屏幕与业务数据可全程留在本机或企业内网。',
  },
  {
    q: '为什么把桌面端规划为 Rust / Tauri 2 而不是 Electron？',
    a: '复用系统原生 WebView 带来更低常驻内存与更小安装包体积，并通过 Rust 安全能力层直接对接本地沙箱、系统通知与命令白名单，同时零重写复用 mate-ui 的 Vue 3 + TypeScript 组件库。',
  },
  {
    q: 'MateCloud 的微服务与单体模式怎么切换？适合小团队吗？',
    a: '非常适合。开发测试与中小团队可通过 Maven Profile `-Pmonolith` 以单体形态一键启动全部能力，零 Nacos/RPC 运维负担；业务规模扩大后无缝切回 Spring Cloud 2026 + Dubbo 3.3 分布式集群，业务代码零分叉。',
  },
  {
    q: '如何保证智能体不会误操作生产环境？',
    a: '系统严格实行 L0/L1/L2 风险分级：只读查询自动执行，高风险生产变更（灰度切流、限流规则、超时覆盖等）强制触发 HITL 人工审批并要求回滚预案，同时禁止会话级永久免审；API Key 采用 AES-256-GCM 加密，全程留存 DLP 审计日志。',
  },
  {
    q: '与早期 mate-ai 模块有什么区别？',
    a: '早期耦合在业务库中的 mate-ai 已经移除，升级为独立微服务 mate-agent（:9070），具备 18 大厂商多协议模型池、真实多轮对话、Team-as-Agent 并行协作、知识库 RAG、三层记忆与完整治理面板。',
  },
  {
    q: '什么时候应该升级到太一智能体商业版？',
    a: '当企业进入集团级多组织权责治理、ERP/OA/CRM 与企业本体中心深度融合、全员太一工作桌面端下发、国产 CPU/OS/数据库/中间件全栈信创适配、完全断网气隙离线交付及原厂 SLA 服务保障阶段时，推荐访问 https://mate.vip 咨询太一智能体商业版。',
  },
]
const openFaq = ref(0)
</script>

<style scoped>
/* ==================== DESIGN TOKENS ==================== */
.ml-landing {
  --ml-ink-bg: #0e1117;
  --ml-ink-surface: #161b26;
  --ml-ink-border: rgba(255, 255, 255, 0.12);
  --ml-ink-text: #f5f7fb;
  --ml-ink-muted: #9aa4b8;
  --ml-ink-grid: rgba(255, 255, 255, 0.045);

  --ml-paper-bg: #f5f6fa;
  --ml-paper-surface: #ffffff;
  --ml-paper-border: #e3e7ef;
  --ml-paper-text: #101828;
  --ml-paper-muted: #5b6578;
  --ml-paper-dot: rgba(16, 24, 40, 0.08);

  --ml-brand: #155aef;
  --ml-brand-2: #296dff;
  --ml-emerald: #00cc8c;
  --ml-cyan: #36b0e2;
  --ml-amber: #f79009;
  --ml-mono: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;

  position: relative;
  overflow-x: clip;
  width: 100%;
  font-family: var(--vp-font-family-base);
}

.ml-container {
  position: relative;
  z-index: 2;
  max-width: 1180px;
  margin: 0 auto;
  padding: 0 24px;
}

.ml-band {
  position: relative;
  padding: 88px 0;
  overflow: hidden;
}

.ml-ink {
  background-color: var(--ml-ink-bg);
  background-image:
    linear-gradient(to right, var(--ml-ink-grid) 1px, transparent 1px),
    linear-gradient(to bottom, var(--ml-ink-grid) 1px, transparent 1px);
  background-size: 40px 40px;
  color: var(--ml-ink-text);
}

.ml-paper {
  background-color: var(--ml-paper-bg);
  background-image: radial-gradient(var(--ml-paper-dot) 1px, transparent 1px);
  background-size: 20px 20px;
  color: var(--ml-paper-text);
}

/* 背景水印大数字 */
.ml-watermark {
  position: absolute;
  top: 24px;
  right: max(20px, calc((100% - 1220px) / 2));
  font-family: var(--ml-mono);
  font-size: clamp(96px, 14vw, 180px);
  font-weight: 800;
  line-height: 0.9;
  color: transparent;
  -webkit-text-stroke: 1.5px rgba(21, 90, 239, 0.14);
  pointer-events: none;
  user-select: none;
  z-index: 1;
}

.ml-wm-dark {
  -webkit-text-stroke: 1.5px rgba(255, 255, 255, 0.08);
}

/* 切角语言 */
.ml-chamfer {
  clip-path: polygon(0 0, calc(100% - 12px) 0, 100% 12px, 100% 100%, 0 100%);
}
.ml-chamfer-sm {
  clip-path: polygon(0 0, calc(100% - 8px) 0, 100% 8px, 100% 100%, 0 100%);
}
.ml-chamfer-lg {
  clip-path: polygon(0 0, calc(100% - 20px) 0, 100% 20px, 100% 100%, 0 100%);
}

/* 眉题与标题 */
.ml-kicker {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-family: var(--ml-mono);
  font-size: 11.5px;
  font-weight: 700;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  margin-bottom: 16px;
}

.ml-kicker-dark {
  color: var(--ml-emerald);
}

.ml-kicker-light {
  color: var(--ml-brand);
}

.ml-kicker-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ml-emerald);
  box-shadow: 0 0 10px rgba(0, 204, 140, 0.8);
}

.ml-kicker-rule {
  display: inline-block;
  width: 48px;
  height: 1px;
  background: currentColor;
  opacity: 0.45;
}

.ml-section-head {
  max-width: 760px;
  margin-bottom: 40px;
}

.ml-h2 {
  margin: 0 0 14px;
  font-size: clamp(28px, 4vw, 42px);
  font-weight: 800;
  line-height: 1.18;
  letter-spacing: -0.025em;
  color: var(--ml-paper-text);
  border: none;
  padding: 0;
}

.ml-h2-dark {
  color: var(--ml-ink-text);
}

.ml-sub {
  margin: 0;
  font-size: 15.5px;
  line-height: 1.72;
  color: var(--ml-paper-muted);
}

.ml-sub-dark {
  color: var(--ml-ink-muted);
}

.ml-sub code {
  font-family: var(--ml-mono);
  font-size: 0.9em;
  padding: 1px 6px;
  border-radius: 4px;
  background: rgba(21, 90, 239, 0.1);
  color: var(--ml-brand);
}

/* 按钮 */
.ml-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 11px 20px;
  font-size: 14px;
  font-weight: 700;
  text-decoration: none;
  transition: transform 0.18s ease, background 0.18s ease, border-color 0.18s ease, filter 0.18s ease;
  white-space: nowrap;
  cursor: pointer;
}

.ml-btn:hover {
  transform: translateY(-2px);
}

.ml-btn-brand {
  background: linear-gradient(120deg, var(--ml-brand) 0%, var(--ml-brand-2) 100%);
  color: #fff;
}

.ml-btn-brand:hover {
  filter: brightness(1.08);
}

.ml-btn-ghost-dark {
  border: 1px solid rgba(255, 255, 255, 0.24);
  background: rgba(255, 255, 255, 0.06);
  color: #f5f7fb;
}

.ml-btn-ghost-dark:hover {
  border-color: var(--ml-emerald);
  background: rgba(0, 204, 140, 0.12);
}

.ml-btn-link-dark {
  padding: 11px 8px;
  color: var(--ml-ink-muted);
}
.ml-btn-link-dark:hover {
  color: #fff;
}

.ml-btn-light {
  background: #f5f7fb;
  color: #0e1117;
}
.ml-btn-light:hover {
  background: #fff;
}

.ml-btn-outline-light {
  border: 1px solid var(--ml-paper-border);
  background: var(--ml-paper-surface);
  color: var(--ml-paper-text);
}
.ml-btn-outline-light:hover {
  border-color: var(--ml-brand);
  color: var(--ml-brand);
}

.ml-btn-dark {
  background: #0e1117;
  color: #fff;
}
.ml-btn-dark:hover {
  background: #1a2130;
}

.ml-btn-outline-white {
  border: 1px solid rgba(255, 255, 255, 0.45);
  background: rgba(255, 255, 255, 0.08);
  color: #fff;
}
.ml-btn-outline-white:hover {
  background: rgba(255, 255, 255, 0.18);
}

.ml-btn-link-white {
  padding: 11px 8px;
  color: rgba(255, 255, 255, 0.88);
}
.ml-btn-link-white:hover {
  color: #fff;
}

/* ==================== 00 · HERO ==================== */
.ml-hero {
  padding: 76px 0 92px;
  background-image:
    radial-gradient(50% 60% at 82% 20%, rgba(21, 90, 239, 0.28), transparent 70%),
    radial-gradient(40% 50% at 15% 85%, rgba(0, 204, 140, 0.16), transparent 70%),
    linear-gradient(to right, var(--ml-ink-grid) 1px, transparent 1px),
    linear-gradient(to bottom, var(--ml-ink-grid) 1px, transparent 1px);
  background-size: auto, auto, 40px 40px, 40px 40px;
}

.ml-hero-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.18fr) minmax(0, 0.92fr);
  gap: 44px;
  align-items: center;
}

.ml-hero-title {
  margin: 0 0 22px;
  font-size: clamp(32px, 3.8vw, 50px);
  font-weight: 850;
  line-height: 1.15;
  letter-spacing: -0.03em;
  color: #ffffff;
}

.ml-hero-line {
  display: block;
}

@media (min-width: 961px) {
  .ml-hero-line {
    white-space: nowrap;
  }
}

.ml-accent-text {
  background: linear-gradient(120deg, #2af598 0%, #36b0e2 48%, #528bff 100%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.ml-hero-lead {
  margin: 0 0 28px;
  font-size: 16.5px;
  line-height: 1.72;
  color: #b5bfd3;
  max-width: 560px;
}

.ml-hero-lead strong {
  color: #ffffff;
}

.ml-hero-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-bottom: 28px;
}

.ml-hero-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 18px;
  font-family: var(--ml-mono);
  font-size: 11.5px;
  color: #9aa4b8;
}

.ml-hero-meta span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.ml-diamond {
  width: 6px;
  height: 6px;
  background: var(--ml-emerald);
  transform: rotate(45deg);
  display: inline-block;
}

/* 右侧终端卡 */
.ml-terminal-card {
  border: 1px solid rgba(255, 255, 255, 0.16);
  background: #141924;
  box-shadow: 0 28px 60px rgba(0, 0, 0, 0.45);
  overflow: hidden;
}

.ml-term-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
  background: rgba(255, 255, 255, 0.03);
  font-family: var(--ml-mono);
  font-size: 11px;
}

.ml-term-status {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: #e6ecf8;
  font-weight: 700;
}

.ml-pulse {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ml-emerald);
  box-shadow: 0 0 8px var(--ml-emerald);
}

.ml-term-tag {
  color: var(--ml-emerald);
}

.ml-term-screen {
  padding: 10px;
  background: #0d1017;
}

.ml-term-screen img {
  display: block;
  width: 100%;
  height: auto;
  border-radius: 6px;
  border: 1px solid rgba(255, 255, 255, 0.08);
}

.ml-term-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  border-top: 1px solid rgba(255, 255, 255, 0.1);
}

.ml-metric {
  padding: 12px 10px;
  text-align: center;
  border-right: 1px solid rgba(255, 255, 255, 0.08);
}
.ml-metric:last-child {
  border-right: none;
}

.ml-metric-val {
  display: block;
  font-family: var(--ml-mono);
  font-size: 13px;
  font-weight: 800;
  color: #fff;
}

.ml-metric-lbl {
  display: block;
  margin-top: 2px;
  font-size: 10.5px;
  color: #9aa4b8;
}

/* ==================== MARQUEE ==================== */
.ml-marquee-wrap {
  position: relative;
  z-index: 4;
  margin: -22px -20px -22px;
  transform: rotate(-1.1deg);
  pointer-events: none;
}

.ml-marquee {
  background: linear-gradient(90deg, #155aef 0%, #0f62d6 50%, #009f74 100%);
  color: #fff;
  padding: 11px 0;
  overflow: hidden;
  border-top: 1px solid rgba(255, 255, 255, 0.25);
  border-bottom: 1px solid rgba(255, 255, 255, 0.25);
  box-shadow: 0 10px 24px rgba(21, 90, 239, 0.22);
}

.ml-marquee-track {
  display: flex;
  width: max-content;
  animation: ml-scroll 34s linear infinite;
}

.ml-marquee-item {
  display: inline-flex;
  align-items: center;
  gap: 20px;
  padding-right: 20px;
  font-family: var(--ml-mono);
  font-size: 12px;
  letter-spacing: 0.1em;
  white-space: nowrap;
}

.ml-marquee-sep {
  font-style: normal;
  font-size: 9px;
  opacity: 0.7;
}

@keyframes ml-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(-50%); }
}

@media (prefers-reduced-motion: reduce) {
  .ml-marquee-track {
    animation: none;
  }
}

/* ==================== 01 · PREVIEW ==================== */
.ml-preview-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 20px;
}

.ml-tab {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 9px 15px;
  border: 1px solid var(--ml-paper-border);
  background: var(--ml-paper-surface);
  color: var(--ml-paper-muted);
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.18s ease;
}

.ml-tab:hover {
  border-color: var(--ml-brand);
  color: var(--ml-brand);
}

.ml-tab.active {
  background: var(--ml-brand);
  border-color: var(--ml-brand);
  color: #fff;
}

.ml-tab-num {
  font-family: var(--ml-mono);
  font-size: 11px;
  opacity: 0.7;
}

.ml-preview-stage {
  display: grid;
  grid-template-columns: minmax(0, 0.92fr) minmax(0, 1.38fr);
  gap: 28px;
  align-items: center;
  padding: 28px;
  border: 1px solid var(--ml-paper-border);
  background: var(--ml-paper-surface);
  box-shadow: 0 12px 30px rgba(16, 24, 40, 0.06);
  margin-bottom: 26px;
}

.ml-mono-badge {
  display: inline-block;
  font-family: var(--ml-mono);
  font-size: 11px;
  font-weight: 700;
  padding: 3px 9px;
  background: rgba(21, 90, 239, 0.1);
  color: var(--ml-brand);
  margin-bottom: 12px;
}

.ml-preview-info h3 {
  margin: 0 0 10px;
  font-size: 22px;
  font-weight: 750;
  line-height: 1.32;
  color: var(--ml-paper-text);
}

.ml-preview-info p {
  margin: 0 0 14px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--ml-paper-muted);
}

.ml-check-list {
  margin: 0 0 20px;
  padding-left: 18px;
  font-size: 13.5px;
  line-height: 1.85;
  color: var(--ml-paper-text);
}

.ml-preview-links {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.ml-preview-shot :deep(.sg-wrap) {
  margin: 0;
}

.ml-three-cols {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
  margin-bottom: 20px;
}

.ml-col-card {
  padding: 20px 22px;
  border-top: 2px solid var(--ml-brand);
  background: var(--ml-paper-surface);
  border-right: 1px solid var(--ml-paper-border);
  border-bottom: 1px solid var(--ml-paper-border);
  border-left: 1px solid var(--ml-paper-border);
}

.ml-col-idx {
  font-family: var(--ml-mono);
  font-size: 11px;
  font-weight: 700;
  color: var(--ml-brand);
}

.ml-col-card h4 {
  margin: 6px 0 8px;
  font-size: 16px;
  font-weight: 700;
  color: var(--ml-paper-text);
}

.ml-col-card p {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--ml-paper-muted);
}

.ml-reassure-strip {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
  padding: 18px 22px;
  border: 1px dashed var(--ml-paper-border);
  background: rgba(21, 90, 239, 0.04);
}

.ml-reassure-strip strong {
  display: block;
  font-size: 13.5px;
  color: var(--ml-paper-text);
  margin-bottom: 2px;
}

.ml-reassure-strip span {
  font-size: 12.5px;
  color: var(--ml-paper-muted);
}

/* ==================== 02 · HARNESS & FLOW ==================== */
.ml-harness-top {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 0.85fr);
  gap: 36px;
  align-items: center;
  margin-bottom: 28px;
}

.ml-deck {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.ml-deck-card {
  padding: 16px;
  border: 1px solid var(--ml-ink-border);
  background: var(--ml-ink-surface);
  transition: transform 0.2s ease, border-color 0.2s ease;
}

.ml-deck-card:hover {
  transform: translateY(-3px);
  border-color: var(--ml-emerald);
}

.ml-deck-tag {
  display: inline-block;
  font-family: var(--ml-mono);
  font-size: 10px;
  font-weight: 700;
  color: var(--ml-emerald);
  margin-bottom: 6px;
}

.ml-deck-card b {
  display: block;
  font-size: 14.5px;
  color: #fff;
  margin-bottom: 2px;
}

.ml-deck-card small {
  font-size: 12px;
  color: var(--ml-ink-muted);
}

.ml-router-slot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 14px 20px;
  border: 1px solid rgba(0, 204, 140, 0.35);
  background: rgba(0, 204, 140, 0.06);
  margin-bottom: 28px;
}

.ml-router-lbl {
  font-family: var(--ml-mono);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.1em;
  color: var(--ml-emerald);
}

.ml-router-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ml-router-pills span {
  font-family: var(--ml-mono);
  font-size: 11px;
  font-weight: 700;
  padding: 4px 10px;
  border: 1px solid rgba(255, 255, 255, 0.18);
  background: rgba(14, 17, 23, 0.7);
  color: #f5f7fb;
}

.ml-flow-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 28px minmax(0, 1fr) 28px minmax(0, 1fr);
  gap: 12px;
  align-items: stretch;
  margin-bottom: 20px;
}

.ml-flow-card {
  display: flex;
  flex-direction: column;
  padding: 22px;
  border: 1px solid var(--ml-ink-border);
  background: var(--ml-ink-surface);
}

.ml-flow-accent {
  border-color: rgba(21, 90, 239, 0.55);
  background: linear-gradient(160deg, rgba(21, 90, 239, 0.16) 0%, #161b26 70%);
}

.ml-flow-step {
  font-family: var(--ml-mono);
  font-size: 11px;
  font-weight: 700;
  color: var(--ml-cyan);
  margin-bottom: 10px;
}

.ml-flow-card h4 {
  margin: 0 0 8px;
  font-size: 17px;
  font-weight: 750;
  color: #fff;
}

.ml-flow-card p {
  margin: 0 0 16px;
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--ml-ink-muted);
  flex: 1;
}

.ml-flow-foot {
  font-family: var(--ml-mono);
  font-size: 10.5px;
  color: var(--ml-emerald);
  letter-spacing: 0.08em;
}

.ml-flow-arrow {
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: var(--ml-mono);
  font-size: 20px;
  color: var(--ml-emerald);
}

.ml-blueprint-foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 12px 18px;
  border-left: 3px solid var(--ml-emerald);
  background: rgba(255, 255, 255, 0.04);
  font-family: var(--ml-mono);
  font-size: 11.5px;
  letter-spacing: 0.08em;
  color: var(--ml-ink-muted);
}

.ml-blueprint-foot b {
  color: #fff;
}

/* ==================== 03 · ACCESS & BENTO ==================== */
.ml-access-table {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  border: 1px solid var(--ml-paper-border);
  background: var(--ml-paper-surface);
  overflow: hidden;
  margin-bottom: 20px;
}

.ml-access-cell {
  padding: 22px 24px;
  border-right: 1px solid var(--ml-paper-border);
  border-bottom: 1px solid var(--ml-paper-border);
}

.ml-access-cell:nth-child(2n) {
  border-right: none;
}

.ml-access-cell:nth-last-child(-n + 2) {
  border-bottom: none;
}

.ml-access-k {
  display: block;
  font-size: 15.5px;
  font-weight: 750;
  color: var(--ml-paper-text);
  margin-bottom: 6px;
}

.ml-access-cell p {
  margin: 0 0 10px;
  font-size: 13.5px;
  line-height: 1.6;
  color: var(--ml-paper-muted);
}

.ml-access-tag {
  font-family: var(--ml-mono);
  font-size: 11px;
  font-weight: 700;
  color: var(--ml-brand);
}

.ml-callout-hot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding: 18px 22px;
  border-left: 4px solid var(--ml-brand);
  border-top: 1px solid rgba(21, 90, 239, 0.25);
  border-right: 1px solid rgba(21, 90, 239, 0.25);
  border-bottom: 1px solid rgba(21, 90, 239, 0.25);
  background: linear-gradient(90deg, rgba(21, 90, 239, 0.09) 0%, var(--ml-paper-surface) 70%);
  text-decoration: none;
  margin-bottom: 26px;
  transition: transform 0.18s ease, border-color 0.18s ease;
}

.ml-callout-hot:hover {
  transform: translateY(-2px);
  border-color: var(--ml-brand);
}

.ml-callout-left {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  font-size: 14px;
  color: var(--ml-paper-muted);
}

.ml-callout-left strong {
  color: var(--ml-paper-text);
}

.ml-hot-pill {
  font-family: var(--ml-mono);
  font-size: 10px;
  font-weight: 800;
  padding: 2px 8px;
  background: var(--ml-brand);
  color: #fff;
  letter-spacing: 0.08em;
}

.ml-callout-cta {
  flex-shrink: 0;
  font-size: 13.5px;
  font-weight: 700;
  color: var(--ml-brand);
  white-space: nowrap;
}

.ml-bento {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
}

.ml-bento-card {
  display: flex;
  flex-direction: column;
  padding: 24px;
  border-top: 2px solid var(--ml-brand);
  border-right: 1px solid var(--ml-paper-border);
  border-bottom: 1px solid var(--ml-paper-border);
  border-left: 1px solid var(--ml-paper-border);
  background: var(--ml-paper-surface);
}

.ml-bento-card.wide {
  grid-column: span 2;
}

.ml-bento-tag {
  font-family: var(--ml-mono);
  font-size: 10.5px;
  font-weight: 700;
  letter-spacing: 0.08em;
  color: var(--ml-brand);
  margin-bottom: 8px;
}

.ml-bento-card h3 {
  margin: 0 0 8px;
  font-size: 19px;
  font-weight: 750;
  color: var(--ml-paper-text);
}

.ml-bento-card p {
  margin: 0 0 14px;
  font-size: 13.5px;
  line-height: 1.7;
  color: var(--ml-paper-muted);
  flex: 1;
}

.ml-text-link {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--ml-brand);
  text-decoration: none;
}

.ml-text-link:hover {
  text-decoration: underline;
}

/* ==================== 04 · ECOSYSTEM FOUR PILLARS ==================== */
.ml-eco-split {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(0, 0.9fr);
  gap: 24px;
  align-items: start;
  margin-bottom: 32px;
}

.ml-eco-four {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.ml-eco-tile {
  display: flex;
  flex-direction: column;
  padding: 20px;
  border: 1px solid var(--ml-ink-border);
  background: var(--ml-ink-surface);
  transition: transform 0.2s ease, border-color 0.2s ease;
}

.ml-eco-tile:hover {
  transform: translateY(-2px);
  border-color: var(--ml-emerald);
}

.ml-eco-tile-top {
  margin-bottom: 10px;
}

.ml-eco-tile-tag {
  font-family: var(--ml-mono);
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.06em;
  padding: 3px 8px;
}
.ml-eco-tile-tag.blue { background: rgba(41, 109, 255, 0.22); color: #84adff; }
.ml-eco-tile-tag.amber { background: rgba(247, 144, 9, 0.2); color: #fdb022; }
.ml-eco-tile-tag.cyan { background: rgba(54, 176, 226, 0.2); color: #67d0fa; }
.ml-eco-tile-tag.green { background: rgba(0, 204, 140, 0.2); color: #47e0af; }

.ml-eco-tile h3 {
  margin: 0 0 8px;
  font-size: 18px;
  font-weight: 750;
  color: #fff;
}

.ml-eco-tile p {
  margin: 0 0 16px;
  font-size: 13px;
  line-height: 1.65;
  color: var(--ml-ink-muted);
  flex: 1;
}

.ml-eco-tile-links {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 13px;
  font-weight: 650;
}

.ml-eco-a {
  color: var(--ml-ink-muted);
  text-decoration: none;
}
.ml-eco-a:hover {
  color: #fff;
}
.ml-eco-a.primary {
  color: var(--ml-emerald);
}

.ml-eco-acc {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.ml-acc-item {
  width: 100%;
  text-align: left;
  padding: 16px 18px;
  border: 1px solid var(--ml-ink-border);
  background: var(--ml-ink-surface);
  color: #fff;
  cursor: pointer;
  transition: border-color 0.16s ease;
}

.ml-acc-item:hover,
.ml-acc-item.open {
  border-color: var(--ml-emerald);
}

.ml-acc-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.ml-acc-code {
  font-family: var(--ml-mono);
  font-size: 10.5px;
  font-weight: 700;
  color: var(--ml-emerald);
  min-width: 58px;
}

.ml-acc-title {
  flex: 1;
  font-size: 14.5px;
  font-weight: 700;
}

.ml-acc-plus {
  font-family: var(--ml-mono);
  font-size: 18px;
  color: var(--ml-ink-muted);
}

.ml-acc-body {
  margin: 10px 0 0 70px;
  font-size: 13px;
  line-height: 1.65;
  color: var(--ml-ink-muted);
}

.ml-quote-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding-top: 22px;
  border-top: 1px solid var(--ml-ink-border);
}

.ml-motto {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: #d6deee;
}

/* ==================== 05 · TRUST & 07 · FAQ ==================== */
.ml-split-sticky {
  display: grid;
  grid-template-columns: minmax(0, 0.78fr) minmax(0, 1.22fr);
  gap: 44px;
  align-items: start;
}

.ml-sticky-left .ml-btn {
  margin-top: 20px;
}

.ml-sticky-left .ml-text-link {
  display: inline-block;
  margin-top: 14px;
}

.ml-trust-list {
  display: flex;
  flex-direction: column;
}

.ml-trust-row {
  display: grid;
  grid-template-columns: 72px minmax(0, 1fr);
  gap: 16px;
  padding: 22px 0;
  border-bottom: 1px solid var(--ml-paper-border);
}

.ml-trust-row:first-child {
  padding-top: 0;
}

.ml-trust-num {
  font-family: var(--ml-mono);
  font-size: 40px;
  font-weight: 800;
  line-height: 1;
  color: transparent;
  -webkit-text-stroke: 1.5px var(--ml-brand);
}

.ml-trust-row h3 {
  margin: 0 0 6px;
  font-size: 18px;
  font-weight: 750;
  color: var(--ml-paper-text);
}

.ml-trust-row p {
  margin: 0;
  font-size: 14px;
  line-height: 1.68;
  color: var(--ml-paper-muted);
}

/* ==================== MANIFESTO ==================== */
.ml-manifesto {
  background: linear-gradient(135deg, #0b2e8a 0%, #155aef 52%, #0a8d6e 100%);
  color: #fff;
  padding: 76px 0;
}

.ml-mono-light {
  display: inline-block;
  font-family: var(--ml-mono);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.12em;
  opacity: 0.85;
  margin-bottom: 12px;
}

.ml-manifesto-head h2 {
  margin: 0 0 30px;
  font-size: clamp(28px, 4vw, 44px);
  font-weight: 850;
  letter-spacing: -0.025em;
  color: #fff;
  border: none;
  padding: 0;
}

.ml-manifesto-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.ml-manifesto-card {
  padding: 24px;
  background: rgba(10, 14, 24, 0.42);
  border: 1px solid rgba(255, 255, 255, 0.22);
  backdrop-filter: blur(8px);
}

.ml-manifesto-card h3 {
  margin: 0 0 8px;
  font-size: 19px;
  font-weight: 750;
  color: #fff;
}

.ml-manifesto-card p {
  margin: 0;
  font-size: 14px;
  line-height: 1.65;
  color: rgba(255, 255, 255, 0.86);
}

/* ==================== 06 · TIERS ==================== */
.ml-tier-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.ml-tier-card {
  display: flex;
  flex-direction: column;
  padding: 22px;
  border: 1px solid var(--ml-ink-border);
  background: var(--ml-ink-surface);
}

.ml-tier-card.featured {
  border-color: var(--ml-emerald);
  background: linear-gradient(165deg, rgba(21, 90, 239, 0.28) 0%, rgba(0, 204, 140, 0.12) 48%, #161b26 100%);
  box-shadow: 0 18px 40px rgba(0, 0, 0, 0.35);
}

.ml-tier-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.ml-tier-code {
  font-family: var(--ml-mono);
  font-size: 11px;
  font-weight: 800;
  letter-spacing: 0.1em;
  color: var(--ml-emerald);
}

.ml-tier-flag {
  font-family: var(--ml-mono);
  font-size: 10px;
  font-weight: 700;
  padding: 2px 7px;
  background: var(--ml-emerald);
  color: #0e1117;
}

.ml-tier-card h3 {
  margin: 0 0 6px;
  font-size: 20px;
  font-weight: 750;
  color: #fff;
}

.ml-tier-price {
  font-family: var(--ml-mono);
  font-size: 12px;
  color: #b5bfd3;
  margin-bottom: 10px;
}

.ml-tier-desc {
  margin: 0 0 14px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--ml-ink-muted);
}

.ml-tier-list {
  margin: 0 0 20px;
  padding-left: 16px;
  font-size: 12.8px;
  line-height: 1.8;
  color: #dde4f2;
  flex: 1;
}

.ml-tier-btn {
  width: 100%;
  font-size: 13px;
  padding: 10px 12px;
}

/* ==================== 07 · FAQ ==================== */
.ml-faq-list {
  display: flex;
  flex-direction: column;
  border-top: 1px solid var(--ml-paper-border);
}

.ml-faq-item {
  width: 100%;
  text-align: left;
  padding: 18px 4px;
  border: none;
  border-bottom: 1px solid var(--ml-paper-border);
  background: transparent;
  cursor: pointer;
}

.ml-faq-q {
  display: flex;
  align-items: center;
  gap: 14px;
}

.ml-faq-num {
  font-family: var(--ml-mono);
  font-size: 12px;
  font-weight: 700;
  color: var(--ml-brand);
  min-width: 24px;
}

.ml-faq-text {
  flex: 1;
  font-size: 15.5px;
  font-weight: 700;
  line-height: 1.45;
  color: var(--ml-paper-text);
}

.ml-faq-icon {
  font-family: var(--ml-mono);
  font-size: 18px;
  color: var(--ml-paper-muted);
}

.ml-faq-a {
  margin: 12px 0 2px 38px;
  font-size: 14px;
  line-height: 1.75;
  color: var(--ml-paper-muted);
}

/* ==================== CLOSING CTA ==================== */
.ml-closing {
  background: linear-gradient(125deg, #0b2e8a 0%, #155aef 45%, #00a878 100%);
  color: #fff;
  padding: 84px 0;
  text-align: center;
}

.ml-closing-eyebrow {
  font-family: var(--ml-mono);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.2em;
  opacity: 0.85;
  margin-bottom: 14px;
}

.ml-closing-title {
  margin: 0 auto 14px;
  max-width: 820px;
  font-size: clamp(28px, 4.4vw, 48px);
  font-weight: 850;
  line-height: 1.16;
  letter-spacing: -0.025em;
  color: #fff;
  border: none;
  padding: 0;
}

.ml-closing-sub {
  margin: 0 auto 28px;
  max-width: 600px;
  font-size: 16px;
  line-height: 1.65;
  color: rgba(255, 255, 255, 0.88);
}

.ml-closing-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  align-items: center;
  gap: 12px;
}

/* ==================== RESPONSIVE ==================== */
@media (max-width: 1080px) {
  .ml-tier-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .ml-eco-split {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 960px) {
  .ml-band {
    padding: 64px 0;
  }
  .ml-hero-grid,
  .ml-preview-stage,
  .ml-harness-top,
  .ml-split-sticky {
    grid-template-columns: 1fr;
  }
  .ml-flow-grid {
    grid-template-columns: 1fr;
  }
  .ml-flow-arrow {
    transform: rotate(90deg);
    height: 22px;
  }
  .ml-bento {
    grid-template-columns: 1fr;
  }
  .ml-bento-card.wide {
    grid-column: span 1;
  }
  .ml-three-cols,
  .ml-reassure-strip,
  .ml-access-table,
  .ml-manifesto-grid {
    grid-template-columns: 1fr;
  }
  .ml-access-cell {
    border-right: none;
    border-bottom: 1px solid var(--ml-paper-border) !important;
  }
  .ml-access-cell:last-child {
    border-bottom: none !important;
  }
  .ml-callout-hot {
    flex-direction: column;
    align-items: flex-start;
  }
}

@media (max-width: 640px) {
  .ml-eco-four,
  .ml-tier-grid,
  .ml-deck {
    grid-template-columns: 1fr;
  }
  .ml-term-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .ml-trust-row {
    grid-template-columns: 52px minmax(0, 1fr);
  }
  .ml-trust-num {
    font-size: 30px;
  }
}
</style>
