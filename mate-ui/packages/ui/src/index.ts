// MateCloud UI — global styles + components
import './styles/element-override.css'
import './styles/action-btn.css'
import './styles/markdown.css'
import 'katex/dist/katex.min.css'
import 'highlight.js/styles/github-dark.css'
import './base/base.css'

export { default as MateTable } from './MateTable/MateTable.vue'
export type { MateColumn } from './MateTable/types'

export { default as MateForm } from './MateForm/MateForm.vue'
export type { FormSchema } from './MateForm/types'

export { default as MatePageCard } from './MatePageCard/MatePageCard.vue'
export { default as MateCatalogCard } from './MateCatalogCard/MateCatalogCard.vue'
export { default as MatePane } from './MatePane/MatePane.vue'
export { default as MateInfoBanner } from './MateInfoBanner/MateInfoBanner.vue'
export { default as MateSettingsRow } from './MateSettingsRow/MateSettingsRow.vue'
export { default as MateSearchBar } from './MateSearchBar/MateSearchBar.vue'
export { default as MateBadge } from './MateBadge/MateBadge.vue'
export { mapStatus } from './MateBadge/status'
export type { BadgeType } from './MateBadge/status'
export { default as MateListView } from './MateListView/MateListView.vue'
export type { ListColumn } from './MateListView/types'

// ---- Added in RFC-047 (UI componentization pass) ----
export { default as MatePagination } from './MatePagination/MatePagination.vue'
export { default as MateEntityCell } from './MateEntityCell/MateEntityCell.vue'
export { default as MateDialog } from './MateDialog/MateDialog.vue'
export { default as MateDrawer } from './MateDrawer/MateDrawer.vue'
export { default as MateEmpty } from './MateEmpty/MateEmpty.vue'

// ---- Media / interaction components (componentization pass) ----
export { default as MateMediaViewer } from './MateMediaViewer/MateMediaViewer.vue'
export type { MediaItem } from './MateMediaViewer/MateMediaViewer.vue'
export { default as MateMediaThumb } from './MateMediaThumb/MateMediaThumb.vue'
export { default as MateDocViewer } from './MateDocViewer/MateDocViewer.vue'
export { default as MateInlineConfirm } from './MateInlineConfirm/MateInlineConfirm.vue'
export { default as MateTooltip } from './MateTooltip/MateTooltip.vue'
export { default as MateDropdown } from './MateDropdown/MateDropdown.vue'
export { default as MatePopover } from './MatePopover/MatePopover.vue'
export { default as MateCopyButton } from './MateCopyButton/MateCopyButton.vue'
export { default as MateSkeleton } from './MateSkeleton/MateSkeleton.vue'
export { default as MateTagInput } from './MateTagInput/MateTagInput.vue'
export { default as MateAudioPlayer } from './MateAudioPlayer/MateAudioPlayer.vue'
export { default as MateDropzone } from './MateDropzone/MateDropzone.vue'
export { default as MateUploadZone } from './MateUploadZone/MateUploadZone.vue'
export type { UploadItem } from './MateUploadZone/MateUploadZone.vue'
export { MateStatTile } from './MateStatTile'

// ---- Added for RFC-048 (Excel import/export reusable) ----
export { default as MateImportExport } from './MateImportExport/MateImportExport.vue'

// ---- RFC-048 G1 (batch ops bar) ----
export { default as MateBatchBar } from './MateBatchBar/MateBatchBar.vue'

// ---- RFC-053 #1: base atoms + CVA variants ----
export { default as MateButton } from './base/button/MateButton.vue'
export { buttonVariants } from './base/button/buttonVariants'
export type { ButtonVariantProps } from './base/button/buttonVariants'

export { default as MateTag } from './base/tag/MateTag.vue'
export { tagVariants } from './base/tag/tagVariants'
export type { TagVariantProps } from './base/tag/tagVariants'

export { default as MateInput } from './base/input/MateInput.vue'
export { inputVariants } from './base/input/inputVariants'
export type { InputVariantProps } from './base/input/inputVariants'

