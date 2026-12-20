// 独立开发入口：npm run dev -w @fl/fin-app 后访问 http://localhost:5177
// 内嵌到工作台时不会加载本文件，令牌、租户与权限由工作台注入
import { isMockEnabled } from './api'
import { mount } from './micro'

mount('#app', {
  token: 'demo-token',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范集团',
  userName: '林清',
  permissions: [
    'fin:read',
    'fin:voucher:write',
    'fin:voucher:review',
    'fin:voucher:post',
    'fin:period:close',
    'fin:report:read',
    'fin:ar:read',
    'fin:ar:write',
    'fin:ar:issue',
    'fin:ar:receipt',
    'fin:ap:read',
    'fin:ap:write',
    'fin:ap:register',
    'fin:ap:payment',
    'fin:budget:read',
    'fin:budget:write',
    'fin:budget:approve',
    'fin:tax:read',
    'fin:tax:write',
    'fin:tax:file',
    'fin:travel:read',
    'fin:travel:write',
    'fin:travel:approve',
    'fin:treasury:read',
    'fin:treasury:write',
    'fin:treasury:execute',
    'fin:consolidation:read',
    'fin:consolidation:write',
    'fin:consolidation:run'
  ],
  roles: ['FIN_MANAGER'],
  // 默认演示数据；?finMock=0 / VITE_FIN_MOCK=0 显式切换真实接口
  mock: isMockEnabled(false)
})
