import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import DocumentView from '../DocumentView.vue'

const folders = [
  { id: 'fld_policy', name: '制度与流程', icon: '制', count: 4 },
  { id: 'fld_minutes', name: '会议纪要', icon: '纪', count: 2 }
]

const doc = {
  id: 'doc_001',
  folderId: 'fld_minutes',
  name: '协同办公 P16 迭代评审纪要',
  version: 'v0.3',
  type: 'DOC',
  size: 512000,
  updatedAt: '2026-12-18T16:20:00',
  owner: '林清越',
  department: '产品研发部',
  permission: 'DEPARTMENT',
  tags: ['P16', '协同办公'],
  summary: '确认公告已读回执、文档版本与任务看板的验收口径。',
  versions: [
    { version: 'v0.3', size: 512000, author: '林清越', note: '评审结论与待办同步', createdAt: '2026-12-18T16:20:00', current: true },
    { version: 'v0.2', size: 480000, author: '周予安', note: '补充版本对比说明', createdAt: '2026-12-17T11:00:00', current: false }
  ]
}

const filters = { keyword: '', folderId: 'ALL', permission: '' }

describe('文档库', () => {
  it('展示目录、文档列表、权限标识与版本记录', () => {
    render(DocumentView, {
      props: { folders, items: [doc], total: 1, selected: doc, filters, canWrite: true }
    })

    expect(screen.getAllByText('制度与流程').length).toBeGreaterThan(0)
    expect(screen.getByText('全部文档')).toBeInTheDocument()
    expect(screen.getAllByText('部门可见').length).toBeGreaterThan(0)
    expect(screen.getAllByText(doc.name).length).toBe(2)
    expect(screen.getByText('版本记录')).toBeInTheDocument()
    expect(screen.getAllByText('v0.3').length).toBeGreaterThan(0)
    expect(screen.getByText('当前版本')).toBeInTheDocument()
    expect(screen.getByText('评审结论与待办同步')).toBeInTheDocument()
  })

  it('无文档写权限时隐藏新建与上传版本入口', () => {
    render(DocumentView, {
      props: { folders, items: [doc], total: 1, selected: doc, filters, canWrite: false }
    })

    expect(screen.queryByRole('button', { name: '新建文档' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '上传新版本' })).not.toBeInTheDocument()
    expect(screen.getByText('文档只读')).toBeInTheDocument()
  })

  it('切换目录与选择文档触发查询与选中事件', async () => {
    const { emitted } = render(DocumentView, {
      props: { folders, items: [doc], total: 1, selected: doc, filters, canWrite: true }
    })

    await fireEvent.click(screen.getByRole('button', { name: /会议纪要/ }))
    expect(emitted().search[0][0]).toMatchObject({ folderId: 'fld_minutes' })

    await fireEvent.click(screen.getAllByText(doc.name)[0])
    expect(emitted().select[0]).toEqual(['doc_001'])
  })

  it('新建文档需填写名称并提交权限标识', async () => {
    const { emitted } = render(DocumentView, {
      props: { folders, items: [doc], total: 1, selected: doc, filters, canWrite: true }
    })

    await fireEvent.click(screen.getByRole('button', { name: '新建文档' }))
    await fireEvent.click(screen.getByRole('button', { name: '创建文档' }))
    expect(screen.getByText('请填写文档名称')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('文档名称'), '协同办公验收记录')
    await fireEvent.click(screen.getByRole('button', { name: '创建文档' }))
    const payload = emitted().create[0][0]
    expect(payload.name).toBe('协同办公验收记录')
    expect(payload.permission).toBe('DEPARTMENT')
  })
})