// ---- mate-ai (AI assistant suite — Chat / Agents / MCP / Models / Tools) ----
export { default as AiAgentBadge }          from './AiAgentBadge/AiAgentBadge.vue'
export { default as AiStatusDot }           from './AiStatusDot/AiStatusDot.vue'
export { default as AiChatMessage }         from './AiChatMessage/AiChatMessage.vue'
export { default as AiSessionItem }         from './AiSessionItem/AiSessionItem.vue'
export { default as AiProviderCard }        from './AiProviderCard/AiProviderCard.vue'
export { default as AiToolCallChip }        from './AiToolCallChip/AiToolCallChip.vue'
export { default as AiModelCapabilityTags } from './AiModelCapabilityTags/AiModelCapabilityTags.vue'
export type { AiModelCapabilityTagsProps }  from './AiModelCapabilityTags/AiModelCapabilityTags.vue'
export { default as AiModelPicker }         from './AiModelPicker/AiModelPicker.vue'
export type { AiModelOption }               from './AiModelPicker/AiModelPicker.vue'
export { default as AiModelListEditor }     from './AiModelListEditor/AiModelListEditor.vue'
export type { AiEditableModel }             from './AiModelListEditor/AiModelListEditor.vue'
export { default as AiActiveModelPool }     from './AiActiveModelPool/AiActiveModelPool.vue'
export { default as AiAgentSelector }       from './AiAgentSelector/AiAgentSelector.vue'
export type { AiSelectableAgent }           from './AiAgentSelector/AiAgentSelector.vue'
export { default as AiRiskBadge }           from './AiRiskBadge/AiRiskBadge.vue'
export { default as AiSlashMentionMenu }    from './AiSlashMentionMenu/AiSlashMentionMenu.vue'
export type { AiMentionItem }               from './AiSlashMentionMenu/AiSlashMentionMenu.vue'
export { default as AiMemoryStrip }         from './AiMemoryStrip/AiMemoryStrip.vue'
export type { AiMemoryHit }                 from './AiMemoryStrip/AiMemoryStrip.vue'
export { default as AiMemoryCard }          from './AiMemoryCard/AiMemoryCard.vue'
export type { AiMemoryCardItem }            from './AiMemoryCard/AiMemoryCard.vue'
export { default as AiSkillCard }           from './AiSkillCard/AiSkillCard.vue'
export type { AiSkillCardItem }             from './AiSkillCard/AiSkillCard.vue'
export { default as AiGeneratingIndicator } from './AiGeneratingIndicator/AiGeneratingIndicator.vue'
export { default as AiMessageActions }      from './AiMessageActions/AiMessageActions.vue'
export { default as AiConnectorIcon }       from './AiConnectorIcon/AiConnectorIcon.vue'
export { default as AiConnectorCatalogCard } from './AiConnectorCatalogCard/AiConnectorCatalogCard.vue'
export type { AiConnectorCatalogItem }      from './AiConnectorCatalogCard/AiConnectorCatalogCard.vue'
export { default as AiConnectorInstanceCard } from './AiConnectorInstanceCard/AiConnectorInstanceCard.vue'
export type { AiConnectorInstanceItem, AiConnectorHealthItem } from './AiConnectorInstanceCard/AiConnectorInstanceCard.vue'
export { default as AiConnectorToolList }   from './AiConnectorToolList/AiConnectorToolList.vue'
export type { AiConnectorToolItem, AiConnectorToolRunResult } from './AiConnectorToolList/AiConnectorToolList.vue'
export { default as AiConnectorHealthBar }  from './AiConnectorHealthBar/AiConnectorHealthBar.vue'
export type { AiConnectorHealthSummary }    from './AiConnectorHealthBar/AiConnectorHealthBar.vue'

