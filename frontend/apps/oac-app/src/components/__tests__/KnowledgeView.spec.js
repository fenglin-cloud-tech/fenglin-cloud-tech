import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import KnowledgeView from '../KnowledgeView.vue'

const spaces = [
  {
    id: 'ks_policy',
    name: '制度与流程',
    icon: '制',
    articleCount: 2,
    categories: [
      { id: 'kc_office', spaceId: 'ks_policy', name: '协同办公制度', articleCount: 1 },
      { id: 'kc_security', spaceId: 'ks_policy', name: '信息安全', articleCount: 1 }
    ]
  },
  {
    id: 'ks_product',
    name: '产品与研发',
    icon: '研',
    articleCount: 1,
    categories: [
      { id: 'kc_workbench', spaceId: 'ks_product', name: '统一工作台', articleCount: 1 }
    ]
  }
]

const article = {
  id: 'ka_001',
  code: 'KB-2026-0142',
  spaceId: 'ks_policy',
  spaceName: '制度与流程',
  categoryId: 'kc_office',
  categoryName: '协同办公制度',
  title: '协同办公公告与已读回执操作指引',
  summary: '说明公告发布、撤回与已读回执的完整操作路径。',
  status: 'PUBLISHED',
  visibility: 'PUBLIC',
  author: '林清越',
  department: '产品研发部',
  version: 'v1.3',
  versionNo: 3,
  publishedAt: '2026-12-06T10:00:00',
  updatedAt: '2026-12-12T16:20:00',
  viewCount: 326,
  reviewer: '陈亦然',
  reviewComment: '',
  tags: ['公告', '已读回执'],
  content: ['本指引适用于公告中心。', '一、发布公告。', '二、阅读回执。'],
  attachments: [
    { id: 'att_001', name: '公告发布操作手册.pdf', size: 1258291, contentType: 'application/pdf', uploadedAt: '2026-12-06T09:30:00' }
  ],
  versions: [
    { version: 'v1.3', versionNo: 3, note: '补充撤回留痕要求', author: '林清越', createdAt: '2026-12-12T16:20:00', current: true },
    { version: 'v1.0', versionNo: 1, note: '首次发布', author: '林清越', createdAt: '2026-12-06T09:30:00', current: false }
  ],
  comments: [
    { id: 'kc_001', author: '苏见微', at: '2026-12-13T09:20:00', content: '建议补充复核责任人。' }
  ]
}

const filters = {
  keyword: '',
  spaceId: 'ALL',
  categoryId: 'ALL',
  status: 'ALL',
  visibility: 'ALL',
  sort: 'updated'
}

function renderView(overrides = {}) {
  return render(KnowledgeView, {
    props: {
      spaces,
      items: [article],
      total: 1,
      filters,
      selected: article,
      canWrite: true,
      canReview: true,
      ...overrides
    }
  })
}

describe('知识库', () => {
  it('展示知识空间、文章列表、可见性与正文、附件元数据', async () => {
    renderView()

    expect(screen.getAllByText('制度与流程').length).toBeGreaterThan(0)
    expect(screen.getAllByText('协同办公制度').length).toBeGreaterThan(0)
    expect(screen.getAllByText('全员可见').length).toBeGreaterThan(0)
    expect(screen.getAllByText('已发布').length).toBeGreaterThan(0)
    expect(screen.getByText('本指引适用于公告中心。')).toBeInTheDocument()
    expect(screen.getByText('公告发布操作手册.pdf')).toBeInTheDocument()
    expect(screen.getByText(/application\/pdf/)).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /版本历史/ }))
    expect(screen.getByText('补充撤回留痕要求')).toBeInTheDocument()
    expect(screen.getByText('当前版本')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /^评论/ }))
    expect(screen.getByText('建议补充复核责任人。')).toBeInTheDocument()
  })

  it('无知识创作权限时隐藏新建、编辑与评论并说明原因', async () => {
    renderView({ canWrite: false, canReview: false })

    expect(screen.queryByRole('button', { name: '新建文章' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '编辑文章' })).not.toBeInTheDocument()
    expect(screen.getByText('知识库只读')).toBeInTheDocument()
    expect(screen.getByText(/缺少 oac:knowledge:write/)).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /^评论/ }))
    expect(screen.getByText(/缺少 oac:knowledge:write，仅可浏览评论/)).toBeInTheDocument()
  })

  it('待审核文章显示审核动作，驳回必须填写审核意见', async () => {
    const pending = { ...article, status: 'PENDING', publishedAt: '' }
    const { emitted } = renderView({ selected: pending, items: [pending] })

    expect(screen.getAllByText('待审核').length).toBeGreaterThan(0)
    await fireEvent.click(screen.getByRole('button', { name: '驳回' }))
    await fireEvent.click(screen.getByRole('button', { name: '确认驳回' }))
    expect(screen.getByText('驳回文章需填写审核意见')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('审核意见'), '请补充审批层级')
    await fireEvent.click(screen.getByRole('button', { name: '确认驳回' }))
    expect(emitted().review[0][0]).toMatchObject({
      id: 'ka_001',
      approved: false,
      comment: '请补充审批层级'
    })
  })

  it('无审核权限时待审核文章提示所需权限点且不显示审核按钮', () => {
    const pending = { ...article, status: 'PENDING', publishedAt: '' }
    renderView({ selected: pending, items: [pending], canReview: false })

    expect(screen.queryByRole('button', { name: '审核通过' })).not.toBeInTheDocument()
    expect(screen.getByText(/需具备 oac:knowledge:publish 权限/)).toBeInTheDocument()
  })

  it('新建文章校验标题与正文并提交可见性', async () => {
    const { emitted } = renderView()

    await fireEvent.click(screen.getByRole('button', { name: '新建文章' }))
    await fireEvent.click(screen.getByRole('button', { name: '保存草稿' }))
    expect(screen.getByText('请填写文章标题')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('文章标题'), '档案借阅操作指引')
    await fireEvent.update(screen.getByLabelText('文章正文'), '第一段\n第二段')
    await fireEvent.update(screen.getByLabelText('文章可见性'), 'PUBLIC')
    await fireEvent.click(screen.getByRole('button', { name: '保存草稿' }))

    const payload = emitted().create[0][0]
    expect(payload.title).toBe('档案借阅操作指引')
    expect(payload.content).toBe('第一段\n第二段')
    expect(payload.visibility).toBe('PUBLIC')
  })
})
