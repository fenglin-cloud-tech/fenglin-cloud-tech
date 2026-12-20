// 独立开发入口：npm run dev -w @fl/hcm-app 后访问 http://localhost:5176
// 内嵌到工作台时不会加载本文件，令牌与租户由工作台注入
import { mount } from './micro'

mount('#app', {
  token: 'demo-token',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范集团',
  userName: '张三',
  permissions: [
    'hcm:read',
    'hcm:employee:write',
    'hcm:org:write',
    'hcm:employee:offboard',
    'hcm:training:read',
    'hcm:training:write',
    'hcm:training:publish'
  ],
  roles: ['HR_ADMIN'],
  mock: true
})
