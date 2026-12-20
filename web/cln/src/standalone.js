// 独立开发入口：npm run dev -w @fl/cln-app 后访问 http://localhost:5188
// 内嵌到工作台时不会加载本文件，令牌、租户与权限由工作台注入
import { isMockEnabled } from './api'
import { mount } from './micro'

mount('#app', {
  token: 'demo-token',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范医疗集团',
  userName: '周敏',
  permissions: [
    'cln:patient:read',
    'cln:patient:write',
    'cln:patient:merge',
    'cln:schedule:read',
    'cln:schedule:write',
    'cln:registration:read',
    'cln:registration:write',
    'cln:registration:cancel',
    'cln:visit:read',
    'cln:visit:start',
    'cln:visit:finish',
    'cln:visit:triage',
    'cln:queue:call',
    'cln:order:read',
    'cln:order:write',
    'cln:order:cancel',
    'cln:order:execute',
    'cln:emr:read',
    'cln:emr:write',
    'cln:emr:sign',
    'cln:lis:read',
    'cln:lis:write',
    'cln:pacs:read',
    'cln:pacs:write',
    'fin:medical:read',
    'fin:medical:write',
    'fin:medical:charge',
    'fin:medical:settle',
    'fin:medical:claim',
    'fin:medical:reconcile',
    'fin:medical:catalog:write'
  ],
  roles: ['TENANT_ADMIN'],
  // 默认演示数据；?clnMock=0 / VITE_CLN_MOCK=0 显式切换真实接口
  mock: isMockEnabled(false)
})
