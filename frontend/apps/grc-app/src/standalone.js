// 独立开发入口：npm run dev -w @fl/grc-app 后访问 http://localhost:5179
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
    'grc:read',
    'grc:contract:write',
    'grc:contract:approve',
    'grc:contract:sign',
    'grc:contract:archive',
    'grc:legal:read',
    'grc:legal:write',
    'grc:legal:close',
    'grc:audit:read',
    'grc:audit:write',
    'grc:audit:execute'
  ],
  roles: ['GRC_ADMIN'],
  // 默认演示数据；?grcMock=0 / VITE_GRC_MOCK=0 显式切换真实接口
  mock: isMockEnabled(false)
})
