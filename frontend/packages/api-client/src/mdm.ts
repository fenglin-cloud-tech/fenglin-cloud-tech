import { get, post } from './http'

/** MDM 后端统一返回 SNAKE_CASE；ID 以字符串/数字透传，禁止 Number() 转换。 */
export type MdmId = string | number

export interface MdmPartnerView {
  id: MdmId
  partner_code: string
  name: string
  short_name?: string | null
  unified_credit_code?: string | null
  partner_type: string
  status: string
  source_domain: string
  source_ref: string
  normalized_name?: string | null
  merged_into?: MdmId | null
  created_at?: string | null
}

export interface MdmPartnerCandidate {
  id: MdmId
  partner_code: string
  name: string
  normalized_name?: string | null
  status: string
}

export interface MdmPartnerCreateRequest {
  name: string
  short_name?: string
  unified_credit_code?: string
  legal_rep?: string
  contact_name?: string
  contact_phone?: string
  contact_email?: string
  partner_type?: string
  source_domain: string
  source_ref: string
  remark?: string
}

export interface MdmPartnerCreateResult {
  partner: MdmPartnerView
  duplicated: boolean
  candidates: MdmPartnerCandidate[]
}

export interface MdmAliasView {
  id: MdmId
  alias_type: string
  alias_value: string
  active: boolean
}

export interface MdmResolveView {
  requested_id: MdmId
  partner_id: MdmId
  partner_code: string
  name: string
  merged: boolean
}

export interface MdmMergeView {
  id: MdmId
  source_partner_id: MdmId
  target_partner_id: MdmId
  status: string
  reason?: string | null
  merged_at?: string | null
}

const BASE = '/api/mdm/v1'

export const mdmApi = {
  partners: {
    list(params: { keyword?: string; status?: string; page?: number; size?: number } = {}) {
      return get<MdmPartnerView[]>(`${BASE}/partners`, params)
    },
    get(id: MdmId) {
      return get<MdmPartnerView>(`${BASE}/partners/${id}`)
    },
    create(body: MdmPartnerCreateRequest) {
      return post<MdmPartnerCreateResult>(`${BASE}/partners`, body)
    },
    disable(id: MdmId) {
      return post<MdmPartnerView>(`${BASE}/partners/${id}/disable`)
    },
    enable(id: MdmId) {
      return post<MdmPartnerView>(`${BASE}/partners/${id}/enable`)
    },
    resolve(id: MdmId) {
      return get<MdmResolveView>(`${BASE}/partners/${id}/resolve`)
    },
    aliases(id: MdmId) {
      return get<MdmAliasView[]>(`${BASE}/partners/${id}/aliases`)
    },
    merge(body: { source_id: MdmId; target_id: MdmId; reason?: string }) {
      return post<MdmMergeView>(`${BASE}/partners/merge`, body)
    },
    revoke(mergeId: MdmId) {
      return post<MdmMergeView>(`${BASE}/partners/merges/${mergeId}/revoke`)
    },
  },
}
