import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import HomeView from '../HomeView.vue'

const overview = {
  stats: {
    unreadAnnouncements: 2,
    pendingTodos: 3,
    todayMeetings: 1,
    activeTasks: 4,
    documents: 12
  },
  announcements: [
    {
      id: 'a_001',
      title: '关于 2027 年度组织架构调整的通知',
      category: 'NOTICE',
      priority: 'IMPORTANT',
      department: '人力资源部',
      author: '苏见微',
      publishedAt: '2026-12-17T09:00:00',
      readCount: 46,
      totalCount: 52,
      isRead: false
    }
  ],
  todos: [
    {
      id: 'td_001',
      title: '确认组织架构调整公告',
      type: 'ANNOUNCEMENT',
      priority: 'HIGH',
      dueAt: '2026-12-18T12:00:00',
      relatedId: 'a_001'
    }
  ],
  meetings: [
    {
      id: 'mt_001',
      title: '产品与研发周会',
      room: '云枢厅',
      startAt: '2026-12-18T09:30:00',
      endAt: '2026-12-18T10:30:00',
      status: 'BOOKED',
      participants: [{ id: 'u_lin' }, { id: 'u_chen' }]
    }
  ],
  tasks: [
    {
      id: 'tk_001',
      code: 'OAC-216',
      title: '完成协同办公 P16 前端联调',
      status: 'IN_PROGRESS',
      priority: 'HIGH',
      owner: '陈亦然',
      dueAt: '2026-12-18T18:00:00',
      progress: 72
    }
  ],
  schedule: []
}

describe('协同首页', () => {
  it('汇总公告、待办、今日会议与我的任务', () => {
    render(HomeView, {
      props: { overview, userName: '陈亦然', canWrite: { announcement: true, meeting: true, task: true } }
    })

    expect(screen.getByText(/陈亦然/)).toBeInTheDocument()
    expect(screen.getByText('公告与通知')).toBeInTheDocument()
    expect(screen.getAllByText('今日会议').length).toBeGreaterThan(0)
    expect(screen.getByText('我的待办')).toBeInTheDocument()
    expect(screen.getByText('我的任务')).toBeInTheDocument()
    expect(screen.getByText('关于 2027 年度组织架构调整的通知')).toBeInTheDocument()
    expect(screen.getByText('产品与研发周会')).toBeInTheDocument()
    expect(screen.getByText('OAC-216')).toBeInTheDocument()
    expect(screen.getAllByText('2').length).toBeGreaterThan(0)
  })

  it('点击公告与任务卡片进入对应微应用页面', async () => {
    const { emitted } = render(HomeView, {
      props: { overview, userName: '陈亦然', canWrite: { announcement: true } }
    })

    await fireEvent.click(screen.getByText('关于 2027 年度组织架构调整的通知'))
    expect(emitted().open[0]).toEqual([{ tab: 'announcements', id: 'a_001' }])

    await fireEvent.click(screen.getByText('OAC-216'))
    expect(emitted().open[1]).toEqual([{ tab: 'tasks', id: 'tk_001' }])
  })

  it('无写权限时展示只读视图且隐藏快捷发起入口', () => {
    render(HomeView, {
      props: { overview, userName: '陈亦然', canWrite: {} }
    })

    expect(screen.getByText('只读协作视图')).toBeInTheDocument()
    expect(screen.queryByText('发起公告')).not.toBeInTheDocument()
    expect(screen.queryByText('预约会议')).not.toBeInTheDocument()
  })

  it('加载失败时展示错误态并可重试', async () => {
    const { emitted } = render(HomeView, {
      props: { overview: null, error: '网关超时' }
    })

    expect(screen.getByText('协同首页加载失败')).toBeInTheDocument()
    expect(screen.getByText('网关超时')).toBeInTheDocument()
    await fireEvent.click(screen.getByText('重新加载'))
    expect(emitted().retry).toHaveLength(1)
  })
})
