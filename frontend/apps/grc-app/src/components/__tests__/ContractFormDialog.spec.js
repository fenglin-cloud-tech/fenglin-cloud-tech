import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import ContractFormDialog from '../ContractFormDialog.vue'

const templates = [
  {
    id: 'tpl_001',
    code: 'TPL-SALES-001',
    name: '标准销售合同（设备类）',
    type: 'SALES',
    typeLabel: '销售合同',
    version: 'v3.2',
    clauseCount: 2,
    clauseIds: ['cl_001', 'cl_002'],
    clauses: [{ id: 'cl_001' }, { id: 'cl_002' }]
  }
]

const clauses = [
  { id: 'cl_001', code: 'CL-001', title: '合同标的与交付', risk: 'MEDIUM', riskLabel: '中风险' },
  { id: 'cl_002', code: 'CL-002', title: '价款与支付方式', risk: 'LOW', riskLabel: '低风险' }
]

const parties = [{ id: 'cp_001', name: '华东智造股份有限公司' }]
const owners = [{ id: 'usr_1', name: '陈涛', department: '智能制造事业部' }]
const departments = [{ id: 'dept_1', name: '智能制造事业部' }]

function renderDialog(submitHandler = vi.fn().mockResolvedValue({ id: 'ctr_new', contractNo: 'CR-2026-019' })) {
  return {
    submitHandler,
    ...render(ContractFormDialog, {
      props: { templates, clauses, parties, owners, departments, submitHandler }
    })
  }
}

describe('合同起草/编辑表单', () => {
  it('默认套用首个模板并带出条款', () => {
    renderDialog()
    expect(screen.getByRole('heading', { name: '起草合同' })).toBeInTheDocument()
    expect(screen.getByText('已套用「标准销售合同（设备类）」，自动带出 2 条标准条款，可按需增删。')).toBeInTheDocument()
    expect(screen.getByText('已选择 2 条条款；高风险条款提交后将由法务重点会签。')).toBeInTheDocument()
  })

  it('缺少合同名称时阻止提交', async () => {
    const { submitHandler } = renderDialog()
    await fireEvent.click(screen.getByRole('button', { name: '保存草稿' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('请输入合同名称')
    expect(submitHandler).not.toHaveBeenCalled()
  })

  it('填写金额后提交合同草稿', async () => {
    const { submitHandler } = renderDialog()
    await fireEvent.update(screen.getByPlaceholderText('如：智能制造产线升级项目销售合同'), '年度设备采购合同')
    await fireEvent.update(screen.getByPlaceholderText('0.00'), '1200000')
    await fireEvent.click(screen.getByRole('button', { name: '保存草稿' }))

    await waitFor(() => expect(submitHandler).toHaveBeenCalledTimes(1))
    expect(submitHandler.mock.calls[0][0]).toMatchObject({
      name: '年度设备采购合同',
      type: 'SALES',
      counterpartyId: 'cp_001',
      counterpartyName: '华东智造股份有限公司',
      amount: 1200000,
      owner: '陈涛',
      templateId: 'tpl_001',
      clauseIds: ['cl_001', 'cl_002']
    })
  })
})
