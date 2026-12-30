// 独立开发入口：npm run dev -w @fl/ai-app 后访问 http://localhost:5187
// 内嵌到工作台时不会加载本文件，令牌、租户与权限由工作台注入
import { isMockEnabled } from './api'
import { mount } from './micro'
import { ALL_AI_PERMISSIONS } from './constants'

const mock = isMockEnabled()

mount('#app', {
  token: '',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范集团',
  userName: '周衡',
  // 演示模式不注入真实权限，默认按「智能分析员」视角展示，?persona=none 可验证无权限态；
  // 真实模式按演示账号全量权限发起 /api/ai/** 请求，便于联调
  permissions: mock ? [] : ALL_AI_PERMISSIONS,
  roles: ['AI_ANALYST'],
  demo: true,
  // 默认演示数据；?aiMock=0 / VITE_AI_MOCK=0 显式切换真实接口
  mock
})
