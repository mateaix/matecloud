import { client } from '../client'
import type { Result } from '../../types/result'

export type AuthzConsistencyLevel = 'MINIMIZE_LATENCY' | 'AT_LEAST_AS_FRESH' | 'FULLY_CONSISTENT'

export interface AuthzModelItem {
  id: string
  tenantId: string
  modelVersion: string
  dslText: string
  compiledAstJson?: string
  status: 'DRAFT' | 'ACTIVE' | 'ARCHIVED' | string
  remark?: string
  createdBy?: string
  createdAt?: string
  updatedAt?: string
}

export interface AuthzTupleItem {
  id?: string
  tenantId?: string
  objectType: string
  objectId: string
  relation: string
  subjectType: string
  subjectId: string
  subjectRelation?: string
  conditionName?: string
  conditionContextJson?: string
  conditionContext?: Record<string, unknown>
  createdRevision?: number
  createdAt?: string
}

export interface AuthzChangelogItem {
  id: string
  tenantId: string
  revision: number
  op: 'WRITE' | 'DELETE' | string
  objectType: string
  objectId: string
  relation: string
  subjectType: string
  subjectId: string
  subjectRelation?: string
  conditionName?: string
  operatorId?: string
  traceId?: string
  createdAt?: string
}

export interface AuthzWriteTuplesReq {
  tenantId?: string
  writes?: AuthzTupleItem[]
  deletes?: AuthzTupleItem[]
  operatorId?: string
  traceId?: string
}

export interface AuthzWriteTuplesResp {
  revision: number
  zookie: string
}

export interface AuthzCheckReq {
  tenantId?: string
  objectType: string
  objectId: string
  relation: string
  subjectType: string
  subjectId: string
  subjectRelation?: string
  consistency?: AuthzConsistencyLevel
  zookie?: string
  debugTrace?: boolean
}

export interface AuthzCheckResp {
  allowed: boolean
  validUntilEpochMs?: number
  resolvedRevision: number
  cacheTier: string
  trace?: string[]
}

export interface AuthzExpandReq {
  tenantId?: string
  objectType: string
  objectId: string
  relation: string
  consistency?: AuthzConsistencyLevel
  zookie?: string
}

export interface UsersetTreeNode {
  nodeType: string
  objectRef: string
  relation: string
  subjects?: string[]
  children?: UsersetTreeNode[]
}

export interface AuthzExpandResp {
  root: UsersetTreeNode
  resolvedRevision: number
}

export interface OrgSyncResult {
  deptEdges: number
  memberEdges: number
  revision: number
  zookie: string
}

export const authzApi = {
  listModels: (tenantId?: string) =>
    client.get<any, Result<AuthzModelItem[]>>('/authz/models', { params: tenantId ? { tenantId } : undefined }),

  saveDraft: (data: { modelVersion: string; dslText: string; remark?: string }, tenantId?: string) =>
    client.post<any, Result<AuthzModelItem>>('/authz/models', data, { params: tenantId ? { tenantId } : undefined }),

  activateModel: (version: string, params?: { tenantId?: string; force?: boolean }) =>
    client.post<any, Result<AuthzWriteTuplesResp>>(`/authz/models/${encodeURIComponent(version)}/activate`, null, { params }),

  rollbackModel: (version: string, tenantId?: string) =>
    client.post<any, Result<AuthzWriteTuplesResp>>(`/authz/models/${encodeURIComponent(version)}/rollback`, null, {
      params: tenantId ? { tenantId } : undefined,
    }),

  listTuples: (params?: { tenantId?: string; objectType?: string; objectId?: string; relation?: string; limit?: number }) =>
    client.get<any, Result<AuthzTupleItem[]>>('/authz/tuples', { params }),

  writeTuples: (data: AuthzWriteTuplesReq) =>
    client.post<any, Result<AuthzWriteTuplesResp>>('/authz/tuples', data),

  check: (data: AuthzCheckReq) =>
    client.post<any, Result<AuthzCheckResp>>('/authz/check', data),

  expand: (data: AuthzExpandReq) =>
    client.post<any, Result<AuthzExpandResp>>('/authz/expand', data),

  listChangelogs: (params?: { tenantId?: string; limit?: number }) =>
    client.get<any, Result<AuthzChangelogItem[]>>('/authz/changelogs', { params }),

  syncOrg: (tenantId?: string) =>
    client.post<any, Result<OrgSyncResult>>('/authz/org/sync', null, { params: tenantId ? { tenantId } : undefined }),
}
