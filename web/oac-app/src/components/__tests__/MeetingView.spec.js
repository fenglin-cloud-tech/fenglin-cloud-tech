import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import MeetingView from '../MeetingView.vue'

const meetings = [
  {
    id: 'mt_001',
    title: '产品与研发周会',
    room: '云枢厅',
    roomId: 'room_yunshu',
    organizer: '林清越',
    startAt: '2026-12-18T09:30:00',
    endAt: '2026-12-18T10:30:00',
    status: 'BOOKED',
    type: '周会',
    participants: [
      { id: 'u_lin', name: '林清越', department: '产品研发部', role: '主持人', rsvp: 'ACCEPTED' },
      { id: 'u_gu', name: '顾行舟', department: '数字化中心', role: '参会人', rsvp: 'INVITED' }
    ],
    agenda: ['P16 协同办公前端联调进度', '2027 年 Q1 研发排期'],
    minutes: '',
    minutesUpdatedAt: ''
  }
]

const selected = {
  ...meetings[0],
  minutes: '1. 联调进度按计划推进。',
  minutesUpdatedAt: '2026-12-18T10:40:00'
}

const rooms = [
  { id: 'room_yunshu', name: '云枢厅', capacity: 16, floor: '12F', equipment: '视频会议 · 双屏' }
]

describe('会议室与预约', () => {
  it('展示月历、当日会议、参会人与纪要', () => {
    render(MeetingView, {
      props: {
        meetings,
        month: '2026-12',
        selectedDate: '2026-12-18',
        selected,
        rooms,
        canWrite: true
      }
    })

    expect(screen.getByText('2026年12月')).toBeInTheDocument()
    expect(screen.getAllByText('产品与研发周会').length).toBeGreaterThan(0)
    expect(screen.getAllByText(/参会人/).length).toBeGreaterThan(0)
    expect(screen.getByText('林清越')).toBeInTheDocument()
    expect(screen.getByText('待回复')).toBeInTheDocument()
    expect(screen.getByDisplayValue('1. 联调进度按计划推进。')).toBeInTheDocument()
    expect(screen.getByText('会议纪要')).toBeInTheDocument()
  })

  it('点击日期与会议触发切换事件', async () => {
    const { emitted } = render(MeetingView, {
      props: {
        meetings,
        month: '2026-12',
        selectedDate: '2026-12-18',
        selected,
        rooms
      }
    })

    await fireEvent.click(screen.getByRole('gridcell', { name: /2026-12-20/ }))
    expect(emitted()['date-change'][0]).toEqual(['2026-12-20'])

    const titles = screen.getAllByText('产品与研发周会')
    await fireEvent.click(titles[0])
    expect(emitted().select[0]).toEqual(['mt_001'])
  })

  it('保存会议纪要触发提交', async () => {
    const { emitted } = render(MeetingView, {
      props: {
        meetings,
        month: '2026-12',
        selectedDate: '2026-12-18',
        selected: meetings[0],
        rooms,
        canWrite: true
      }
    })

    await fireEvent.update(screen.getByLabelText('会议纪要'), '结论：P16 按计划上线。')
    await fireEvent.click(screen.getByRole('button', { name: '保存纪要' }))
    expect(emitted()['save-minutes'][0]).toEqual([{ id: 'mt_001', minutes: '结论：P16 按计划上线。' }])
  })

  it('无会议写权限时隐藏预约并只读展示纪要', () => {
    render(MeetingView, {
      props: {
        meetings,
        month: '2026-12',
        selectedDate: '2026-12-18',
        selected,
        rooms,
        canWrite: false
      }
    })

    expect(screen.queryByRole('button', { name: '预约会议' })).not.toBeInTheDocument()
    expect(screen.queryByLabelText('会议纪要')).not.toBeInTheDocument()
    expect(screen.getByText('会议只读')).toBeInTheDocument()
    expect(screen.getByText('1. 联调进度按计划推进。')).toBeInTheDocument()
  })
})
