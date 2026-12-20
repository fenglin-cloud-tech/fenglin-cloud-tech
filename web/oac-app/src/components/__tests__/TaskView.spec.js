import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import TaskView from '../TaskView.vue'

const task = {
  id: 'tk_001',
  code: 'OAC-216',
  title: '完成协同办公 P16 前端联调与截图交付',
  status: 'IN_PROGRESS',
  priority: 'HIGH',
  owner: '陈亦然',
  department: '数字化中心',
  collaborators: ['周予安', '林清越'],
  dueAt: '2026-12-18T18:00:00',
  progress: 72,
  tags: ['P16', '前端'],
  description: '按契约完成真实接口映射并补齐权限与响应式。',
  createdAt: '2026-12-14T09:00:00',
  updatedAt: '2026-12-18T08:50:00',
  comments: [
    { id: 'c_001', author: '林清越', at: '2026-12-17T17:20:00', content: '公告已读回执需要支持按部门筛选。' }
  ]
}

const doneTask = {
  ...task,
  id: 'tk_004',
  code: 'OAC-198',
  title: '工作台应用中心协同入口文案更新',
  status: 'DONE',
  priority: 'LOW',
  progress: 100,
  comments: []
}

const filters = { status: 'ALL', keyword: '' }

describe('任务协作', () => {
  it('看板按状态分列并展示任务卡片', () => {
    render(TaskView, {
      props: { items: [task, doneTask], filters, canWrite: true, view: 'board' }
    })

    expect(screen.getByText('待处理')).toBeInTheDocument()
    expect(screen.getByText('进行中')).toBeInTheDocument()
    expect(screen.getByText('待验收')).toBeInTheDocument()
    expect(screen.getAllByText('已完成').length).toBeGreaterThan(0)
    expect(screen.getByText('OAC-216')).toBeInTheDocument()
    expect(screen.getByText('OAC-198')).toBeInTheDocument()
  })

  it('点击任务卡片打开详情', async () => {
    const { emitted } = render(TaskView, {
      props: { items: [task], filters, canWrite: true, view: 'board' }
    })

    await fireEvent.click(screen.getByText('OAC-216'))
    expect(emitted().select[0]).toEqual(['tk_001'])
  })

  it('详情抽屉展示评论与状态流转，提交验收触发状态变更', async () => {
    const { emitted } = render(TaskView, {
      props: { items: [task], filters, selected: task, canWrite: true, view: 'board' }
    })

    expect(screen.getByText('任务描述')).toBeInTheDocument()
    expect(screen.getByText('公告已读回执需要支持按部门筛选。')).toBeInTheDocument()
    expect(screen.getByText('提交验收')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('输入评论'), '已完成接口映射，待验收。')
    await fireEvent.click(screen.getByRole('button', { name: '发表评论' }))
    expect(emitted().comment[0]).toEqual([{ id: 'tk_001', content: '已完成接口映射，待验收。' }])

    await fireEvent.click(screen.getByRole('button', { name: '提交验收' }))
    expect(emitted()['status-change'][0]).toEqual([{ id: 'tk_001', action: 'submit' }])
  })

  it('无任务写权限时禁用状态流转与评论', () => {
    render(TaskView, {
      props: { items: [task], filters, selected: task, canWrite: false, view: 'board' }
    })

    expect(screen.getByText('任务只读')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '提交验收' })).toBeDisabled()
    expect(screen.getByLabelText('输入评论')).toBeDisabled()
    expect(screen.getByText('缺少 oac:task:write，状态流转已禁用')).toBeInTheDocument()
  })

  it('列表视图按状态筛选', async () => {
    const { emitted } = render(TaskView, {
      props: { items: [task], filters, canWrite: true, view: 'list' }
    })

    expect(screen.getByRole('table')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '待验收' }))
    expect(emitted().search[0][0]).toMatchObject({ status: 'REVIEW' })
  })

  it('空列表展示空态与新建入口', () => {
    render(TaskView, {
      props: { items: [], filters, canWrite: true, view: 'board' }
    })

    expect(screen.getByText('没有匹配的任务')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: '新建任务' }).length).toBeGreaterThan(0)
  })
})
