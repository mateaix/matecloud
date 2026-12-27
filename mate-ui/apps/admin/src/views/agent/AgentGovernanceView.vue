<template>
  <MatePageCard title="知识与治理" description="SRE 告警自愈闭环、边缘 Runner 反向 WS 隧道、RAG 手册检索与租户 Token 配额审计">
    <el-tabs v-model="tab" class="text-only-tabs">
      <!-- Tab 1: SRE Alertmanager auto-diagnosis -->
      <el-tab-pane label="SRE 告警自愈" name="incidents">
        <div class="toolbar">
          <el-input v-model="simForm.serviceName" placeholder="服务名" style="width: 160px" />
          <el-input v-model="simForm.alertName" placeholder="告警名" style="width: 180px" />
          <el-select v-model="simForm.severity" style="width: 120px">
            <el-option label="critical" value="critical" />
            <el-option label="warning" value="warning" />
          </el-select>
          <el-button type="primary" :loading="simBusy" @click="handleSimulateAlert">模拟告警自愈</el-button>
          <el-button @click="loadIncidents">刷新</el-button>
        </div>

        <el-table :data="incidents" stripe>
          <el-table-column prop="alertName" label="告警名称" width="170" />
          <el-table-column prop="serviceName" label="服务" width="140" />
          <el-table-column prop="severity" label="级别" width="100">
            <template #default="{ row }">
              <MateBadge :type="row.severity === 'critical' ? 'danger' : 'warning'">{{ row.severity }}</MateBadge>
            </template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="130">
            <template #default="{ row }">
              <MateBadge :type="incidentBadge(row.status)">{{ row.status }}</MateBadge>
            </template>
          </el-table-column>
          <el-table-column prop="rootCauseSummary" label="自动诊断结论" min-width="260" show-overflow-tooltip />
          <el-table-column label="操作" width="240" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.diagnosisTaskId" link type="primary" @click="goTask(row.diagnosisTaskId)">
                诊断任务
              </el-button>
              <el-button v-if="!row.handoffTaskId && row.status !== 'RESOLVED'" link type="warning" @click="handoff(row.id)">
                转交编码团队
              </el-button>
              <el-button v-else-if="row.handoffTaskId" link type="primary" @click="goTask(row.handoffTaskId)">
                修复任务
              </el-button>
              <el-button v-if="row.status !== 'RESOLVED'" link type="success" @click="resolve(row.id)">
                解决
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 2: Cloud-edge Bridge WebSocket runners -->
      <el-tab-pane label="边缘 Runner 隧道" name="bridge">
        <div class="toolbar">
          <el-input v-model="dispatchForm.nodeCode" placeholder="节点编码" style="width: 170px" />
          <el-input v-model="dispatchForm.command" placeholder="白名单命令（如 git status）" style="width: 260px" />
          <el-button type="primary" :loading="dispatchBusy" @click="handleDispatch">下发指令</el-button>
          <el-button @click="loadNodes">刷新节点</el-button>
        </div>

        <el-alert
          v-if="dispatchOutput"
          :type="dispatchOutput.success ? 'success' : 'error'"
          :title="`节点 ${dispatchOutput.nodeCode} (${dispatchOutput.latencyMs}ms)`"
          :description="dispatchOutput.output || dispatchOutput.error || '完成'"
          show-icon
          class="mb-12"
        />

        <el-table :data="nodes" stripe>
          <el-table-column prop="nodeCode" label="节点编码" width="180" />
          <el-table-column prop="displayName" label="名称" width="160" />
          <el-table-column prop="status" label="状态" width="120">
            <template #default="{ row }">
              <MateBadge :type="row.status === 'ONLINE' ? 'success' : (row.status === 'DRAINING' ? 'warning' : 'info')">
                {{ row.status }}
              </MateBadge>
            </template>
          </el-table-column>
          <el-table-column prop="remoteAddress" label="来源地址" width="180" />
          <el-table-column prop="activeTasks" label="运行中任务" width="110" />
          <el-table-column prop="capabilitiesJson" label="能力标签" min-width="200" show-overflow-tooltip />
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.status === 'ONLINE'" link type="warning" @click="drain(row.nodeCode)">
                排空
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <div v-if="!nodes.length" class="empty-tip">
          暂无边缘 Runner 接入。可通过 WebSocket 携带 X-Bridge-Token 连接至 <code>/ws/agent/bridge</code>。
        </div>

        <el-divider content-position="left">跨实例 Bridge 联邦（bridge:peerCode:agentId）</el-divider>
        <div class="toolbar">
          <el-input v-model="peerForm.peerCode" placeholder="对端编码（如 prod-bj）" style="width: 160px" />
          <el-input v-model="peerForm.displayName" placeholder="显示名称" style="width: 150px" />
          <el-input v-model="peerForm.endpointUrl" placeholder="公网 HTTPS 地址" style="width: 240px" />
          <el-input v-model="peerForm.rawToken" placeholder="配对令牌（可选）" show-password style="width: 160px" />
          <el-button type="primary" @click="handleCreatePeer">注册联邦节点</el-button>
          <el-button @click="loadPeers">刷新</el-button>
        </div>
        <el-table :data="peers" stripe>
          <el-table-column prop="peerCode" label="对端编码" width="140" />
          <el-table-column prop="displayName" label="名称" width="140" />
          <el-table-column prop="endpointUrl" label="地址" min-width="220" show-overflow-tooltip />
          <el-table-column prop="status" label="状态" width="120">
            <template #default="{ row }">
              <MateBadge :type="row.status === 'CONNECTED' ? 'success' : (row.status === 'FAILED' ? 'danger' : 'warning')">
                {{ row.status }}
              </MateBadge>
            </template>
          </el-table-column>
          <el-table-column prop="tokenMasked" label="凭证" width="160" />
          <el-table-column label="操作" width="220" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="probePeer(row.id)">探测</el-button>
              <el-button v-if="row.status !== 'CONNECTED' && row.hasToken" link type="success" @click="connectPeer(row.id)">连接</el-button>
              <el-button v-if="row.status === 'CONNECTED'" link type="warning" @click="disconnectPeer(row.id)">断开</el-button>
              <el-button link type="danger" @click="deletePeer(row.id)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-divider content-position="left">远程桌面与受管设备（独占租约）</el-divider>
        <div class="toolbar">
          <el-input v-model="deviceForm.deviceCode" placeholder="设备编码（如 mac-runner-1）" style="width: 190px" />
          <el-input v-model="deviceForm.displayName" placeholder="名称" style="width: 150px" />
          <el-select v-model="deviceForm.platform" style="width: 130px">
            <el-option label="HEADLESS" value="HEADLESS" />
            <el-option label="MACOS" value="MACOS" />
            <el-option label="LINUX" value="LINUX" />
            <el-option label="WINDOWS" value="WINDOWS" />
          </el-select>
          <el-button type="primary" @click="handleRegisterDevice">注册设备</el-button>
          <el-button @click="loadDevices">刷新</el-button>
        </div>
        <el-table :data="devices" stripe>
          <el-table-column prop="deviceCode" label="设备编码" width="160" />
          <el-table-column prop="displayName" label="名称" width="150" />
          <el-table-column prop="platform" label="平台" width="110" />
          <el-table-column prop="resolution" label="分辨率" width="110" />
          <el-table-column prop="status" label="状态" width="100">
            <template #default="{ row }">
              <MateBadge :type="row.status === 'ONLINE' ? 'success' : (row.status === 'BUSY' ? 'warning' : 'info')">{{ row.status }}</MateBadge>
            </template>
          </el-table-column>
          <el-table-column prop="leasedByTaskId" label="租约任务" min-width="150" show-overflow-tooltip />
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button link type="danger" @click="removeDevice(row.id)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 3: RAG Knowledge Base -->
      <el-tab-pane label="知识库 RAG" name="knowledge">
        <div class="toolbar">
          <el-input v-model="searchQuery" placeholder="检索运行手册 / 排障经验（支持中英文）" style="width: 320px" @keydown.enter="handleSearch" />
          <el-button type="primary" @click="handleSearch">检索</el-button>
          <el-button @click="docDrawerVisible = true">新增知识文档</el-button>
        </div>

        <div v-if="searchHits.length" class="hit-grid">
          <div v-for="h in searchHits" :key="h.docId" class="hit-card">
            <div class="hit-head">
              <strong>{{ h.title }}</strong>
              <span class="hit-score">score {{ h.score }}</span>
            </div>
            <div class="hit-snippet">{{ h.snippet }}</div>
          </div>
        </div>

        <el-table :data="docs" stripe>
          <el-table-column prop="title" label="标题" min-width="220" />
          <el-table-column prop="category" label="分类" width="120" />
          <el-table-column prop="tags" label="标签" min-width="200" show-overflow-tooltip />
          <el-table-column prop="sourceRef" label="来源" width="180" show-overflow-tooltip />
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.tenantId !== '0'" link type="danger" @click="deleteDoc(row.id)">删除</el-button>
              <span v-else class="muted-cell">内置</span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 4: Tenant Quotas & Audit -->
      <el-tab-pane label="配额与审计" name="quota">
        <div v-if="audit" class="kpi-grid">
          <div class="kpi-card">
            <div class="kpi-label">任务总数 / 成功 / 异常</div>
            <div class="kpi-val">{{ audit.totalTasks }} / {{ audit.succeededTasks }} / {{ audit.failedTasks }}</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">审批总数 / 批准 / 拒绝</div>
            <div class="kpi-val">{{ audit.totalApprovals }} / {{ audit.approvedCount }} / {{ audit.rejectedCount }}</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">今日 Token 消耗</div>
            <div class="kpi-val">{{ audit.tokensUsedToday }} / {{ audit.dailyTokenLimit }}</div>
            <el-progress :percentage="pct(audit.tokensUsedToday, audit.dailyTokenLimit)" :stroke-width="6" />
          </div>
          <div class="kpi-card">
            <div class="kpi-label">本月 Token 消耗</div>
            <div class="kpi-val">{{ audit.tokensUsedMonth }} / {{ audit.monthlyTokenLimit }}</div>
            <el-progress :percentage="pct(audit.tokensUsedMonth, audit.monthlyTokenLimit)" :stroke-width="6" />
          </div>
        </div>

        <el-form :inline="true" class="quota-form">
          <el-form-item label="日 Token 上限">
            <el-input-number v-model="quotaForm.dailyTokenLimit" :min="1000" :step="10000" />
          </el-form-item>
          <el-form-item label="月 Token 上限">
            <el-input-number v-model="quotaForm.monthlyTokenLimit" :min="10000" :step="100000" />
          </el-form-item>
          <el-form-item label="最大并发任务">
            <el-input-number v-model="quotaForm.maxConcurrentTasks" :min="1" :max="200" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="saveQuota">保存配额</el-button>
          </el-form-item>
        </el-form>
      </el-tab-pane>
      <!-- Tab 5: Portable Memory Workbench -->
      <el-tab-pane label="长期记忆" name="memory">
        <div v-if="memStats" class="kpi-grid">
          <div class="kpi-card">
            <div class="kpi-label">记忆总数</div>
            <div class="kpi-val">{{ memStats.total }}</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">已置顶</div>
            <div class="kpi-val">{{ memStats.pinnedCount }}</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">累计召回次数</div>
            <div class="kpi-val">{{ memStats.totalRecalls }}</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">重复候选</div>
            <div class="kpi-val">{{ memStats.duplicateCandidateCount }}</div>
          </div>
        </div>

        <div class="toolbar">
          <AiAgentSelector
            v-model="memAgentFilter"
            :agents="profiles"
            variant="bar"
            allow-all
            :max-visible="5"
            @update:model-value="loadMemories"
          />
          <el-select v-model="memTierFilter" clearable placeholder="全部层级" style="width: 130px" @change="loadMemories">
            <el-option label="规程" value="PROCEDURAL" />
            <el-option label="语义" value="SEMANTIC" />
            <el-option label="事件" value="EPISODIC" />
          </el-select>
        </div>

        <div class="toolbar">
          <el-input v-model="memQuery" placeholder="召回测试（支持中英文）" style="width: 260px" @keydown.enter="handleRecall" />
          <el-button type="primary" @click="handleRecall">召回测试</el-button>
          <el-button @click="openMemCreate">新增记忆</el-button>
          <el-button type="warning" plain @click="handleDedupMem">智能去重</el-button>
          <el-button @click="memImportOpen = true">导入 JSON</el-button>
          <el-button @click="handleExportMem">导出 JSON</el-button>
        </div>

        <AiMemoryStrip
          v-if="memHits.length"
          :hits="memHits"
          :show-inspect="false"
          summary="记忆召回测试命中"
          style="margin-bottom: 12px"
        />

        <div v-if="memories.length" class="hit-grid">
          <AiMemoryCard
            v-for="m in memories"
            :key="m.id"
            :memory="m"
            @pin="togglePinCard"
            @edit="openMemEdit"
            @delete="removeMemCard"
          />
        </div>
        <div v-else class="empty-tip">当前筛选下暂无长期记忆。</div>
      </el-tab-pane>

      <!-- Tab 6: Managed Pools, Themes & Inbound ACP -->
      <el-tab-pane label="托管与协议" name="runtime">
        <el-divider content-position="left">托管智能体实例池（自动伸缩）</el-divider>
        <el-table :data="pools" stripe>
          <el-table-column prop="poolCode" label="池编码" width="170" />
          <el-table-column prop="agentCode" label="专家编码" width="140" />
          <el-table-column label="副本 (当前/最小-最大)" width="170">
            <template #default="{ row }">{{ row.currentReplicas }} / {{ row.minReplicas }}-{{ row.maxReplicas }}</template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="110">
            <template #default="{ row }"><MateBadge :type="row.status === 'RUNNING' ? 'success' : 'warning'">{{ row.status }}</MateBadge></template>
          </el-table-column>
          <el-table-column prop="healthStatus" label="健康度" width="110" />
          <el-table-column label="操作" width="140" fixed="right">
            <template #default="{ row }">
              <el-button link type="warning" @click="togglePool(row)">{{ row.status === 'RUNNING' ? '暂停' : '恢复' }}</el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-divider content-position="left">控制台主题（严格清单校验）</el-divider>
        <div class="toolbar">
          <el-tag v-for="t in themes" :key="t.id" :type="t.active === 1 ? 'success' : 'info'" style="cursor: pointer" @click="switchTheme(t.id)">
            {{ t.name }} ({{ t.mode }}){{ t.active === 1 ? ' · 当前' : '' }}
          </el-tag>
        </div>

        <el-divider content-position="left">入站 ACP JSON-RPC 2.0 会话</el-divider>
        <el-table :data="acpSessions" stripe>
          <el-table-column prop="clientName" label="客户端" width="160" />
          <el-table-column prop="agentCode" label="目标专家" width="160" />
          <el-table-column prop="protocolVersion" label="协议版本" width="110" />
          <el-table-column prop="status" label="状态" width="120" />
        </el-table>
      </el-tab-pane>

      <!-- Tab 7: Security DLP, Control Plane, Usage & IM Inbound -->
      <el-tab-pane label="安全与控制面" name="security">
        <el-divider content-position="left">安全态势检查</el-divider>
        <div class="kpi-grid">
          <div v-for="c in postureChecks" :key="c.control" class="kpi-card">
            <div class="kpi-label">{{ c.enabled ? '[已启用]' : '[未启用]' }} {{ c.control }}</div>
            <div class="hit-snippet">{{ c.detail }}</div>
          </div>
        </div>

        <el-divider content-position="left">DLP 敏感信息脱敏实时测试</el-divider>
        <div class="toolbar">
          <el-input v-model="dlpInput" placeholder="输入含 API Key / JWT / 手机号 / 密码的文本" style="width: 460px" />
          <el-button type="primary" @click="runDlpTest">执行脱敏</el-button>
        </div>
        <el-alert
          v-if="dlpResult"
          :type="dlpResult.hitCount > 0 ? 'warning' : 'success'"
          :title="`命中 ${dlpResult.hitCount} 处规则：${dlpResult.matchedRules.join(', ') || '无'}`"
          :description="dlpResult.redactedText"
          show-icon
          class="mb-12"
        />

        <el-divider content-position="left">对话式控制面元工具</el-divider>
        <div class="toolbar">
          <el-input v-model="cpInput" placeholder="如：列出专家 / 列出技能 / 创建定时任务 每日巡检" style="width: 420px" @keydown.enter="runControlPlane(false)" />
          <el-button type="primary" @click="runControlPlane(false)">解析并执行</el-button>
          <el-button type="warning" @click="runControlPlane(true)">确认执行 L1 变更</el-button>
        </div>
        <el-alert
          v-if="cpLast"
          :type="cpLast.status === 'EXECUTED' ? 'success' : 'warning'"
          :title="`[${cpLast.riskLevel} · ${cpLast.status}] ${cpLast.intentAction}`"
          :description="cpLast.resultSummary"
          show-icon
          class="mb-12"
        />

        <el-divider content-position="left">Token 成本归因汇总</el-divider>
        <div v-if="usageSummary" class="toolbar">
          <el-tag type="info">累计 Token：{{ usageSummary.totalTokens }}</el-tag>
          <el-tag type="success">估算成本：${{ usageSummary.totalCostUsd }}</el-tag>
        </div>

        <el-divider content-position="left">IM 入站审计（7 渠道统一网关）</el-divider>
        <div class="toolbar">
          <el-select v-model="imSimChannel" style="width: 130px">
            <el-option v-for="ch in ['FEISHU','WECOM','DINGTALK','SLACK','TELEGRAM','QQ','WECHAT']" :key="ch" :label="ch" :value="ch" />
          </el-select>
          <el-input v-model="imSimText" placeholder="如：@ops-sre 检查网关 504" style="width: 280px" />
          <el-button @click="runImSimulate">模拟入站路由</el-button>
        </div>
        <el-table :data="securityAudits" stripe>
          <el-table-column prop="eventType" label="事件类型" width="160" />
          <el-table-column prop="severity" label="级别" width="100" />
          <el-table-column prop="dlpHits" label="DLP 命中" width="90" />
          <el-table-column prop="redactedPayload" label="脱敏载荷" min-width="260" show-overflow-tooltip />
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <MateDrawer v-model="memDrawerVisible" :title="editingMemId ? '编辑长期记忆' : '新增长期记忆'" size="460px">
      <el-form :model="memForm" label-position="top">
        <el-form-item v-if="!editingMemId" label="专家编码">
          <AiAgentSelector
            v-model="memForm.agentCode"
            :agents="profiles"
            variant="select"
            allow-create
            placeholder="选择专家或输入 * 表示全局"
          />
        </el-form-item>
        <el-form-item label="记忆层级">
          <el-select v-model="memForm.tier" style="width: 100%">
            <el-option label="PROCEDURAL（经验/规程）" value="PROCEDURAL" />
            <el-option label="SEMANTIC（语义知识）" value="SEMANTIC" />
            <el-option label="EPISODIC（事件记忆）" value="EPISODIC" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题"><el-input v-model="memForm.title" /></el-form-item>
        <el-form-item label="内容"><el-input v-model="memForm.content" type="textarea" :rows="4" /></el-form-item>
        <el-form-item label="标签（逗号分隔）"><el-input v-model="memForm.tags" placeholder="ops,gateway,timeout" /></el-form-item>
        <el-form-item label="重要度 (1-10)"><el-input-number v-model="memForm.importance" :min="1" :max="10" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="memDrawerVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSaveMem">保存</el-button>
      </template>
    </MateDrawer>

    <MateDrawer v-model="memImportOpen" title="批量导入可迁移记忆 JSON" size="500px">
      <el-form label-position="top">
        <el-form-item label="目标专家编码（留空保持 JSON 原值）">
          <el-input v-model="memImportAgent" placeholder="可选，如 ops-sre" />
        </el-form-item>
        <el-form-item label="JSON 数组或导出 Bundle">
          <el-input
            v-model="memImportJson"
            type="textarea"
            :rows="10"
            placeholder='[{"tier":"SEMANTIC","title":"标题","content":"内容","tags":"ops","importance":7}]'
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="memImportOpen = false">取消</el-button>
        <el-button type="primary" @click="handleImportMem">导入</el-button>
      </template>
    </MateDrawer>

    <MateDrawer v-model="docDrawerVisible" title="新增知识文档" size="480px">
      <el-form :model="docForm" label-position="top">
        <el-form-item label="标题">
          <el-input v-model="docForm.title" placeholder="如：订单服务慢 SQL 处置手册" />
        </el-form-item>
        <el-form-item label="分类">
          <el-input v-model="docForm.category" placeholder="runbook" />
        </el-form-item>
        <el-form-item label="关键词标签（逗号分隔）">
          <el-input v-model="docForm.tags" placeholder="mysql,timeout,慢查询" />
        </el-form-item>
        <el-form-item label="正文内容">
          <el-input v-model="docForm.content" type="textarea" :rows="6" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="docDrawerVisible = false">取消</el-button>
        <el-button type="primary" @click="handleCreateDoc">保存</el-button>
      </template>
    </MateDrawer>
  </MatePageCard>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  AiAgentSelector,
  AiMemoryCard,
  AiMemoryStrip,
  MateBadge,
  MateDrawer,
  MateMessage,
  MatePageCard,
  type AiMemoryCardItem,
  type BadgeType,
} from '@matecloud/ui'
import {
  agentApi,
  type AcpInboundSessionView,
  type AgentMemoryView,
  type AgentProfileView,
  type BridgeDispatchResult,
  type BridgePeerView,
  type ConsoleThemeView,
  type ControlPlaneOpView,
  type DevicePlatform,
  type DlpRedactionResult,
  type EdgeRunnerNodeView,
  type ImInboundChannel,
  type IncidentStatus,
  type KnowledgeDocView,
  type KnowledgeSearchHit,
  type ManagedAgentPoolView,
  type MemoryRecallHit,
  type MemoryStatsView,
  type MemoryTier,
  type RemoteDeviceView,
  type SecurityAuditView,
  type SecurityPostureCheck,
  type SreIncidentView,
  type TenantAuditReport,
  type UsageCostReport,
} from '@matecloud/core'

