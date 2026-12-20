// 独立开发入口：npm run dev -w @fl/pay-app 后访问 http://localhost:5180
// 内嵌到工作台时不会加载本文件，令牌、租户与权限由工作台注入
import { isMockEnabled } from './api'
import { mount } from './micro'

mount('#app', {
  token: 'demo-token',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范集团',
  userName: '陈亦然',
  employeeId: 'E001',
  permissions: [
    'pay:read',
    'pay:salary:write',
    'pay:payroll:run',
    'pay:payroll:approve',
    'pay:payslip:read',
    'pay:tax:read'
  ],
  roles: ['PAYROLL_ADMIN'],
  // 默认演示数据；?payMock=0 / VITE_PAY_MOCK=0 显式切换真实接口
  mock: isMockEnabled(false)
})
