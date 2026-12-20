import { describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/vue'
import TrainingView from '../TrainingView.vue'

function course(overrides = {}) {
  return {
    id: 'crs_9001',
    code: 'TR-CRS-0001',
    title: '云原生安全开发规范',
    category: 'COMPLIANCE',
    format: 'BLENDED',
    status: 'PUBLISHED',
    level: '全员必修',
    durationHours: 8,
    instructorId: 'ins_1',
    instructorName: '王敏',
    departmentName: '平台研发部',
    objectives: ['掌握安全编码基线'],
    description: '面向研发与运维的安全必修课。',
    enrolledCount: 86,
    completionRate: 78,
    rating: 4.7,
    publishedAt: '2026-11-02',
    updatedAt: '2026-12-16',
    materials: [
      { id: 'mat_1', name: '云原生安全开发规范 V3.2.pdf', type: 'DOC', size: '4.6 MB', version: 'V3.2', updatedAt: '2026-12-16' }
    ],
    ...overrides
  }
}

function buildClient() {
  return {
    trainingCourses: vi.fn().mockResolvedValue({
      items: [course()],
      summary: { total: 1, published: 1, draft: 0, materials: 1, avgCompletion: 78 }
    }),
    trainingInstructors: vi.fn().mockResolvedValue({
      items: [{ id: 'ins_1', name: '王敏', title: '平台研发部负责人', type: 'INTERNAL' }]
    }),
    trainingCourse: vi.fn().mockResolvedValue(course())
  }
}

describe('培训与学习容器', () => {
  it('展示十个培训子页签与课程列表', async () => {
    render(TrainingView, {
      props: {
        client: buildClient(),
        permissions: ['hcm:training:read', 'hcm:training:write', 'hcm:training:publish']
      }
    })

    expect(screen.getByRole('heading', { name: '培训与学习' })).toBeInTheDocument()
    ;[
      '课程与课件',
      '讲师',
      '培训计划与预算',
      '报名与审批',
      '班次排课',
      '签到与学时',
      '考试与题库',
      '证书与到期提醒',
      '培训档案与学时统计',
      '合规完成率'
    ].forEach(label => {
      expect(screen.getByRole('button', { name: label })).toBeInTheDocument()
    })

    expect(await screen.findByText('云原生安全开发规范')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '新建课程' })).not.toBeDisabled()
  })

  it('缺少 hcm:training:read 时展示无权限说明', () => {
    render(TrainingView, {
      props: { client: buildClient(), permissions: ['hcm:read'] }
    })

    expect(screen.getByText('无培训与学习访问权限')).toBeInTheDocument()
    expect(screen.getByText(/hcm:training:read/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '课程与课件' })).not.toBeInTheDocument()
  })

  it('只读权限下禁用课程维护并说明缺少写权限', async () => {
    render(TrainingView, {
      props: { client: buildClient(), permissions: ['hcm:training:read'] }
    })

    expect(await screen.findByText('云原生安全开发规范')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '新建课程' })).toBeDisabled()
    expect(screen.getAllByText(/hcm:training:write/).length).toBeGreaterThan(0)
    // 契约只有 read/write/publish：审批与证书管理都指向 hcm:training:publish
    expect(screen.getAllByText(/hcm:training:publish/).length).toBeGreaterThan(1)
  })
})