defineOptions({ name: 'AgentGovernanceView' })

const router = useRouter()
const tab = ref<'incidents' | 'bridge' | 'knowledge' | 'quota' | 'memory' | 'runtime' | 'security'>('incidents')
const postureChecks = ref<SecurityPostureCheck[]>([])
const securityAudits = ref<SecurityAuditView[]>([])
const dlpInput = ref('')
const dlpResult = ref<DlpRedactionResult | null>(null)
const cpInput = ref('列出专家')
const cpLast = ref<ControlPlaneOpView | null>(null)
const usageSummary = ref<UsageCostReport | null>(null)
const imSimChannel = ref<ImInboundChannel>('FEISHU')
const imSimText = ref('@ops-sre 检查网关 504')
const pools = ref<ManagedAgentPoolView[]>([])
const themes = ref<ConsoleThemeView[]>([])
const acpSessions = ref<AcpInboundSessionView[]>([])
const memories = ref<AgentMemoryView[]>([])
const memStats = ref<MemoryStatsView | null>(null)
const memAgentFilter = ref('')
const memTierFilter = ref<MemoryTier | undefined>(undefined)
const editingMemId = ref<string | null>(null)
const memImportOpen = ref(false)
const memImportAgent = ref('')
const memImportJson = ref('')
const profiles = ref<AgentProfileView[]>([])
const memHits = ref<MemoryRecallHit[]>([])
const memQuery = ref('')
const memDrawerVisible = ref(false)
const memForm = reactive({ agentCode: 'ops-sre', tier: 'PROCEDURAL' as MemoryTier, title: '', content: '', tags: '', importance: 7 })

