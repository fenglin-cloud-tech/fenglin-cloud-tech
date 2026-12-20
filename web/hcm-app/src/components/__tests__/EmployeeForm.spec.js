import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import EmployeeForm from '../EmployeeForm.vue'

const departments = [{ id: 'd_rd_platform', name: '平台研发部', depth: 0 }]
const positions = [
  { id: 'p_pf_be', name: '后端工程师', departmentId: 'd_rd_platform', level: 'P5-P7' }
]
const options = {
  contractTypes: ['固定期限'],
  employmentTypes: ['全职', '实习'],
  genders: ['男', '女'],
  regularizeResults: ['通过', '延长试用'],
  offboardTypes: ['主动离职', '协商解除']
}
const employee = {
  id: 'emp_1016',
  name: '林悦',
  employeeNo: 'FL2026016',
  status: 'PROBATION',
  positionName: '后端工程师',
  departmentName: '平台研发部',
  departmentId: 'd_rd_platform',
  managerName: '王敏',
  level: 'P5'
}

function renderForm(mode, submitHandler, extra = {}) {
  return render(EmployeeForm, {
    props: {
      mode,
      employee: mode === 'onboard' ? null : employee,
      departments,
      positions,
      options,
      submitHandler,
      ...extra
    }
  })
}

async function fillOnboard() {
  await fireEvent.update(screen.getByPlaceholderText('请输入员工姓名'), '测试员工')
  await fireEvent.update(screen.getByPlaceholderText('11 位手机号'), '13900000001')
  await fireEvent.update(screen.getByPlaceholderText('name@fenglin.demo'), 'tester@fenglin.demo')
  await fireEvent.update(screen.getByLabelText(/所属部门/), 'd_rd_platform')
  await fireEvent.update(screen.getByLabelText(/任职岗位/), 'p_pf_be')
}

describe('入职 / 转正 / 调岗 / 离职表单', () => {
  it('入职表单校验必填项与格式', async () => {
    renderForm('onboard', vi.fn())
    await fireEvent.click(screen.getByRole('button', { name: '下一步' }))

    expect(screen.getByText('请输入员工姓名')).toBeInTheDocument()
    expect(screen.getByText('请输入 11 位有效手机号')).toBeInTheDocument()
    expect(screen.getByText('请输入有效邮箱地址')).toBeInTheDocument()
    expect(screen.getByText('请选择所属部门')).toBeInTheDocument()
    expect(screen.getByText('请选择任职岗位')).toBeInTheDocument()
  })

  it('入职流程包含确认步骤、提交与成功反馈', async () => {
    const submitHandler = vi.fn().mockResolvedValue({
      id: 'emp_new',
      name: '测试员工',
      employeeNo: 'FL2027001'
    })
    const { emitted } = renderForm('onboard', submitHandler)
    await fillOnboard()
    await fireEvent.click(screen.getByRole('button', { name: '下一步' }))

    expect(screen.getByText(/请确认以下信息/)).toBeInTheDocument()
    expect(screen.getByText('测试员工')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: '确认提交' }))
    expect(await screen.findByText('入职办理已提交')).toBeInTheDocument()
    expect(submitHandler).toHaveBeenCalledTimes(1)
    expect(submitHandler.mock.calls[0][0]).toMatchObject({
      name: '测试员工',
      phone: '13900000001',
      departmentId: 'd_rd_platform',
      positionId: 'p_pf_be'
    })
    expect(emitted().submitted).toHaveLength(1)
    expect(screen.getByText('FL2027001', { exact: false })).toBeInTheDocument()
  })

  it('提交失败时在确认页展示服务端错误', async () => {
    const submitHandler = vi.fn().mockRejectedValue(new Error('该手机号已被其他员工使用'))
    renderForm('onboard', submitHandler)
    await fillOnboard()
    await fireEvent.click(screen.getByRole('button', { name: '下一步' }))
    await fireEvent.click(screen.getByRole('button', { name: '确认提交' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('该手机号已被其他员工使用')
    expect(screen.queryByText('入职办理已提交')).not.toBeInTheDocument()
  })

  it('转正表单要求填写转正意见并提交生效日期', async () => {
    const submitHandler = vi.fn().mockResolvedValue({
      employee: { ...employee, status: 'ACTIVE', regularDate: '2026-12-20' }
    })
    renderForm('regularize', submitHandler)
    await fireEvent.click(screen.getByRole('button', { name: '下一步' }))
    expect(screen.getByText('请填写不少于 4 个字的转正意见')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText(/转正意见/), '试用期考核通过，同意转正')
    await fireEvent.click(screen.getByRole('button', { name: '下一步' }))
    await fireEvent.click(screen.getByRole('button', { name: '确认提交' }))

    expect(await screen.findByText('转正已生效')).toBeInTheDocument()
    expect(submitHandler.mock.calls[0][0]).toMatchObject({
      result: '通过',
      comment: '试用期考核通过，同意转正'
    })
  })

  it('离职表单必须勾选交接确认后才能进入确认页', async () => {
    const submitHandler = vi.fn().mockResolvedValue({
      employee: { ...employee, status: 'OFFBOARDED' }
    })
    renderForm('offboard', submitHandler)
    await fireEvent.update(screen.getByPlaceholderText('姓名'), '王敏')
    await fireEvent.update(screen.getByLabelText(/离职原因/), '个人职业发展原因，已完成交接')

    await fireEvent.click(screen.getByRole('button', { name: '下一步' }))
    expect(screen.getByText('请确认已完成工作交接与资产归还')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('checkbox'))
    await fireEvent.click(screen.getByRole('button', { name: '下一步' }))
    expect(screen.getByText(/请确认以下信息/)).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: '确认提交' }))
    expect(await screen.findByText('离职已办理')).toBeInTheDocument()
  })
})
