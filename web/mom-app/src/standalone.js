// 独立开发入口：npm run dev -w @fl/mom-app 后访问 http://localhost:5186
// 内嵌到工作台时不会加载本文件，令牌、租户与权限由工作台注入
import { isMockEnabled } from './api'
import { mount } from './micro'
import { MOM_PERMISSIONS } from './constants'

mount('#app', {
  token: '',
  apiBase: '',
  tenantId: 'tnt_demo',
  tenantName: '丰麟云创示范集团',
  userName: '林清',
  permissions: Object.values(MOM_PERMISSIONS),
  roles: ['MOM_MANAGER'],
  // 默认演示数据；?momMock=0 / VITE_MOM_MOCK=0 显式切换真实接口
  mock: isMockEnabled(false)
})