const incidents = ref<SreIncidentView[]>([])
const simBusy = ref(false)
const simForm = reactive({ serviceName: 'mate-system', alertName: 'HighErrorRate', severity: 'critical' })

const nodes = ref<EdgeRunnerNodeView[]>([])
const dispatchBusy = ref(false)
const dispatchOutput = ref<BridgeDispatchResult | null>(null)
const dispatchForm = reactive({ nodeCode: '', command: 'git status' })

const peers = ref<BridgePeerView[]>([])
const peerForm = reactive({ peerCode: '', displayName: '', endpointUrl: '', rawToken: '' })

const devices = ref<RemoteDeviceView[]>([])
const deviceForm = reactive({ deviceCode: '', displayName: '', platform: 'HEADLESS' as DevicePlatform })

const docs = ref<KnowledgeDocView[]>([])
const searchQuery = ref('')
const searchHits = ref<KnowledgeSearchHit[]>([])
const docDrawerVisible = ref(false)
const docForm = reactive({ title: '', category: 'runbook', tags: '', content: '' })

const audit = ref<TenantAuditReport | null>(null)
const quotaForm = reactive({ dailyTokenLimit: 500000, monthlyTokenLimit: 10000000, maxConcurrentTasks: 10 })

function incidentBadge(status: IncidentStatus): BadgeType {
  if (status === 'RESOLVED') return 'success'
  if (status === 'HANDED_OFF' || status === 'DIAGNOSED') return 'warning'
  return 'info'
}

