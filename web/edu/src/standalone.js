// 独立开发入口：npm run dev -w @fl/edu-app 后访问 http://localhost:5189
// 内嵌到工作台时不会加载本文件，令牌、租户、权限与组织由工作台注入
import { isMockEnabled } from './api'
import { mount } from './micro'

mount('#app', {
  token: 'demo-token',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范集团',
  userName: '周敏',
  permissions: [],
  roles: [],
  // 默认演示数据；?eduMock=0 / VITE_EDU_MOCK=0 显式切换真实接口
  mock: isMockEnabled(false)
})
