<template>
  <section class="eco-section" aria-labelledby="eco-heading">
    <div class="eco-head">
      <div class="eco-eyebrow">MATEAIX ECOSYSTEM</div>
      <h2 id="eco-heading">不是又一个聊天框，而是一整套开源 AI 操作系统</h2>
      <p>
        从 25ms 纯 Rust 桌面接管、30 款编程 CLI 协同、8 渠道数字员工到企业级多租户微服务底座——四款 Apache 2.0 开源项目各自独立、协议互通，并向上演进至面向央国企与高合规行业的太一智能体商业版。
      </p>
      <a href="/guide/skydive-freefall-alternative" class="eco-hot-strip">
        <span class="eco-hot-badge">HOT TOPIC</span>
        <span class="eco-hot-text">正在评估 OpenAI Skydive 或 Freefall？查看纯 Rust 桌面智能体到企业级数字员工全栈对比</span>
        <span class="eco-hot-arrow">→</span>
      </a>
    </div>

    <div class="eco-grid">
      <article class="eco-card">
        <div class="eco-card-top">
          <span class="eco-tag">云端底座 · Apache 2.0</span>
          <span class="eco-current">当前文档站</span>
        </div>
        <h3>MateCloud</h3>
        <p class="eco-desc">
          Java 21 + Spring Boot 4.2 + DDD 多租户微服务脚手架，内置独立智能体平台 <code>mate-agent</code>，提供 18 大厂商模型池、多专家协同、RAG 与 HITL 审批运维。
        </p>
        <ul class="eco-points">
          <li>微服务集群 / 单体双形态一键切换</li>
          <li>27 个即插即用 Starter 与五层配置体系</li>
          <li><code>mate --mcp</code> 原生工程闭环</li>
        </ul>
        <div class="eco-actions">
          <a href="/guide/quick-start" class="eco-btn primary">快速开始</a>
          <a href="/guide/ecosystem" class="eco-btn alt">生态全景</a>
        </div>
      </article>

      <article class="eco-card">
        <div class="eco-card-top">
          <span class="eco-tag amber">数字员工 · 太一开源版</span>
        </div>
        <h3>MateClaw</h3>
        <p class="eco-desc">
          可插拔 Agent Runtime 与数字员工平台（Java 21 + Spring Boot 4.2 + Spring AI 2.1 + AgentScope Java + DSH），单 JAR 开箱即用，支持多供应商自动故障转移与多用户审批审计。
        </p>
        <ul class="eco-points">
          <li>Native AgentScope + DSH 双引擎运行态</li>
          <li>LLM Wiki 双向知识库与多供应商自动切流</li>
          <li>五端触达：Web / 桌面 / 嵌入组件 / 8 大 IM / 插件</li>
        </ul>
        <div class="eco-actions">
          <a
            href="https://claw.mate.vip"
            target="_blank"
            rel="noopener noreferrer"
            class="eco-btn primary"
          >
            官网 claw.mate.vip ↗
          </a>
          <a
            href="https://github.com/mateaix/mateclaw"
            target="_blank"
            rel="noopener noreferrer"
            class="eco-btn alt"
          >
            GitHub ↗
          </a>
          <a href="/guide/ecosystem#mateclaw" class="eco-btn alt">了解详情</a>
        </div>
      </article>

      <article class="eco-card">
        <div class="eco-card-top">
          <span class="eco-tag cyan">研发工作台 · Rust + Tauri + Java</span>
        </div>
        <h3>MateOne</h3>
        <p class="eco-desc">
          用任意模型驱动任意本机编程 CLI 的多智能体研发工作台。内置 Rust 四协议桥接与本机密钥脱敏，个人单机免 Java 开箱即用，团队可按需接入企业服务端。
        </p>
        <ul class="eco-points">
          <li>30 款本机编程 CLI（16 款 ACP 暖连接）</li>
          <li>Arena 盲测、行级 Diff 与共识辩论</li>
          <li>隔离 Git Worktree 并行协同与代码审查</li>
        </ul>
        <div class="eco-actions">
          <a
            href="https://github.com/mateaix/mateone"
            target="_blank"
            rel="noopener noreferrer"
            class="eco-btn primary"
          >
            GitHub ↗
          </a>
          <a href="/guide/ecosystem#mateone" class="eco-btn alt">了解协同</a>
        </div>
      </article>

      <article class="eco-card">
        <div class="eco-card-top">
          <span class="eco-tag green">桌面智能体 · Pure Rust</span>
        </div>
        <h3>MateDive</h3>
        <p class="eco-desc">
          纯 Rust 本地优先桌面自主智能体（零 Python / 零 JVM）。复用现有编程 CLI 登录态或本地模型，低延迟执行桌面 GUI 自动化操作，安全可控且原生支持 MCP。
        </p>
        <ul class="eco-points">
          <li>p50 ≤ 25ms 即时桌面指令响应</li>
          <li>悬浮胶囊 UI 与四档运行模式</li>
          <li>键鼠移动暂停、双按 Esc 急停与密码脱敏</li>
        </ul>
        <div class="eco-actions">
          <a
            href="https://github.com/mateaix/matedive"
            target="_blank"
            rel="noopener noreferrer"
            class="eco-btn primary"
          >
            GitHub ↗
          </a>
          <a href="/guide/ecosystem#matedive" class="eco-btn alt">了解协同</a>
        </div>
      </article>
    </div>

    <div class="eco-enterprise">
      <div class="eco-ent-copy">
        <span class="eco-ent-badge">ENTERPRISE EDITION · 商业化旗舰</span>
        <h3>太一智能体 · 企业商业版</h3>
        <p>
          面向央国企、集团型企业与高合规行业的可管控智能体与数字员工平台。基于开源技术底座，提供企业数据与本体中心深度融合、岗位化数字员工与智能体网络编排、太一工作桌面端、国产信创全栈适配、完全离线私有化交付与 SLA 专属技术支持。
        </p>
        <div class="eco-ent-chips">
          <span>企业本体与业务融合</span>
          <span>岗位化数字员工网络</span>
          <span>太一工作桌面端</span>
          <span>信创全栈与离线交付</span>
        </div>
      </div>
      <div class="eco-ent-actions">
        <a href="/guide/ecosystem#taiyi-commercial" class="eco-btn ent-primary">查看版本对比 →</a>
        <a
          href="https://mate.vip"
          target="_blank"
          rel="noopener noreferrer"
          class="eco-btn ent-alt"
        >
          访问官方门户 mate.vip ↗
        </a>
      </div>
    </div>
  </section>
