// 独立开发入口：npm run dev -w @fl/pos-app 后访问 http://localhost:5190
// 内嵌到工作台时不会加载本文件，令牌、租户与权限由工作台注入
import { isMockEnabled } from './api'
import { mount } from './micro'
import { POS_PERMISSIONS } from './constants'

mount('#app', {
  token: '',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范集团',
  userName: '陈晓',
  permissions: Object.values(POS_PERMISSIONS),
  roles: ['POS_MANAGER'],
  // 默认演示数据；?posMock=0 / VITE_POS_MOCK=0 显式切换真实接口
  mock: isMockEnabled(false)
})
