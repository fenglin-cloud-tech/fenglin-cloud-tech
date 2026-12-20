import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import AssetFormDialog from '../AssetFormDialog.vue'

const categories = [
  { id: 'cat_it', name: '电子设备', usefulLifeMonths: 36 },
  { id: 'cat_office', name: '办公家具', usefulLifeMonths: 60 }
]
const locations = [{ id: 'loc_sh_zj', name: '上海张江总部', company: '上海总部' }]
const departments = [{ id: 'd_rd', name: '平台研发部' }]

describe('固定资产购置登记', () => {
  it('必填校验阻止空表单提交', async () => {
    const submitHandler = vi.fn()
    render(AssetFormDialog, { props: { categories, locations, departments, submitHandler } })

    await fireEvent.click(screen.getByRole('button', { name: '确认登记' }))
    expect(screen.getByRole('alert')).toHaveTextContent('请输入资产名称')
    expect(submitHandler).not.toHaveBeenCalled()
  })

  it('填写完整信息后提交并回传资产', async () => {
    const asset = { id: 'ast_new', assetNo: 'FA-2026-0023', name: '测试服务器' }
    const submitHandler = vi.fn().mockResolvedValue(asset)
    const onSubmitted = vi.fn()
    render(AssetFormDialog, {
      props: { categories, locations, departments, submitHandler, onSubmitted }
    })

    await fireEvent.update(screen.getByPlaceholderText('如：研发图形工作站'), '测试服务器')
    await fireEvent.update(screen.getByPlaceholderText('0.00'), '88000')
    await fireEvent.update(screen.getByPlaceholderText('CPU / 内存 / 尺寸等'), '2U / 64G')
    await fireEvent.click(screen.getByRole('button', { name: '确认登记' }))

    await waitFor(() => expect(submitHandler).toHaveBeenCalled())
    const payload = submitHandler.mock.calls[0][0]
    expect(payload.name).toBe('测试服务器')
    expect(payload.originalValue).toBe(88000)
    expect(payload.categoryId).toBe('cat_it')
    expect(payload.departmentId).toBe('d_rd')
    expect(onSubmitted).toHaveBeenCalledWith(asset)
  })

  it('接口失败时在表单内提示错误', async () => {
    const submitHandler = vi.fn().mockRejectedValue(new Error('资产编号已存在'))
    render(AssetFormDialog, { props: { categories, locations, departments, submitHandler } })

    await fireEvent.update(screen.getByPlaceholderText('如：研发图形工作站'), '测试服务器')
    await fireEvent.update(screen.getByPlaceholderText('0.00'), '88000')
    await fireEvent.click(screen.getByRole('button', { name: '确认登记' }))

    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent('资产编号已存在')
    )
  })
})
