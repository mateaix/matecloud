<template>
  <div class="agent-chat-root">
    <ProjectChatView v-if="ws.workspaceMode.value === 'project'" :ws="ws" />
    <ClassicChatView v-else :ws="ws" />

    <!-- Shared drawers & dialogs -->
    <ChatSkillDrawer
      v-model="ws.skillDrawerOpen.value"
      :agent-code="ws.selectedProfile.value?.code || ''"
      :skills="ws.skills.value"
      :bound-codes="ws.boundSkillCodes.value"
      @changed="() => void ws.reloadSkillsAndBindings()"
      @mount-turn="ws.mountSkillForTurn"
    />

    <ChatMemoryDrawer
      v-model="ws.memoryDrawerOpen.value"
      :agent-code="ws.selectedProfile.value?.code || ''"
      @changed="() => void ws.reloadMemoriesForCurrent()"
    />

    <ChatConnectorDrawer
      v-model="ws.connectorDrawerOpen.value"
      :connectors="ws.connectors.value"
      :selected-ids="ws.selectedConnectorIds.value"
      @update:selected-ids="(ids: string[]) => (ws.selectedConnectorIds.value = ids)"
      @insert-command="(cmd: string) => (ws.composer.draft.value = cmd)"
    />

    <AiGlobalSearchModal
      v-model="ws.searchModalOpen.value"
      :query="ws.globalSearchQuery.value"
      :hits="ws.searchHitItems.value"
      :loading="ws.searchLoading.value"
      @update:query="ws.scheduleGlobalSearch"
      @select="(hit) => void ws.selectSearchHit(hit)"
    />

    <AiShareDialog
      v-model="ws.shareModalOpen.value"
      v-model:expire-hours="ws.shareExpireHours.value"
      :items="ws.shareLinkItems.value"
      :loading="ws.shareLoading.value"
      :creating="ws.shareCreating.value"
      @create="() => void ws.handleCreateShare()"
      @copy="(item) => void ws.copyShareUrl(item)"
      @revoke="(item) => void ws.handleRevokeShare(item)"
    />
  </div>
</template>

<script setup lang="ts">
import { AiGlobalSearchModal, AiShareDialog } from '@matecloud/ui'
import { useAgentChatWorkspace } from './composables/useAgentChatWorkspace'
import ClassicChatView from './ClassicChatView.vue'
import ProjectChatView from './ProjectChatView.vue'
import ChatSkillDrawer from './components/ChatSkillDrawer.vue'
import ChatMemoryDrawer from './components/ChatMemoryDrawer.vue'
import ChatConnectorDrawer from './components/ChatConnectorDrawer.vue'

defineOptions({ name: 'AgentChatView' })

const ws = useAgentChatWorkspace()
</script>

<style scoped>
.agent-chat-root {
  height: calc(100vh - 108px);
  min-height: 540px;
  display: flex;
  flex-direction: column;
}
</style>
