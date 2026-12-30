import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import AssetListView from '../AssetListView.vue'

const items = [
  {
    id: 'ast_0001',
    assetNo: 'FA-2023-0001',
    name: '研发图形工作站',
    spec: 'Dell Precision 7960',
    categoryName: '电子设备',
    departmentName: '平台研发部',
    locationName: '上海张江总部 · 3F 研发区',
    userName: '陈涛',
    status: 'IN_USE',
    originalValue: 168000,
    netValue: 46500,
    startDate: '2023-03-15'
  },
  {
    id: 'ast_0008',
    assetNo: 'FA-2024-0008',
    name: '工业级 3D 打印机',
    spec: 'Raise3D Pro3 Plus',
    categoryName: '生产设备',
    departmentName: '产品设计部',
    locationName: '上海张江总部 · 3F 研发区',
    userName: '',
    status: 'IDLE',
    originalValue: 186000,
    netValue: 141200,
    startDate: '2024-07-01'
  }
]

const baseProps = {
  items,
  total: 22,
  page: 1,
  size: 10,
  filters: { keyword: '', categoryId: '', departmentId: '', locationId: '', status: 'ALL' },
  categories: [
    { id: 'cat_it', name: '电子设备' },
    { id: 'cat_machine', name: '生产设备' }
  ],
  departments: [{ id: 'd_rd', name: '平台研发部' }],
  locations: [{ id: 'loc_sh_zj', name: '上海张江总部 · 3F 研发区' }],
  summary: { count: 22, originalValue: 4476797, netValue: 3186420.55 }
}

describe('资产台账视图', () => {
  it('渲染台账行、金额与分页信息', () => {
    render(AssetListView, { props: baseProps })

    expect(screen.getByText('FA-2023-0001')).toBeInTheDocument()
    expect(screen.getByText('研发图形工作站')).toBeInTheDocument()
    expect(screen.getAllByText('在用').length).toBeGreaterThan(0)
    expect(screen.getAllByText('在库').length).toBeGreaterThan(0)
    expect(screen.getByText('¥168,000.00')).toBeInTheDocument()
    expect(screen.getByText('第 1-10 项 / 共 22 项')).toBeInTheDocument()
  })

  it('筛选条件变化时回传查询参数', async () => {
    const onSearch = vi.fn()
    render(AssetListView, { props: { ...baseProps, onSearch } })

    await fireEvent.update(screen.getByLabelText('资产关键词'), '打印机')
    await fireEvent.update(screen.getByLabelText('资产状态'), 'IDLE')
    await fireEvent.click(screen.getByRole('button', { name: '查询' }))

    expect(onSearch).toHaveBeenCalledWith({
      keyword: '打印机',
      categoryId: '',
      departmentId: '',
      locationId: '',
      status: 'IDLE'
    })
  })

  it('重置筛选并回传空条件', async () => {
    const onReset = vi.fn()
    render(AssetListView, {
      props: { ...baseProps, filters: { keyword: '打印机', categoryId: 'cat_it', status: 'IDLE' }, onReset }
    })

    await fireEvent.click(screen.getByRole('button', { name: '重置' }))
    expect(onReset).toHaveBeenCalled()
    expect(screen.getByLabelText('资产关键词')).toHaveValue('')
  })

  it('点击行与详情按钮均跳转资产卡片', async () => {
    const onView = vi.fn()
    render(AssetListView, { props: { ...baseProps, onView } })

    await fireEvent.click(screen.getByText('研发图形工作站'))
    expect(onView).toHaveBeenCalledWith('ast_0001')

    const links = screen.getAllByRole('button', { name: '详情' })
    await fireEvent.click(links[1])
    expect(onView).toHaveBeenCalledWith('ast_0008')
  })

  it('无写权限时隐藏购置登记，空结果展示空态', () => {
    render(AssetListView, { props: { ...baseProps, items: [], total: 0, canWrite: false } })

    expect(screen.queryByRole('button', { name: '购置登记' })).toBeNull()
    expect(screen.getByText('没有匹配的资产')).toBeInTheDocument()
  })

  it('有写权限时展示购置登记入口', async () => {
    const onCreate = vi.fn()
    render(AssetListView, { props: { ...baseProps, canWrite: true, onCreate } })

    await fireEvent.click(screen.getByRole('button', { name: '购置登记' }))
    expect(onCreate).toHaveBeenCalled()
  })
})