function pct(used: number, limit: number) {
  if (!limit) return 0
  return Math.min(100, Math.round((used / limit) * 100))
}

function goTask(taskId: string) {
  router.push({ path: '/agent/chat', query: { taskId } })
}

async function loadIncidents() {
  const res = await agentApi.listIncidents({ limit: 30 })
  incidents.value = res.data || []
}

async function handleSimulateAlert() {
  simBusy.value = true
  try {
    await agentApi.simulateAlert(simForm)
    MateMessage.success('已触发告警自动诊断与处置流程')
    await loadIncidents()
  } finally {
    simBusy.value = false
  }
}

async function handoff(id: string) {
  await agentApi.handoffIncident(id)
  MateMessage.success('已转交 dev-delivery-team')
  await loadIncidents()
}

async function resolve(id: string) {
  await agentApi.resolveIncident(id)
  MateMessage.success('告警已标记解决')
  await loadIncidents()
}

async function loadNodes() {
  const res = await agentApi.listRunnerNodes()
  nodes.value = res.data || []
}

async function handleDispatch() {
  if (!dispatchForm.nodeCode.trim() || !dispatchForm.command.trim()) return
  dispatchBusy.value = true
  try {
    const res = await agentApi.dispatchRunnerCommand(dispatchForm.nodeCode.trim(), {
      command: dispatchForm.command.trim(),
    })
    dispatchOutput.value = res.data
  } finally {
    dispatchBusy.value = false
  }
}

