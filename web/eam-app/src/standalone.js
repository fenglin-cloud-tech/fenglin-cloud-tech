// 独立开发入口：npm run dev -w @fl/eam-app 后访问 http://localhost:5178
// 内嵌到工作台时不会加载本文件，令牌、租户与权限由工作台注入
import { isMockEnabled } from './api'
import { mount } from './micro'

mount('#app', {
  token: 'demo-token',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范集团',
  userName: '周敏',
  permissions: [
    'eam:read',
    'eam:asset:write',
    'eam:asset:dispose',
    'eam:depreciation:run',
    'eam:inventory:write',
    'eam:facility:read',
    'eam:facility:write',
    'eam:visitor:read',
    'eam:visitor:write'
  ],
  roles: ['EAM_ADMIN'],
  // 默认演示数据；?eamMock=0 / VITE_EAM_MOCK=0 显式切换真实接口
  mock: isMockEnabled(false)
})