</template>

<style scoped>
.eco-section {
  max-width: 1152px;
  margin: 56px auto 32px;
  padding: 0 24px;
}

.eco-head {
  text-align: center;
  max-width: 760px;
  margin: 0 auto 28px;
}

.eco-eyebrow {
  font-size: 11.5px;
  font-weight: 700;
  letter-spacing: 0.12em;
  color: var(--vp-c-brand-1);
  margin-bottom: 8px;
}

.eco-head h2 {
  margin: 0 0 10px;
  font-size: 28px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--vp-c-text-1);
  border-top: none;
  padding-top: 0;
}

.eco-head p {
  margin: 0;
  font-size: 14.5px;
  line-height: 1.65;
  color: var(--vp-c-text-2);
}

.eco-hot-strip {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  margin-top: 18px;
  padding: 8px 16px;
  border-radius: 999px;
  border: 1px solid rgba(21, 90, 239, 0.28);
  background: var(--vp-c-brand-softer);
  color: var(--vp-c-text-1);
  font-size: 13px;
  text-decoration: none;
  transition: all 0.18s ease;
  max-width: 100%;
}

.eco-hot-strip:hover {
  border-color: var(--vp-c-brand-1);
  background: var(--vp-c-brand-soft);
  transform: translateY(-1px);
}

.eco-hot-badge {
  flex-shrink: 0;
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.08em;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--vp-c-brand-1);
  color: #fff;
}

.eco-hot-text {
  font-weight: 500;
  line-height: 1.4;
}

.eco-hot-arrow {
  flex-shrink: 0;
  font-weight: 700;
  color: var(--vp-c-brand-1);
}

@media (max-width: 640px) {
  .eco-hot-strip {
    border-radius: 12px;
    text-align: left;
  }
}

.eco-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
  margin-bottom: 20px;
}

@media (max-width: 768px) {
  .eco-grid {
    grid-template-columns: 1fr;
  }
}

.eco-card {
  display: flex;
  flex-direction: column;
  padding: 22px;
  border-radius: 14px;
  border: 1px solid var(--vp-c-border);
  background: var(--vp-c-bg-elv);
  box-shadow: var(--vp-shadow-1);
  transition:
    transform 0.2s ease,
    border-color 0.2s ease,
    box-shadow 0.2s ease;
}

.eco-card:hover {
  transform: translateY(-3px);
  border-color: var(--vp-c-brand-1);
  box-shadow: var(--vp-shadow-3);
}

.eco-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 12px;
}

.eco-tag {
  display: inline-block;
  font-size: 11px;
  font-weight: 600;
  padding: 3px 9px;
  border-radius: 999px;
  background: var(--vp-c-brand-soft);
  color: var(--vp-c-brand-1);
}