async function drain(nodeCode: string) {
  await agentApi.drainRunnerNode(nodeCode)
  MateMessage.info(`节点 ${nodeCode} 已切换为 DRAINING`)
  await loadNodes()
}

async function loadPeers() {
  const res = await agentApi.listBridgePeers()
  peers.value = res.data || []
}

async function handleCreatePeer() {
  if (!peerForm.peerCode.trim() || !peerForm.endpointUrl.trim()) return
  await agentApi.createBridgePeer({ ...peerForm })
  MateMessage.success('联邦节点已注册')
  Object.assign(peerForm, { peerCode: '', displayName: '', endpointUrl: '', rawToken: '' })
  await loadPeers()
}

async function probePeer(id: string) {
  await agentApi.probeBridgePeer(id)
  await loadPeers()
}

async function connectPeer(id: string) {
  await agentApi.connectBridgePeer(id)
  await loadPeers()
}

async function disconnectPeer(id: string) {
  await agentApi.disconnectBridgePeer(id)
  await loadPeers()
}

async function deletePeer(id: string) {
  await agentApi.deleteBridgePeer(id)
  await loadPeers()
}

async function loadDevices() {
  const res = await agentApi.listDevices()
  devices.value = res.data || []
}

async function handleRegisterDevice() {
  if (!deviceForm.deviceCode.trim()) return
  await agentApi.registerDevice({ ...deviceForm })
  MateMessage.success('设备已注册')
  Object.assign(deviceForm, { deviceCode: '', displayName: '', platform: 'HEADLESS' })
  await loadDevices()
}

