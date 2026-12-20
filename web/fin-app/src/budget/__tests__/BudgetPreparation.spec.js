import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import BudgetPreparation from '../BudgetPreparation.vue'
import { createBudgetMockTransport } from '../mock'

async function buildClient({ withSave = true } = {}) {
  const transport = createBudgetMockTransport(undefined, { delay: 0 })
  const versions = (await transport.handle('/api/fin/budget/versions')).items
  const draft = versions.find(item => item.status === 'DRAFT')
  const detail = await transport.handle(`/api/fin/budget/versions/${draft.id}`)
  const client = {
    budgetVersions: vi.fn().mockResolvedValue({ items: versions }),
    budgetVersion: vi.fn().mockResolvedValue(detail)
  }
  if (withSave) {
    client.saveBudgetLines = vi.fn().mockResolvedValue(detail)
    client.submitBudgetVersion = vi.fn().mockResolvedValue(detail)
  }
  return { client, draft }
}

describe('按维度编制', () => {
  it('无编制权限时禁用保存与提交并说明原因', async () => {
    const { client } = await buildClient()
    render(BudgetPreparation, { props: { client, canWrite: false } })

    expect(await screen.findByRole('button', { name: '保存编制' })).toBeDisabled()
    expect(screen.getByRole('button', { name: '提交审批' })).toBeDisabled()
    expect(screen.getByText('fin:budget:write')).toBeInTheDocument()
  })

  it('有编制权限时可保存按维度编制数据', async () => {
    const { client, draft } = await buildClient()
    render(BudgetPreparation, { props: { client, canWrite: true, userName: '林清' } })

    const save = await screen.findByRole('button', { name: '保存编制' })
    await screen.findByText('按维度编制')
    expect(save).toBeEnabled()
    await fireEvent.click(save)

    expect(client.saveBudgetLines).toHaveBeenCalledTimes(1)
    expect(client.saveBudgetLines.mock.calls[0][0]).toBe(draft.id)
    expect(client.saveBudgetLines.mock.calls[0][1].lines.length).toBeGreaterThan(0)
  })

  it('草稿版本展示编制明细与合计', async () => {
    const { client } = await buildClient()
    render(BudgetPreparation, { props: { client, canWrite: true, userName: '林清' } })

    expect(await screen.findByText('按维度编制')).toBeInTheDocument()
    expect(screen.getByText('合计')).toBeInTheDocument()
    expect(screen.getAllByText('财务中心').length).toBeGreaterThan(0)
  })
})
