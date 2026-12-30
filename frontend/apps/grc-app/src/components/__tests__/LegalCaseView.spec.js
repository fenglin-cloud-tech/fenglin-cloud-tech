import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import LegalCaseView from '../legal/LegalCaseView.vue'
import { createPermissionSet } from '../../permissions'
import { GRC_PERMISSIONS } from '../../constants'

const cases = [
  {
    id: 'lc_001',
    caseNo: 'LC-2026-001',
    title: '华东智造产线尾款拖欠诉讼',
    type: 'CONTRACT',
    typeLabel: '合同纠纷',
    roleLabel: '原告',
    counterparty: '华东智造股份有限公司',
    court: '上海市浦东新区人民法院',
    amount: 860000,
    owner: '王敏',
    lawyerName: '赵立',
    stage: 'EVIDENCE',
    stageLabel: '证据准备',
    risk: 'HIGH',
    riskLabel: '高风险',
    nextHearingDate: '2027-01-05',
    filedDate: '2026-08-01',
    summary: '等待一审开庭',
    timeline: [],
    evidence: []
  }
]

function setup(permissions = [GRC_PERMISSIONS.LEGAL_READ, GRC_PERMISSIONS.LEGAL_WRITE]) {
  const permissionSet = createPermissionSet(permissions)
  const client = {
    legalCases: vi.fn().mockResolvedValue(cases),
    legalCase: vi.fn().mockResolvedValue(cases[0]),
    advanceLegalCase: vi.fn().mockResolvedValue({ ...cases[0], stage: 'FIRST_HEARING', stageLabel: '一审开庭' })
  }
  const utils = render(LegalCaseView, {
    props: { permissionSet },
    global: {
      provide: { grc: { client, permissionSet, showToast: vi.fn(), userName: '王敏' } }
    }
  })
  return { ...utils, client, permissionSet }
}

describe('法务案件视图', () => {
  it('展示案件台账与阶段推进入口', async () => {
    setup()
    expect(await screen.findByText('华东智造产线尾款拖欠诉讼')).toBeInTheDocument()
    expect(screen.getByText('LC-2026-001 · 原告')).toBeInTheDocument()
    expect(screen.getAllByText('证据准备').length).toBeGreaterThan(0)
    expect(screen.getByLabelText('案件列表')).toBeInTheDocument()
  })

  it('无办理权限时隐藏阶段推进并给出说明', async () => {
    setup([GRC_PERMISSIONS.LEGAL_READ])
    expect(await screen.findByText('华东智造产线尾款拖欠诉讼')).toBeInTheDocument()
    expect(screen.getByRole('note')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '详情' }))
    const advance = await screen.findByRole('button', { name: /推进至/ })
    expect(advance).toBeDisabled()
  })

  it('详情加载后展示案件要素与证据材料', async () => {
    const { client } = setup()
    await fireEvent.click(await screen.findByRole('button', { name: '详情' }))
    await waitFor(() => expect(client.legalCase).toHaveBeenCalledWith('lc_001'))
    expect(await screen.findByText('案件要素')).toBeInTheDocument()
    expect(screen.getByText('上海市浦东新区人民法院')).toBeInTheDocument()
    expect(screen.getByText('赵立')).toBeInTheDocument()
  })
})