async function removeDevice(id: string) {
  await agentApi.deleteDevice(id)
  await loadDevices()
}

async function loadDocs() {
  const res = await agentApi.listKnowledgeDocs()
  docs.value = res.data || []
}

async function handleSearch() {
  if (!searchQuery.value.trim()) {
    searchHits.value = []
    return
  }
  const res = await agentApi.searchKnowledge(searchQuery.value.trim())
  searchHits.value = res.data || []
}

async function handleCreateDoc() {
  await agentApi.createKnowledgeDoc(docForm)
  MateMessage.success('已保存知识文档')
  docDrawerVisible.value = false
  Object.assign(docForm, { title: '', category: 'runbook', tags: '', content: '' })
  await loadDocs()
}

async function deleteDoc(id: string) {
  await agentApi.deleteKnowledgeDoc(id)
  MateMessage.success('已删除')
  await loadDocs()
}

async function loadQuotaAndAudit() {
  const [qRes, aRes] = await Promise.all([agentApi.getTenantQuota(), agentApi.getTenantAudit()])
  if (qRes.data) {
    quotaForm.dailyTokenLimit = qRes.data.dailyTokenLimit
    quotaForm.monthlyTokenLimit = qRes.data.monthlyTokenLimit
    quotaForm.maxConcurrentTasks = qRes.data.maxConcurrentTasks
  }
  audit.value = aRes.data || null
}

