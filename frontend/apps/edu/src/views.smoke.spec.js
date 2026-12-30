import { describe, expect, it } from 'vitest'
import { createHarness, settle } from './test-utils'

const modules = import.meta.glob('./views/**/*View.vue', { eager: true })

const views = Object.entries(modules).map(([path, module]) => ({
  name: path.replace('./views/', '').replace('.vue', ''),
  component: module.default
}))

describe('全部业务页面冒烟', () => {
  it('页面清单完整', () => {
    expect(views.map(item => item.name)).toEqual(expect.arrayContaining([
      'admission/AdmissionFunnelView',
      'admission/AdmissionPlansView',
      'admission/ApplicationsView',
      'admission/AdmissionExamsView',
      'admission/OffersView',
      'admission/EnrollmentsView',
      'student/StudentRosterView',
      'student/StudentChangesView',
      'student/StudentRegisterView',
      'student/StudentStatsView',
      'academic/CoursesView',
      'academic/TeachingPlansView',
      'academic/ClassesView',
      'academic/ScheduleBoardView',
      'academic/AcademicExamsView',
      'finance/FeeItemsView',
      'finance/BillsView',
      'finance/BillBatchView',
      'finance/PaymentDeskView',
      'finance/DeductView',
      'finance/ReductionsView',
      'finance/RefundsView',
      'finance/ArrearsView',
      'finance/InvoicesView'
    ]))
  })

  it.each(views)('$name 可加载并渲染', async ({ component }) => {
    const { wrapper } = createHarness(component)
    await settle(5)
    expect(wrapper.text().length).toBeGreaterThan(20)
    wrapper.unmount()
  })
})
