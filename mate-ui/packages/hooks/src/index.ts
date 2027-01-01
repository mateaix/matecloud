// Shared composables
export { useAsync } from './useAsync'
export type { AsyncState, UseAsyncOptions, UseAsyncReturn } from './useAsync'

// Chat pure state machines
export {
  createGeneratingGateState,
  reduceGeneratingGate,
  isGeneratingActive,
  canSubmitImmediate,
} from './chat/generatingGate'
export type {
  GeneratingPhase,
  ActiveToolCall,
  GeneratingGateState,
  GeneratingGateEvent,
} from './chat/generatingGate'

export {
  createSseChunkParser,
  computeReconnectDelayMs,
  shouldAttachLiveStream,
  isTerminalTaskStatus,
} from './chat/sseFrameParser'
export type { ParsedSseFrame, SseChunkParser } from './chat/sseFrameParser'

export {
  shouldEnterFreeModeOnScrollUp,
  isGapAtBottom,
  computePrependScrollTop,
  createLoadOlderGate,
  canStartLoadOlder,
  reduceLoadOlderGate,
} from './chat/scrollAnchor'
export type {
  ScrollUpCheckOptions,
  LoadOlderPhase,
  LoadOlderGateState,
  LoadOlderGateEvent,
} from './chat/scrollAnchor'

export {
  CHAT_QUEUE_MAX_ITEMS,
  DEFAULT_ATTACHMENT_MAX_BYTES,
  DEFAULT_ATTACHMENT_EXTENSIONS,
  queueKeyFor,
  enqueueMessage,
  removeQueuedMessage,
  reclaimQueuedMessage,
  reorderQueuedMessage,
  dequeueHeadMessage,
  requeueFrontMessage,
  shouldFlushQueue,
  validateAttachmentFile,
  dedupAttachment,
  serializeDraftRecord,
  parseDraftRecord,
} from './chat/composerState'
export type {
  DraftAttachmentItem,
  QueuedChatMessage,
  AttachmentValidationConfig,
  AttachmentValidationResult,
  DraftStorageRecord,
} from './chat/composerState'

export {
  DEFAULT_DOCK_WIDTH_PX,
  DEFAULT_DOCK_HEIGHT_PX,
  DOCK_MIN_WIDTH_PX,
  DOCK_MIN_HEIGHT_PX,
  CHAT_MIN_MAIN_PX,
  createDockState,
  clampDockSize,
  openOrFocusDockTab,
  closeDockTab,
  selectDockTab,
  setDockOrientation,
  toggleDockMaximize,
  serializeDockPrefs,
  hydrateDockPrefs,
} from './chat/dockState'
export type {
  DockTabKind,
  DockSplitOrientation,
  DockTabItem,
  DockPrefs,
  DockWorkspaceState,
} from './chat/dockState'

export {
  isUserChatStep,
  classifyProcessKind,
  groupStepsIntoTurns,
  buildTrajectoryEntries,
} from './chat/turnModel'
export type {
  RawChatStep,
  RawApprovalItem,
  ChatProcessKind,
  ChatTurnProcessItem,
  ChatTurn,
  TrajectoryEntry,
} from './chat/turnModel'

// Chat Vue composables
export { useChatStreamSession, DEFAULT_SSE_REFRESH_EVENTS } from './chat/useChatStreamSession'
export type { UseChatStreamSessionOptions } from './chat/useChatStreamSession'

export { useChatScroll } from './chat/useChatScroll'
export type { UseChatScrollOptions } from './chat/useChatScroll'

export { useChatComposer } from './chat/useChatComposer'
export type { UseChatComposerOptions } from './chat/useChatComposer'

export { useChatDock } from './chat/useChatDock'