async function saveQuota() {
  await agentApi.updateTenantQuota(quotaForm)
  MateMessage.success('租户配额已更新')
  await loadQuotaAndAudit()
}

async function loadMemories() {
  const code = memAgentFilter.value || undefined
  const [listRes, statsRes] = await Promise.all([
    agentApi.listMemories({ agentCode: code, tier: memTierFilter.value }),
    agentApi.getMemoryStats(code).catch(() => ({ data: null as MemoryStatsView | null })),
  ])
  memories.value = listRes.data || []
  memStats.value = statsRes.data || null
}

async function handleRecall() {
  const res = await agentApi.recallMemories({
    agentCode: memAgentFilter.value || undefined,
    query: memQuery.value.trim(),
    topK: 5,
  })
  memHits.value = res.data || []
}

function openMemCreate() {
  editingMemId.value = null
  Object.assign(memForm, { agentCode: memAgentFilter.value || 'ops-sre', tier: 'PROCEDURAL', title: '', content: '', tags: '', importance: 7 })
  memDrawerVisible.value = true
}

function openMemEdit(m: AiMemoryCardItem) {
  editingMemId.value = m.id
  Object.assign(memForm, {
    agentCode: m.agentCode,
    tier: (m.tier || 'SEMANTIC') as MemoryTier,
    title: m.title,
    content: m.content,
    tags: m.tags || '',
    importance: m.importance || 7,
  })
  memDrawerVisible.value = true
}

async function handleSaveMem() {
  if (!memForm.title.trim() || !memForm.content.trim()) {
    MateMessage.warning('请填写标题和内容')
    return
  }
  if (editingMemId.value) {
    await agentApi.updateMemory(editingMemId.value, {
      tier: memForm.tier,
      title: memForm.title,
      content: memForm.content,
      tags: memForm.tags,
      importance: memForm.importance,
    })
    MateMessage.success('记忆已更新')
  } else {
    await agentApi.createMemory(memForm)
    MateMessage.success('记忆已保存')
  }
  memDrawerVisible.value = false
  await loadMemories()
}

async function togglePinCard(m: AiMemoryCardItem) {
  await agentApi.pinMemory(m.id, m.pinned !== 1)
  await loadMemories()
}

async function removeMemCard(m: AiMemoryCardItem) {
  await agentApi.deleteMemory(m.id)
  MateMessage.success('已删除记忆')
  await loadMemories()
}

async function handleDedupMem() {
  const res = await agentApi.dedupMemories(memAgentFilter.value || undefined)
  MateMessage.success(`扫描 ${res.data.scanned} 条，已清理重复 ${res.data.removed} 条`)
  await loadMemories()
}

