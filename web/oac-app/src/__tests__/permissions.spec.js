import { describe, expect, it } from 'vitest'
import {
  canAccessTab,
  createPermissionSet,
  hasReadAccess,
  permissionSummary,
  personaByPermissions
} from '../permissions'
import { OAC_PERMISSIONS } from '../constants'

describe('协同办公权限', () => {
  it('按权限点生成写操作能力', () => {
    const canWrite = permissionSummary([
      OAC_PERMISSIONS.READ,
      OAC_PERMISSIONS.TASK_WRITE
    ])

    expect(canWrite).toEqual({
      announcement: false,
      document: false,
      meeting: false,
      task: true,
      archiveWrite: false,
      archiveApprove: false,
      knowledgeWrite: false,
      knowledgeReview: false
    })
  })

  it('档案与知识库权限点分别控制页签与动作', () => {
    expect(canAccessTab([OAC_PERMISSIONS.ARCHIVE_READ], 'archive')).toBe(true)
    expect(canAccessTab([OAC_PERMISSIONS.READ], 'archive')).toBe(false)
    expect(canAccessTab([OAC_PERMISSIONS.KNOWLEDGE_READ], 'knowledge')).toBe(true)
    expect(canAccessTab([OAC_PERMISSIONS.ARCHIVE_READ], 'knowledge')).toBe(false)

    const canWrite = permissionSummary([
      OAC_PERMISSIONS.ARCHIVE_READ,
      OAC_PERMISSIONS.ARCHIVE_APPROVE,
      OAC_PERMISSIONS.KNOWLEDGE_READ,
      OAC_PERMISSIONS.KNOWLEDGE_REVIEW
    ])
    expect(canWrite.archiveApprove).toBe(true)
    expect(canWrite.archiveWrite).toBe(false)
    expect(canWrite.knowledgeReview).toBe(true)
    expect(canWrite.knowledgeWrite).toBe(false)
  })

  it('缺少 oac:read 时判定无访问权限', () => {
    expect(hasReadAccess([])).toBe(false)
    expect(hasReadAccess([OAC_PERMISSIONS.READ])).toBe(true)
    expect(hasReadAccess(['pay:read'])).toBe(false)
  })

  it('导航项按权限点过滤', () => {
    expect(canAccessTab([OAC_PERMISSIONS.READ], 'announcements')).toBe(true)
    expect(canAccessTab([], 'announcements')).toBe(false)
    expect(canAccessTab([OAC_PERMISSIONS.READ], 'unknown')).toBe(false)
  })

  it('真实权限反推出最接近的演示视角', () => {
    expect(personaByPermissions([OAC_PERMISSIONS.READ]).key).toBe('staff')
    expect(personaByPermissions([
      OAC_PERMISSIONS.READ,
      OAC_PERMISSIONS.MEETING_WRITE,
      OAC_PERMISSIONS.TASK_WRITE
    ]).key).toBe('manager')
    expect(personaByPermissions([
      OAC_PERMISSIONS.READ,
      OAC_PERMISSIONS.ANNOUNCEMENT_WRITE,
      OAC_PERMISSIONS.DOCUMENT_WRITE,
      OAC_PERMISSIONS.MEETING_WRITE,
      OAC_PERMISSIONS.TASK_WRITE
    ]).key).toBe('admin')
  })

  it('权限集合去重且忽略空值', () => {
    const set = createPermissionSet([OAC_PERMISSIONS.READ, '', null, OAC_PERMISSIONS.READ])
    expect(Array.from(set)).toEqual([OAC_PERMISSIONS.READ])
  })
})
