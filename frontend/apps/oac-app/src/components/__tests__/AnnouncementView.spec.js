import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import AnnouncementView from '../AnnouncementView.vue'

const item = {
  id: 'a_001',
  title: '关于 2027 年度组织架构调整与岗位任职的通知',
  category: 'NOTICE',
  status: 'PUBLISHED',
  priority: 'IMPORTANT',
  department: '人力资源部',
  author: '苏见微',
  publishedAt: '2026-12-17T09:00:00',
  updatedAt: '2026-12-17T09:00:00',
  summary: '调整部分一级部门职责与汇报关系。',
  readCount: 46,
  totalCount: 52,
  isRead: true,
  pinned: true
}

const selected = {
  ...item,
  audience: '全体员工',
  body: ['经集团管理委员会审议，现就组织架构调整通知如下。', '各部门须在 12 月 26 日前完成职责交接清单。'],
  attachments: [{ name: '组织架构调整方案.pdf', size: 1468006 }],
  receipts: [
    { userId: 'u_lin', name: '林清越', department: '产品研发部', readAt: '2026-12-17T09:12:00', channel: '工作台' }
  ]
}

const filters = { keyword: '', status: 'ALL', category: 'ALL' }

describe('公告中心', () => {
  it('展示公告列表、正文附件与已读回执', () => {
    render(AnnouncementView, {
      props: { items: [item], total: 1, selected, filters, canWrite: true }
    })

    expect(screen.getByText('公告列表')).toBeInTheDocument()
    expect(screen.getAllByText(item.title).length).toBeGreaterThan(0)
    expect(screen.getByText(/经集团管理委员会审议/)).toBeInTheDocument()
    expect(screen.getByText('组织架构调整方案.pdf')).toBeInTheDocument()
    expect(screen.getByText('46 / 52 人已读 · 88%')).toBeInTheDocument()
    expect(screen.getByText('林清越')).toBeInTheDocument()
  })

  it('无发布权限时隐藏发布与撤回入口', () => {
    render(AnnouncementView, {
      props: { items: [item], total: 1, selected, filters, canWrite: false }
    })

    expect(screen.queryByRole('button', { name: '发布公告' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '撤回公告' })).not.toBeInTheDocument()
    expect(screen.getByText('公告只读')).toBeInTheDocument()
  })

  it('发布公告时校验必填并提交发布载荷', async () => {
    const { emitted } = render(AnnouncementView, {
      props: { items: [item], total: 1, selected, filters, canWrite: true }
    })

    await fireEvent.click(screen.getByRole('button', { name: '发布公告' }))
    await fireEvent.click(screen.getByRole('button', { name: '立即发布' }))
    expect(screen.getByText('请填写公告标题')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('公告标题'), '关于年度预算申报的通知')
    await fireEvent.update(screen.getByLabelText('公告正文'), '请各部门于 12 月 26 日前完成申报。')
    await fireEvent.click(screen.getByRole('button', { name: '立即发布' }))

    const payload = emitted().publish[0][0]
    expect(payload.title).toBe('关于年度预算申报的通知')
    expect(payload.publish).toBe(true)
    expect(payload.content).toContain('12 月 26 日')
  })

  it('未读公告可标记已读，撤回需二次确认', async () => {
    const unread = { ...selected, isRead: false }
    const { emitted } = render(AnnouncementView, {
      props: { items: [item], total: 1, selected: unread, filters, canWrite: true }
    })

    await fireEvent.click(screen.getByRole('button', { name: '标记已读' }))
    expect(emitted()['mark-read'][0]).toEqual(['a_001'])

    await fireEvent.click(screen.getByRole('button', { name: '撤回公告' }))
    expect(screen.getByRole('button', { name: '确认撤回' })).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '确认撤回' }))
    expect(emitted().withdraw[0]).toEqual(['a_001'])
  })

  it('筛选条件变化时触发查询', async () => {
    const { emitted } = render(AnnouncementView, {
      props: { items: [item], total: 1, selected, filters }
    })

    await fireEvent.update(screen.getByLabelText('公告状态'), 'DRAFT')
    const payload = emitted().search[0][0]
    expect(payload.status).toBe('DRAFT')
  })
})