async function handleImportMem() {
  try {
    const parsed = JSON.parse(memImportJson.value)
    const items = Array.isArray(parsed) ? parsed : (Array.isArray(parsed?.items) ? parsed.items : [])
    if (!items.length) {
      MateMessage.warning('未识别到可导入的记忆条目')
      return
    }
    const res = await agentApi.importMemories(items, memImportAgent.value.trim() || undefined)
    MateMessage.success(`成功导入 ${res.data} 条记忆`)
    memImportOpen.value = false
    memImportJson.value = ''
    await loadMemories()
  } catch {
    MateMessage.error('JSON 格式无效，请检查后重试')
  }
}

async function handleExportMem() {
  const res = await agentApi.exportMemories(memAgentFilter.value || undefined)
  const blob = new Blob([JSON.stringify(res.data, null, 2)], { type: 'application/json;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `matecloud-memories-${memAgentFilter.value || 'all'}.json`
  a.click()
  URL.revokeObjectURL(url)
  MateMessage.success(`已导出 ${res.data.count} 条可迁移记忆`)
}

async function loadRuntime() {
  const [pRes, tRes, aRes] = await Promise.all([
    agentApi.listPools().catch(() => ({ data: [] as ManagedAgentPoolView[] })),
    agentApi.listThemes().catch(() => ({ data: [] as ConsoleThemeView[] })),
    agentApi.listAcpSessions().catch(() => ({ data: [] as AcpInboundSessionView[] })),
  ])
  pools.value = pRes.data || []
  themes.value = tRes.data || []
  acpSessions.value = aRes.data || []
}

async function togglePool(row: ManagedAgentPoolView) {
  if (row.status === 'RUNNING') await agentApi.pausePool(row.id)
  else await agentApi.resumePool(row.id)
  await loadRuntime()
}

async function switchTheme(id: string) {
  await agentApi.activateTheme(id)
  MateMessage.success('主题已切换（通过严格校验）')
  await loadRuntime()
}

async function loadSecurity() {
  const [pRes, aRes, uRes] = await Promise.all([
    agentApi.getSecurityPosture().catch(() => ({ data: [] as SecurityPostureCheck[] })),
    agentApi.listSecurityAudit(30).catch(() => ({ data: [] as SecurityAuditView[] })),
    agentApi.getUsageSummary().catch(() => ({ data: null as UsageCostReport | null })),
  ])
  postureChecks.value = pRes.data || []
  securityAudits.value = aRes.data || []
  usageSummary.value = uRes.data || null
}

async function runDlpTest() {
  const res = await agentApi.redactDlpPreview(dlpInput.value)
  dlpResult.value = res.data || null
}

async function runControlPlane(confirmed: boolean) {
  if (!cpInput.value.trim()) return
  const res = await agentApi.executeControlPlane(cpInput.value.trim(), confirmed)
  cpLast.value = res.data || null
}

async function runImSimulate() {
  const res = await agentApi.simulateImInbound({ channel: imSimChannel.value, senderName: 'demo', rawText: imSimText.value })
  MateMessage.success(`已路由至专家：${res.data.routedAgentCode}`)
}

async function loadProfiles() {
  const res = await agentApi.listProfiles().catch(() => ({ data: [] as AgentProfileView[] }))
  profiles.value = res.data || []
}

onMounted(() => Promise.all([loadProfiles(), loadIncidents(), loadNodes(), loadPeers(), loadDevices(), loadDocs(), loadQuotaAndAudit(), loadMemories(), loadRuntime(), loadSecurity()]))
</script>

<style scoped>
.toolbar { display: flex; gap: 10px; margin-bottom: 12px; flex-wrap: wrap; align-items: center; }
.mb-12 { margin-bottom: 12px; }
.empty-tip { padding: 24px; text-align: center; color: var(--mc-text-muted, #94a3b8); font-size: 13px; }
.muted-cell { font-size: 12px; color: var(--mc-text-muted, #94a3b8); }
.hit-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 10px; margin-bottom: 14px; }
.hit-card {
  border: 1px solid var(--mc-border, #eaecf0); border-radius: 8px; padding: 10px 12px;
  background: var(--mc-bg-soft, #f9fafb);
}
.hit-head { display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 4px; }
.hit-score { font-size: 11px; color: var(--mc-primary, #155aef); font-weight: 600; }
.hit-snippet { font-size: 12px; color: var(--mc-text-secondary, #354052); line-height: 1.5; }
.kpi-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 12px; margin-bottom: 16px; }
.kpi-card {
  border: 1px solid var(--mc-border, #eaecf0); border-radius: 10px; padding: 14px;
  background: var(--mc-bg-soft, #f9fafb);
}
.kpi-label { font-size: 12px; color: var(--mc-text-muted, #64748b); margin-bottom: 6px; }
.kpi-val { font-size: 16px; font-weight: 700; margin-bottom: 6px; }
.quota-form { padding-top: 8px; border-top: 1px solid var(--mc-divider-subtle, #e2e8f0); }
</style>
