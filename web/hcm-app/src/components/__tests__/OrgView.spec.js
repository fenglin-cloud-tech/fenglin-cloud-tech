import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, within } from '@testing-library/vue'
import OrgView from '../OrgView.vue'

const tree = [
  {
    id: 'd_root',
    name: '丰麟云创示范集团',
    code: 'HQ',
    leader: '周远',
    location: '上海',
    headcount: 12,
    establishment: 16,
    vacancy: 4,
    positions: [],
    children: [
      {
        id: 'd_rd',
        name: '研发中心',
        code: 'RD',
        leader: '陈立',
        location: '上海',
        headcount: 9,
        establishment: 12,
        vacancy: 3,
        positions: [],
        children: [
          {
            id: 'd_rd_platform',
            name: '平台研发部',
            code: 'RD-PF',
            leader: '王敏',
            location: '上海',
            headcount: 5,
            establishment: 6,
            vacancy: 1,
            positions: [
              { id: 'p1', departmentId: 'd_rd_platform', name: '前端工程师', code: 'RD-PF-FE', level: 'P5-P7', headcount: 2, establishment: 3, vacancy: 1 }
            ],
            children: []
          }
        ]
      },
      {
        id: 'd_hr',
        name: '人力资源部',
        code: 'HR',
        leader: '周琳',
        location: '上海',
        headcount: 3,
        establishment: 3,
        vacancy: 0,
        positions: [],
        children: []
      }
    ]
  }
]

const totals = { departmentCount: 4, headcount: 12, establishment: 16, vacancy: 4, probation: 2 }

function renderOrg(extra = {}) {
  return render(OrgView, {
    props: {
      tree,
      totals,
      selectedId: 'd_rd_platform',
      canOrgWrite: true,
      canEmployeeWrite: true,
      saveDepartment: vi.fn(),
      savePosition: vi.fn(),
      ...extra
    }
  })
}

describe('组织架构视图', () => {
  const treeView = () => within(screen.getByRole('tree'))

  it('展示部门层级、人数 / 编制与部门统计', () => {
    renderOrg()
    expect(screen.getByRole('tree')).toBeInTheDocument()
    expect(treeView().getByText('丰麟云创示范集团')).toBeInTheDocument()
    expect(treeView().getByText('平台研发部')).toBeInTheDocument()
    expect(treeView().getByText('5/6')).toBeInTheDocument()
    expect(treeView().getByText('人力资源部')).toBeInTheDocument()
    expect(screen.getByText('编制使用率')).toBeInTheDocument()
    expect(screen.getByText('83%')).toBeInTheDocument()
  })

  it('支持收起 / 展开部门节点', async () => {
    renderOrg()
    const toggle = screen.getByRole('button', { name: '收起研发中心' })
    await fireEvent.click(toggle)
    expect(treeView().queryByText('平台研发部')).not.toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '展开研发中心' }))
    expect(treeView().getByText('平台研发部')).toBeInTheDocument()
  })

  it('搜索部门时只保留命中分支并自动展开', async () => {
    renderOrg()
    await fireEvent.update(screen.getByLabelText('搜索部门'), '平台')
    expect(treeView().getByText('平台研发部')).toBeInTheDocument()
    expect(treeView().queryByText('人力资源部')).not.toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('搜索部门'), '不存在的部门')
    expect(screen.getByText('没有匹配的部门')).toBeInTheDocument()
  })

  it('组织写权限控制部门与岗位按钮', () => {
    renderOrg({ canOrgWrite: false, canEmployeeWrite: false })
    expect(screen.queryByRole('button', { name: '新建部门' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '新增岗位' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '入职办理' })).not.toBeInTheDocument()
  })

  it('新增部门会校验必填项并提交', async () => {
    const saveDepartment = vi.fn().mockResolvedValue({ id: 'd_new', name: '解决方案部' })
    renderOrg({ saveDepartment })
    await fireEvent.click(screen.getByRole('button', { name: '新建部门' }))
    await fireEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(screen.getByRole('alert')).toHaveTextContent('请输入部门名称')

    await fireEvent.update(screen.getByPlaceholderText('如：解决方案部'), '解决方案部')
    await fireEvent.update(screen.getByPlaceholderText('如：RD-SOL'), 'RD-SOL')
    await fireEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(saveDepartment).toHaveBeenCalledTimes(1)
    expect(saveDepartment.mock.calls[0][1]).toMatchObject({ name: '解决方案部', code: 'RD-SOL' })
  })
})
