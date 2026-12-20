// 独立开发入口：npm run dev -w @fl/oac-app 后访问 http://localhost:5181
// 内嵌到工作台时不会加载本文件，令牌、租户与权限由工作台注入
import { isMockEnabled } from './api'
import { ALL_OAC_PERMISSIONS } from './constants'
import { mount } from './micro'

mount('#app', {
  token: 'demo-token',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范集团',
  userName: '陈亦然',
  employeeId: 'u_chen',
  permissions: ALL_OAC_PERMISSIONS,
  roles: ['OAC_ADMIN'],
  // 默认演示数据；?oacMock=0 / VITE_OAC_MOCK=0 显式切换真实接口
  mock: isMockEnabled(false)
})