.eco-tag.cyan {
  background: rgba(54, 176, 226, 0.14);
  color: #0b84b5;
}

.dark .eco-tag.cyan {
  color: #5cc9f5;
}

.eco-tag.green {
  background: var(--vp-c-green-soft);
  color: #0f8c52;
}

.dark .eco-tag.green {
  color: #36d98c;
}

.eco-tag.amber {
  background: var(--vp-c-yellow-soft);
  color: #b54708;
}

.dark .eco-tag.amber {
  color: #fdb022;
}

.eco-current {
  font-size: 11px;
  font-weight: 600;
  color: var(--vp-c-text-3);
}

.eco-card h3 {
  margin: 0 0 8px;
  font-size: 20px;
  font-weight: 700;
  color: var(--vp-c-text-1);
}

.eco-desc {
  margin: 0 0 12px;
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--vp-c-text-2);
}

.eco-points {
  margin: 0 0 18px;
  padding-left: 18px;
  font-size: 13px;
  line-height: 1.8;
  color: var(--vp-c-text-1);
  flex: 1;
}

.eco-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: auto;
}

.eco-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 8px 15px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
  transition: all 0.16s ease;
  white-space: nowrap;
}

.eco-btn.primary {
  background: var(--vp-c-brand-1);
  color: #fff;
}

.eco-btn.primary:hover {
  background: var(--vp-button-brand-hover-bg);
}

.eco-btn.alt {
  border: 1px solid var(--vp-c-border);
  background: var(--vp-c-bg-alt);
  color: var(--vp-c-text-1);
}

.eco-btn.alt:hover {
  border-color: var(--vp-c-brand-1);
  color: var(--vp-c-brand-1);
}

/* 企业商业版全宽高亮横幅卡 */
.eco-enterprise {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 28px;
  padding: 28px 32px;
  border-radius: 16px;
  border: 1px solid rgba(21, 90, 239, 0.28);
  background:
    radial-gradient(80% 140% at 100% 0%, rgba(0, 204, 140, 0.12), transparent 58%),
    linear-gradient(135deg, rgba(21, 90, 239, 0.08) 0%, rgba(54, 176, 226, 0.06) 55%, var(--vp-c-bg-alt) 100%);
  box-shadow: var(--vp-shadow-2);
}

.dark .eco-enterprise {
  border-color: rgba(82, 139, 255, 0.36);
  background:
    radial-gradient(80% 140% at 100% 0%, rgba(0, 204, 140, 0.14), transparent 58%),
    linear-gradient(135deg, rgba(47, 107, 241, 0.18) 0%, rgba(54, 176, 226, 0.08) 55%, var(--vp-c-bg-elv) 100%);
}

@media (max-width: 960px) {
  .eco-enterprise {
    flex-direction: column;
    align-items: flex-start;
    padding: 22px;
  }
}

.eco-ent-copy {
  max-width: 720px;
}

.eco-ent-badge {
  display: inline-block;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.08em;
  padding: 3px 10px;
  border-radius: 999px;
  background: rgba(21, 90, 239, 0.14);
  color: var(--vp-c-brand-1);
  margin-bottom: 10px;
}

.eco-ent-copy h3 {
  margin: 0 0 8px;
  font-size: 24px;
  font-weight: 700;
  letter-spacing: -0.015em;
  color: var(--vp-c-text-1);
}

.eco-ent-copy p {
  margin: 0 0 14px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--vp-c-text-2);
}

.eco-ent-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.eco-ent-chips span {
  font-size: 12px;
  font-weight: 600;
  padding: 4px 10px;
  border-radius: 8px;
  border: 1px solid var(--vp-c-border);
  background: var(--vp-c-bg-elv);
  color: var(--vp-c-text-1);
}

.eco-ent-actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 210px;
}

@media (max-width: 960px) {
  .eco-ent-actions {
    flex-direction: row;
    flex-wrap: wrap;
    min-width: 0;
  }
}

.eco-btn.ent-primary {
  background: linear-gradient(120deg, #155aef 0%, #296dff 100%);
  color: #fff;
  padding: 10px 18px;
  box-shadow: var(--vp-shadow-2);
}

.eco-btn.ent-primary:hover {
  filter: brightness(1.06);
}

.eco-btn.ent-alt {
  border: 1px solid var(--vp-c-brand-1);
  background: var(--vp-c-bg-elv);
  color: var(--vp-c-brand-1);
  padding: 9px 18px;
}

.eco-btn.ent-alt:hover {
  background: var(--vp-c-brand-soft);
}
</style>