// ---- mate-ai (Turn rendering & process summary suite) ----
export { default as AiThinkingPanel }       from './AiThinkingPanel/AiThinkingPanel.vue'
export { default as AiProcessSummary }      from './AiProcessSummary/AiProcessSummary.vue'
export type { AiProcessItem, AiProcessItemKind } from './AiProcessSummary/AiProcessSummary.vue'
export { default as AiTrajectoryTimeline }  from './AiTrajectoryTimeline/AiTrajectoryTimeline.vue'
export type { AiTrajectoryItem }            from './AiTrajectoryTimeline/AiTrajectoryTimeline.vue'
export { default as AiTurnStatusBanner }    from './AiTurnStatusBanner/AiTurnStatusBanner.vue'
export type { AiTurnBannerStatus }          from './AiTurnStatusBanner/AiTurnStatusBanner.vue'
export { default as AiTurnView }            from './AiTurnView/AiTurnView.vue'
export type { AiTurnData, AiLiveToolItem }  from './AiTurnView/AiTurnView.vue'

// ---- mate-ai (Shell, nav, modular composer & HITL governance cards) ----
export { default as AiChatShell }           from './AiChatShell/AiChatShell.vue'
export { default as AiChatHeader }          from './AiChatHeader/AiChatHeader.vue'
export { default as AiScopeTabs }           from './AiScopeTabs/AiScopeTabs.vue'
export type { AiScopeTabOption }            from './AiScopeTabs/AiScopeTabs.vue'
export { default as AiSessionGroupList }    from './AiSessionGroupList/AiSessionGroupList.vue'
export type { AiSessionGroupEntry }         from './AiSessionGroupList/AiSessionGroupList.vue'
export { default as AiContextWindowRing }   from './AiContextWindowRing/AiContextWindowRing.vue'
export { default as AiQueuedMessagesBar }   from './AiQueuedMessagesBar/AiQueuedMessagesBar.vue'
export type { AiQueuedItem }                from './AiQueuedMessagesBar/AiQueuedMessagesBar.vue'
export { default as AiComposerBody }        from './AiComposerBody/AiComposerBody.vue'
export type { AiComposerAttachment, AiSlashOption } from './AiComposerBody/AiComposerBody.vue'
export { default as AiComposerToolbar }     from './AiComposerToolbar/AiComposerToolbar.vue'
export { default as AiComposerShell }       from './AiComposerShell/AiComposerShell.vue'
export { default as AiHitlApprovalCard }    from './AiHitlApprovalCard/AiHitlApprovalCard.vue'
export type { AiHitlApprovalProps }         from './AiHitlApprovalCard/AiHitlApprovalCard.vue'
export { default as AiAskQuestionCard }     from './AiAskQuestionCard/AiAskQuestionCard.vue'

// ---- mate-ai (Split Dock, Global Search & DLP Share dialogs) ----
export { default as AiDockWorkspace }       from './AiDockWorkspace/AiDockWorkspace.vue'
export type { AiDockTab, AiDockAddOption }  from './AiDockWorkspace/AiDockWorkspace.vue'
export { default as AiGlobalSearchModal }   from './AiGlobalSearchModal/AiGlobalSearchModal.vue'
export type { AiSearchHitItem }             from './AiGlobalSearchModal/AiGlobalSearchModal.vue'
export { default as AiShareDialog }         from './AiShareDialog/AiShareDialog.vue'
export type { AiShareLinkItem }             from './AiShareDialog/AiShareDialog.vue'

// ---- 共享 Markdown 渲染内核 ----
export { renderMarkdown, escapeHtml, preprocessLatex } from './markdown/render'

export { default as MateAsync } from './MateAsync/MateAsync.vue'

// ---- MateMessage (toast) — drop-in replacement for ElMessage ----
export { MateMessage } from './MateMessage/message'
export { default as MateMessageHost } from './MateMessage/MateMessageHost.vue'
export type {
  MateMessageType,
  MateMessagePlacement,
  MateMessageOptions,
  MateMessageHandle,
} from './MateMessage/message'

// ---- MateMessageBox (modal confirm/alert/prompt) — drop-in for ElMessageBox ----
export { MateMessageBox } from './MateMessage/messageBox'
export { default as MateMessageBoxHost } from './MateMessage/MateMessageBoxHost.vue'
export type { MateBoxType, MateMessageBoxOptions } from './MateMessage/messageBox'
