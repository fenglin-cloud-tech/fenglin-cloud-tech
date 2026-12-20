import { describe, expect, it } from 'vitest'
import { appendAiEntries, appendBiEntries, appendMomEntries, appendOacEntries, expandAppEntries, normalizeAppManifest } from '../constants'

describe('工作台应用清单接管', () => {
  it('资产占位在后端未订阅时也接管为可启动的固定资产入口', () => {
    const app = normalizeAppManifest({
      appId: 'fl-asset',
      name: '丰麟云资产',
      brand: '丰麟云资产',
      domain: 'AST',
      description: '固定资产台账、折旧与盘点',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })

    expect(app.name).toBe('丰麟云资产·固定资产')
    expect(app.entryPath).toBe('/apps/eam')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')
  })

  it('合同占位接管为可启动的合同全生命周期入口', () => {
    const app = normalizeAppManifest({
      appId: 'fl-ctr',
      name: '丰麟云合同',
      brand: '丰麟云合同',
      domain: 'CTR',
      description: '合同起草、会签、用印与履约跟踪',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })

    expect(app.name).toBe('丰麟云合同·合同全生命周期')
    expect(app.entryPath).toBe('/apps/grc')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')
  })

  it('薪酬占位接管为可启动的薪酬与个税入口', () => {
    const app = normalizeAppManifest({
      appId: 'fl-pay',
      name: '丰麟云人力·薪酬',
      brand: '丰麟云人力',
      domain: 'PAY',
      description: '薪酬核算与工资发放',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })

    expect(app.name).toBe('丰麟云人力·薪酬与个税')
    expect(app.entryPath).toBe('/apps/pay')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')
  })

  it('协同占位接管为可启动的协同办公入口', () => {
    const app = normalizeAppManifest({
      appId: 'fl-oa',
      name: '丰麟云协同',
      brand: '丰麟云协同',
      domain: 'OA',
      description: '公文、会议、待办与知识库',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })

    expect(app.name).toBe('丰麟云协同·协同办公')
    expect(app.entryPath).toBe('/apps/oac')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')
  })

  it('未订阅的其他应用保持原占位状态', () => {
    const app = normalizeAppManifest({
      appId: 'fl-hcm',
      name: '丰麟云人力',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED'
    })
    expect(app.name).toBe('丰麟云人力')
    expect(app.entryPath).toBeUndefined()
  })

  it('法务与诉讼、内控与审计入口在合同应用之后展开并指向页签', () => {
    const apps = expandAppEntries([
      { appId: 'fl-ctr', name: '丰麟云合同·合同全生命周期', subscription: 'SUBSCRIBED' },
      { appId: 'fl-pay', name: '丰麟云人力·薪酬与个税', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-ctr',
      'fl-grc-legal',
      'fl-grc-audit',
      'fl-pay'
    ])
    expect(apps[1].entryPath).toBe('/apps/grc?tab=legal')
    expect(apps[1].name).toBe('丰麟云合同·法务与诉讼')
    expect(apps[2].entryPath).toBe('/apps/grc?tab=audit')
    expect(apps[2].name).toBe('丰麟云合同·内控与审计')
  })

  it('合同页签入口不重复展开已存在的清单项', () => {
    const apps = expandAppEntries([
      { appId: 'fl-ctr', name: '丰麟云合同·合同全生命周期', subscription: 'SUBSCRIBED' },
      { appId: 'fl-grc-legal', name: '丰麟云合同·法务与诉讼', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.filter(item => item.appId === 'fl-grc-legal')).toHaveLength(1)
    expect(apps.filter(item => item.appId === 'fl-grc-audit')).toHaveLength(1)
  })

  it('考勤、招聘、绩效与培训入口继续在组织人事之后展开', () => {
    const apps = expandAppEntries([
      { appId: 'fl-hcm', name: '丰麟云人力·组织人事', subscription: 'SUBSCRIBED' },
      { appId: 'fl-asset', name: '丰麟云资产·固定资产', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-hcm',
      'fl-hcm-att',
      'fl-hcm-recruit',
      'fl-hcm-perf',
      'fl-hcm-training',
      'fl-asset',
      'fl-asset-facility'
    ])
    expect(apps[1].entryPath).toBe('/apps/hcm?tab=attendance')
    expect(apps[2].entryPath).toBe('/apps/hcm?tab=recruit')
    expect(apps[2].name).toBe('丰麟云人力·招聘与人才')
    expect(apps[3].entryPath).toBe('/apps/hcm?tab=performance')
    expect(apps[3].name).toBe('丰麟云人力·绩效与目标')
    expect(apps[4].entryPath).toBe('/apps/hcm?tab=training')
    expect(apps[4].name).toBe('丰麟云人力·培训与学习')
    expect(apps[6].entryPath).toBe('/apps/eam?tab=facility')
    expect(apps[6].name).toBe('丰麟云资产·设施与空间')
  })

  it('后端已返回 fl-eam-facility 时不再重复展开设施与空间入口', () => {
    const manifest = normalizeAppManifest({
      appId: 'fl-eam-facility',
      name: '设施与空间',
      subscription: 'SUBSCRIBED',
      availability: 'READY'
    })
    const apps = expandAppEntries([
      { appId: 'fl-asset', name: '丰麟云资产·固定资产', subscription: 'SUBSCRIBED' },
      manifest
    ])
    expect(apps.filter(item => item.entryPath === '/apps/eam?tab=facility')).toHaveLength(1)
    expect(manifest.name).toBe('丰麟云资产·设施与空间')
    expect(manifest.entryPath).toBe('/apps/eam?tab=facility')
  })

  it('招聘、绩效与培训入口不重复展开已存在的清单项', () => {
    const apps = expandAppEntries([
      { appId: 'fl-hcm', name: '丰麟云人力·组织人事', subscription: 'SUBSCRIBED' },
      { appId: 'fl-hcm-recruit', name: '丰麟云人力·招聘与人才', subscription: 'SUBSCRIBED' },
      { appId: 'fl-hcm-perf', name: '丰麟云人力·绩效与目标', subscription: 'SUBSCRIBED' },
      { appId: 'fl-hcm-training', name: '丰麟云人力·培训与学习', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.filter(item => item.appId === 'fl-hcm-recruit')).toHaveLength(1)
    expect(apps.filter(item => item.appId === 'fl-hcm-perf')).toHaveLength(1)
    expect(apps.filter(item => item.appId === 'fl-hcm-training')).toHaveLength(1)
  })

  it('培训与学习占位接管为可启动入口并指向培训页签', () => {
    const app = normalizeAppManifest({
      appId: 'fl-hcm-training',
      name: '丰麟云人力·培训',
      brand: '丰麟云人力',
      domain: 'HCM',
      description: '课程、计划、报名与证书',
      subscription: 'SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(app.name).toBe('丰麟云人力·培训与学习')
    expect(app.entryPath).toBe('/apps/hcm?tab=training')
    expect(app.availability).toBe('READY')
  })

  it('应收应付占位也接管为可启动入口', () => {
    const ar = normalizeAppManifest({
      appId: 'fl-fin-ar',
      name: '丰麟云财务·应收与收入',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    const ap = normalizeAppManifest({
      appId: 'fl-fin-ap',
      name: '丰麟云财务·应付与结算',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(ar.entryPath).toBe('/apps/fin?tab=ar')
    expect(ar.availability).toBe('READY')
    expect(ap.entryPath).toBe('/apps/fin?tab=ap')
    expect(ap.availability).toBe('READY')
  })

  it('全面预算与税务占位也接管为可启动入口', () => {
    const budget = normalizeAppManifest({
      appId: 'fl-fin-budget',
      name: '丰麟云财务·全面预算',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    const tax = normalizeAppManifest({
      appId: 'fl-fin-tax',
      name: '丰麟云财务·税务与发票',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(budget.entryPath).toBe('/apps/fin?tab=budget')
    expect(budget.availability).toBe('READY')
    expect(tax.entryPath).toBe('/apps/fin?tab=tax')
    expect(tax.availability).toBe('READY')
  })

  it('应收与应付入口在财务会计之后展开并指向对应页签', () => {
    const apps = expandAppEntries([
      { appId: 'fl-fin', name: '丰麟云财务·财务会计', subscription: 'SUBSCRIBED' },
      { appId: 'fl-asset', name: '丰麟云资产·固定资产', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-fin',
      'fl-fin-ar',
      'fl-fin-ap',
      'fl-fin-budget',
      'fl-fin-tax',
      'fl-fin-travel',
      'fl-fin-treasury',
      'fl-fin-consolidation',
      'fl-asset',
      'fl-asset-facility'
    ])
    expect(apps[1].entryPath).toBe('/apps/fin?tab=ar')
    expect(apps[1].name).toBe('丰麟云财务·应收与收入')
    expect(apps[2].entryPath).toBe('/apps/fin?tab=ap')
    expect(apps[2].name).toBe('丰麟云财务·应付与结算')
    expect(apps[3].entryPath).toBe('/apps/fin?tab=budget')
    expect(apps[3].name).toBe('丰麟云财务·全面预算')
    expect(apps[4].entryPath).toBe('/apps/fin?tab=tax')
    expect(apps[4].name).toBe('丰麟云财务·税务与发票')
    expect(apps[5].entryPath).toBe('/apps/fin?tab=travel')
    expect(apps[5].name).toBe('丰麟云财务·商旅与差旅')
    expect(apps[6].entryPath).toBe('/apps/fin?tab=treasury')
    expect(apps[6].name).toBe('丰麟云财务·资金与银企')
    expect(apps[7].entryPath).toBe('/apps/fin?tab=consolidation')
    expect(apps[7].name).toBe('丰麟云财务·集团合并')
  })

  it('商旅、资金与合并占位也接管为可启动入口', () => {
    const travel = normalizeAppManifest({
      appId: 'fl-fin-travel',
      name: '丰麟云财务·商旅与差旅',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    const treasury = normalizeAppManifest({
      appId: 'fl-fin-treasury',
      name: '丰麟云财务·资金与银企',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    const consolidation = normalizeAppManifest({
      appId: 'fl-fin-consolidation',
      name: '丰麟云财务·集团合并',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(travel.entryPath).toBe('/apps/fin?tab=travel')
    expect(travel.availability).toBe('READY')
    expect(treasury.entryPath).toBe('/apps/fin?tab=treasury')
    expect(treasury.availability).toBe('READY')
    expect(consolidation.entryPath).toBe('/apps/fin?tab=consolidation')
    expect(consolidation.availability).toBe('READY')
  })

  it('应收应付入口不重复展开已存在的清单项', () => {
    const apps = expandAppEntries([
      { appId: 'fl-fin', name: '丰麟云财务·财务会计', subscription: 'SUBSCRIBED' },
      { appId: 'fl-fin-ar', name: '丰麟云财务·应收与收入', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.filter(item => item.appId === 'fl-fin-ar')).toHaveLength(1)
    expect(apps.filter(item => item.appId === 'fl-fin-ap')).toHaveLength(1)
  })

  it('未订阅的财务会计不展开应收应付入口', () => {
    const apps = expandAppEntries([
      { appId: 'fl-fin', name: '丰麟云财务·财务会计', subscription: 'NOT_SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual(['fl-fin'])
  })

  it('供应链占位接管为可启动的供应商管理入口', () => {
    const app = normalizeAppManifest({
      appId: 'fl-scm',
      name: '丰麟云供应链',
      brand: '丰麟云供应链',
      domain: 'SCM',
      description: '采购、库存、物流与供应商协同',
      subscription: 'SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })

    expect(app.name).toBe('丰麟云供应链·供应商管理')
    expect(app.entryPath).toBe('/apps/scm?tab=supplier')
    expect(app.availability).toBe('READY')
  })

  it('供应链在供应商管理之后展开采购、库存、物流与补货入口', () => {
    const apps = expandAppEntries([
      { appId: 'fl-scm', name: '丰麟云供应链·供应商管理', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-scm',
      'fl-scm-purchase',
      'fl-scm-inventory',
      'fl-scm-logistics',
      'fl-scm-replenishment'
    ])
    expect(apps[1].name).toBe('丰麟云供应链·采购管理')
    expect(apps[1].entryPath).toBe('/apps/scm?tab=purchase')
    expect(apps[2].name).toBe('丰麟云供应链·库存与仓储')
    expect(apps[2].entryPath).toBe('/apps/scm?tab=inventory')
    expect(apps[3].name).toBe('丰麟云供应链·物流与运输')
    expect(apps[3].entryPath).toBe('/apps/scm?tab=logistics')
    expect(apps[4].name).toBe('丰麟云供应链·需求计划与补货')
    expect(apps[4].entryPath).toBe('/apps/scm?tab=replenishment')
  })

  it('物流与补货入口不重复展开，占位清单也接管为可启动入口', () => {
    const apps = expandAppEntries([
      { appId: 'fl-scm', name: '丰麟云供应链·供应商管理', subscription: 'SUBSCRIBED' },
      { appId: 'fl-scm-logistics', name: '丰麟云供应链·物流与运输', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.filter(item => item.appId === 'fl-scm-logistics')).toHaveLength(1)
    expect(apps.filter(item => item.appId === 'fl-scm-replenishment')).toHaveLength(1)

    const placeholder = normalizeAppManifest({
      appId: 'fl-scm-replenishment',
      name: '丰麟云供应链',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(placeholder.name).toBe('丰麟云供应链·需求计划与补货')
    expect(placeholder.entryPath).toBe('/apps/scm?tab=replenishment')
    expect(placeholder.subscription).toBe('SUBSCRIBED')
    expect(placeholder.availability).toBe('READY')
  })

  it('客户域占位接管为可启动的客户 360 入口', () => {
    const app = normalizeAppManifest({
      appId: 'fl-crm',
      name: '丰麟云客户',
      brand: '丰麟云客户',
      domain: 'CRM',
      description: '线索、商机、客户与服务工单',
      subscription: 'SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })

    expect(app.name).toBe('丰麟云客户·客户 360')
    expect(app.entryPath).toBe('/apps/crm?tab=account')
    expect(app.availability).toBe('READY')
  })

  it('客户 360 之后展开线索与商机、报价与销售合同、订单与履约、会员与营销、售后服务与工单、渠道与经销入口', () => {
    const apps = expandAppEntries([
      { appId: 'fl-crm', name: '丰麟云客户·客户 360', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-crm',
      'fl-crm-lead',
      'fl-crm-quote',
      'fl-crm-order',
      'fl-crm-member',
      'fl-crm-service',
      'fl-crm-channel'
    ])
    expect(apps[1].name).toBe('丰麟云客户·线索与商机')
    expect(apps[1].entryPath).toBe('/apps/crm?tab=lead')
    expect(apps[2].name).toBe('丰麟云客户·报价与销售合同')
    expect(apps[2].entryPath).toBe('/apps/crm?tab=quote')
    expect(apps[3].name).toBe('丰麟云客户·订单与履约')
    expect(apps[3].entryPath).toBe('/apps/crm?tab=order')
    expect(apps[4].name).toBe('丰麟云客户·会员与营销')
    expect(apps[4].entryPath).toBe('/apps/crm?tab=member')
    expect(apps[5].name).toBe('丰麟云客户·售后服务与工单')
    expect(apps[5].entryPath).toBe('/apps/crm?tab=service')
    expect(apps[6].name).toBe('丰麟云客户·渠道与经销')
    expect(apps[6].entryPath).toBe('/apps/crm?tab=channel')
  })

  it('客户域子入口不重复展开已存在的清单项，未订阅时不展开', () => {
    const expanded = expandAppEntries([
      { appId: 'fl-crm', name: '丰麟云客户·客户 360', subscription: 'SUBSCRIBED' },
      { appId: 'fl-crm-lead', name: '丰麟云客户·线索与商机', subscription: 'SUBSCRIBED' },
      { appId: 'fl-crm-order', name: '丰麟云客户·订单与履约', subscription: 'SUBSCRIBED' }
    ])
    expect(expanded.filter(item => item.appId === 'fl-crm-lead')).toHaveLength(1)
    expect(expanded.filter(item => item.appId === 'fl-crm-quote')).toHaveLength(1)
    expect(expanded.filter(item => item.appId === 'fl-crm-order')).toHaveLength(1)
    expect(expanded.filter(item => item.appId === 'fl-crm-member')).toHaveLength(1)
    expect(expanded.filter(item => item.appId === 'fl-crm-service')).toHaveLength(1)
    expect(expanded.filter(item => item.appId === 'fl-crm-channel')).toHaveLength(1)

    const closed = expandAppEntries([
      { appId: 'fl-crm', name: '丰麟云客户', subscription: 'NOT_SUBSCRIBED' }
    ])
    expect(closed.map(item => item.appId)).toEqual(['fl-crm'])
  })

  it('项目域占位接管为可启动的立项与计划入口', () => {
    const app = normalizeAppManifest({
      appId: 'fl-prj',
      name: '丰麟云项目',
      brand: '丰麟云项目',
      domain: 'PRJ',
      description: '项目立项、计划、工时与交付管理',
      subscription: 'SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })

    expect(app.name).toBe('丰麟云项目·立项与计划')
    expect(app.entryPath).toBe('/apps/pm?tab=project')
    expect(app.availability).toBe('READY')
  })

  it('立项与计划之后展开执行与工时、成本与收入入口', () => {
    const apps = expandAppEntries([
      { appId: 'fl-prj', name: '丰麟云项目·立项与计划', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-prj',
      'fl-pm-execution',
      'fl-pm-finance'
    ])
    expect(apps[1].name).toBe('丰麟云项目·执行与工时')
    expect(apps[1].entryPath).toBe('/apps/pm?tab=execution')
    expect(apps[2].name).toBe('丰麟云项目·成本与收入')
    expect(apps[2].entryPath).toBe('/apps/pm?tab=finance')
  })

  it('项目域子入口不重复展开，未订阅时不展开', () => {
    const expanded = expandAppEntries([
      { appId: 'fl-prj', name: '丰麟云项目·立项与计划', subscription: 'SUBSCRIBED' },
      { appId: 'fl-pm-execution', name: '丰麟云项目·执行与工时', subscription: 'SUBSCRIBED' }
    ])
    expect(expanded.filter(item => item.appId === 'fl-pm-execution')).toHaveLength(1)
    expect(expanded.filter(item => item.appId === 'fl-pm-finance')).toHaveLength(1)

    const closed = expandAppEntries([
      { appId: 'fl-prj', name: '丰麟云项目', subscription: 'NOT_SUBSCRIBED' }
    ])
    expect(closed.map(item => item.appId)).toEqual(['fl-prj'])
  })

  it('数据域清单始终并列展开驾驶舱 / 自助分析 / 指标资产三个入口', () => {
    const apps = appendBiEntries([
      { appId: 'fl-exp', name: '丰麟云财务·费用报销', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-exp',
      'fl-bi-dashboard',
      'fl-bi-analysis',
      'fl-bi-metric'
    ])
    expect(apps[1].entryPath).toBe('/apps/bi?tab=dashboard')
    expect(apps[2].entryPath).toBe('/apps/bi?tab=analysis')
    expect(apps[3].entryPath).toBe('/apps/bi?tab=metric')
    expect(apps.slice(1).every(item => item.subscription === 'SUBSCRIBED')).toBe(true)
  })

  it('数据域入口不重复追加，关键词搜索只保留匹配入口', () => {
    const existing = appendBiEntries([
      { appId: 'fl-bi-dashboard', name: '经营分析驾驶舱', subscription: 'SUBSCRIBED' }
    ])
    expect(existing.filter(item => item.appId === 'fl-bi-dashboard')).toHaveLength(1)

    const searched = appendBiEntries([], '指标')
    expect(searched.map(item => item.appId)).toEqual(['fl-bi-metric'])
  })

  it('协同办公之后并列展开档案管理、知识库与行政服务入口', () => {
    const apps = appendOacEntries([
      { appId: 'fl-oa', name: '丰麟云协同·协同办公', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-oa',
      'fl-oac-archive',
      'fl-oac-knowledge',
      'fl-oac-admin'
    ])
    expect(apps[1].name).toBe('丰麟云协同·档案管理')
    expect(apps[1].entryPath).toBe('/apps/oac?tab=archive')
    expect(apps[2].name).toBe('丰麟云协同·知识库')
    expect(apps[2].entryPath).toBe('/apps/oac?tab=knowledge')
    expect(apps[3].name).toBe('丰麟云协同·行政服务')
    expect(apps[3].entryPath).toBe('/apps/oac?tab=admin')
    expect(apps.slice(1).every(item => item.subscription === 'SUBSCRIBED')).toBe(true)
  })

  it('档案、知识与行政服务入口不重复追加，关键词搜索只保留匹配入口', () => {
    const existing = appendOacEntries([
      { appId: 'fl-oac-archive', name: '丰麟云协同·档案管理', subscription: 'SUBSCRIBED' }
    ])
    expect(existing.filter(item => item.appId === 'fl-oac-archive')).toHaveLength(1)
    expect(existing.filter(item => item.appId === 'fl-oac-knowledge')).toHaveLength(1)
    expect(existing.filter(item => item.appId === 'fl-oac-admin')).toHaveLength(1)

    const searched = appendOacEntries([], '知识')
    expect(searched.map(item => item.appId)).toEqual(['fl-oac-knowledge'])

    const adminSearched = appendOacEntries([], '行政')
    expect(adminSearched.map(item => item.appId)).toEqual(['fl-oac-admin'])
    expect(adminSearched[0].entryPath).toBe('/apps/oac?tab=admin')
  })

  it('制造域并列展开工艺与 BOM / 计划 / 执行 / 质量 / 设备五个入口', () => {
    const apps = appendMomEntries([
      { appId: 'fl-exp', name: '丰麟云财务·费用报销', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-exp',
      'fl-mom-bom',
      'fl-mom-planning',
      'fl-mom-execution',
      'fl-mom-quality',
      'fl-mom-equipment'
    ])
    expect(apps[1].name).toBe('丰麟云制造·工艺与 BOM')
    expect(apps[1].entryPath).toBe('/apps/mom?tab=bom')
    expect(apps[2].name).toBe('丰麟云制造·生产计划与排程')
    expect(apps[2].entryPath).toBe('/apps/mom?tab=planning')
    expect(apps[3].name).toBe('丰麟云制造·车间执行')
    expect(apps[3].entryPath).toBe('/apps/mom?tab=execution')
    expect(apps[4].name).toBe('丰麟云制造·质量管理')
    expect(apps[4].entryPath).toBe('/apps/mom?tab=quality')
    expect(apps[5].name).toBe('丰麟云制造·设备与 TPM')
    expect(apps[5].entryPath).toBe('/apps/mom?tab=equipment')
    expect(apps.slice(1).every(item => item.subscription === 'SUBSCRIBED')).toBe(true)
  })

  it('制造域入口不重复追加，关键词搜索按品牌与名称过滤', () => {
    const existing = appendMomEntries([
      { appId: 'fl-mom-bom', name: '丰麟云制造·工艺与 BOM', subscription: 'SUBSCRIBED' },
      { appId: 'fl-mom-planning', name: '丰麟云制造·生产计划与排程', subscription: 'SUBSCRIBED' },
      { appId: 'fl-mom-execution', name: '丰麟云制造·车间执行', subscription: 'SUBSCRIBED' }
    ])
    expect(existing.filter(item => item.appId === 'fl-mom-bom')).toHaveLength(1)
    expect(existing.filter(item => item.appId === 'fl-mom-planning')).toHaveLength(1)
    expect(existing.filter(item => item.appId === 'fl-mom-execution')).toHaveLength(1)
    expect(existing.filter(item => item.appId === 'fl-mom-quality')).toHaveLength(1)
    expect(existing).toHaveLength(5)

    const searched = appendMomEntries([], '排程')
    expect(searched.map(item => item.appId)).toEqual(['fl-mom-planning'])

    const quality = appendMomEntries([], '质量')
    expect(quality.map(item => item.appId)).toEqual(['fl-mom-quality'])
  })

  it('后端提供 fl-mom 占位时接管为可启动的制造域入口', () => {
    const app = normalizeAppManifest({
      appId: 'fl-mom',
      name: '丰麟云制造',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED'
    })
    expect(app.entryPath).toBe('/apps/mom?tab=bom')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')
  })

  it('智能域占位接管为可启动的经营预测入口', () => {
    const app = normalizeAppManifest({
      appId: 'fl-ai',
      name: '丰麟云智能',
      brand: '丰麟云智能',
      domain: 'AIA',
      description: '经营预测、风险预警与智能问答',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(app.name).toBe('丰麟云智能·经营预测')
    expect(app.entryPath).toBe('/apps/ai?tab=forecast')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')
  })

  it('经营预测之后展开风险预警、智能审单与智能问答入口', () => {
    const apps = expandAppEntries([
      { appId: 'fl-ai', name: '丰麟云智能·经营预测', subscription: 'SUBSCRIBED' },
      { appId: 'fl-asset', name: '丰麟云资产·固定资产', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-ai',
      'fl-ai-risk',
      'fl-ai-audit',
      'fl-ai-assistant',
      'fl-asset',
      'fl-asset-facility'
    ])
    expect(apps[1].name).toBe('丰麟云智能·风险预警')
    expect(apps[1].entryPath).toBe('/apps/ai?tab=risk')
    expect(apps[2].name).toBe('丰麟云智能·智能审单')
    expect(apps[2].entryPath).toBe('/apps/ai?tab=audit')
    expect(apps[3].name).toBe('丰麟云智能·智能问答')
    expect(apps[3].entryPath).toBe('/apps/ai?tab=assistant')
  })

  it('智能域子入口不重复展开，未订阅时不展开', () => {
    const expanded = expandAppEntries([
      { appId: 'fl-ai', name: '丰麟云智能·经营预测', subscription: 'SUBSCRIBED' },
      { appId: 'fl-ai-risk', name: '丰麟云智能·风险预警', subscription: 'SUBSCRIBED' }
    ])
    expect(expanded.filter(item => item.appId === 'fl-ai-risk')).toHaveLength(1)
    expect(expanded.filter(item => item.appId === 'fl-ai-audit')).toHaveLength(1)
    expect(expanded.filter(item => item.appId === 'fl-ai-assistant')).toHaveLength(1)

    const closed = expandAppEntries([
      { appId: 'fl-ai', name: '丰麟云智能', subscription: 'NOT_SUBSCRIBED' }
    ])
    expect(closed.map(item => item.appId)).toEqual(['fl-ai'])
  })

  it('智能域清单未提供时并列补齐四个入口，支持关键词过滤', () => {
    const apps = appendAiEntries([
      { appId: 'fl-exp', name: '丰麟云财务·费用报销', subscription: 'SUBSCRIBED' }
    ])
    expect(apps.map(item => item.appId)).toEqual([
      'fl-exp',
      'fl-ai',
      'fl-ai-risk',
      'fl-ai-audit',
      'fl-ai-assistant'
    ])
    expect(apps[1].entryPath).toBe('/apps/ai?tab=forecast')
    expect(apps[2].entryPath).toBe('/apps/ai?tab=risk')
    expect(apps[3].entryPath).toBe('/apps/ai?tab=audit')
    expect(apps[4].entryPath).toBe('/apps/ai?tab=assistant')
    expect(apps.slice(1).every(item => item.subscription === 'SUBSCRIBED' && item.availability === 'READY')).toBe(true)

    const searched = appendAiEntries([], '问答')
    expect(searched.map(item => item.appId)).toEqual(['fl-ai-assistant'])
  })

  it('智能域入口不重复追加已存在的清单项', () => {
    const existing = appendAiEntries([
      { appId: 'fl-ai', name: '丰麟云智能·经营预测', subscription: 'SUBSCRIBED' },
      { appId: 'fl-ai-audit', name: '丰麟云智能·智能审单', subscription: 'SUBSCRIBED' }
    ])
    expect(existing.filter(item => item.appId === 'fl-ai')).toHaveLength(1)
    expect(existing.filter(item => item.appId === 'fl-ai-audit')).toHaveLength(1)
    expect(existing.filter(item => item.appId === 'fl-ai-risk')).toHaveLength(1)
    expect(existing.filter(item => item.appId === 'fl-ai-assistant')).toHaveLength(1)
  })

  it('教育套件入口接管为可启动的教育微应用并按招生/学籍/教务页签深链', () => {
    const app = normalizeAppManifest({
      appId: 'fl-edu',
      name: '丰麟云教育',
      brand: '丰麟云教育',
      domain: 'EDU',
      description: '招生、学籍、教务与收费',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(app.name).toBe('丰麟云教育·招生学籍教务收费')
    expect(app.entryPath).toBe('/apps/edu?tab=admission')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')

    const admission = normalizeAppManifest({
      appId: 'fl-edu-admission', name: '招生与录取', availability: 'PLANNED', entryPath: null
    })
    const student = normalizeAppManifest({
      appId: 'fl-edu-student', name: '学籍与异动', availability: 'PLANNED', entryPath: null
    })
    const academic = normalizeAppManifest({
      appId: 'fl-edu-academic', name: '教务排课与考务', availability: 'PLANNED', entryPath: null
    })
    expect(admission.entryPath).toBe('/apps/edu?tab=admission')
    expect(student.entryPath).toBe('/apps/edu?tab=student')
    expect(academic.entryPath).toBe('/apps/edu?tab=academic')
    expect([admission, student, academic].every(item => item.availability === 'READY')).toBe(true)
  })

  it('物流运输套件入口接管为可启动的 TMS 微应用并按订单/调度/轨迹/计费页签深链', () => {
    const app = normalizeAppManifest({
      appId: 'fl-tms',
      name: '丰麟云物流',
      brand: '丰麟云物流',
      domain: 'TMS',
      description: '运输订单、调度派车、轨迹与运费',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(app.name).toBe('丰麟云物流·运输控制塔')
    expect(app.entryPath).toBe('/apps/tms?tab=order')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')

    const dispatch = normalizeAppManifest({
      appId: 'fl-scm-tms-dispatch', name: '调度与派车', availability: 'PLANNED', entryPath: null
    })
    const tracking = normalizeAppManifest({
      appId: 'fl-scm-tms-tracking', name: 'GPS 轨迹与温控', availability: 'PLANNED', entryPath: null
    })
    const freight = normalizeAppManifest({
      appId: 'fl-scm-freight', name: '运费计费与对账', availability: 'PLANNED', entryPath: null
    })
    expect(dispatch.entryPath).toBe('/apps/tms?tab=dispatch')
    expect(tracking.entryPath).toBe('/apps/tms?tab=tracking')
    expect(freight.entryPath).toBe('/apps/tms?tab=freight')
    expect([dispatch, tracking, freight].every(item => item.availability === 'READY')).toBe(true)
  })

  it('医疗健康套件入口接管为可启动的门诊工作站并按建档/挂号/接诊/病历/收费/医保页签深链', () => {
    const app = normalizeAppManifest({
      appId: 'fl-cln',
      name: '丰麟云临床',
      brand: '丰麟云临床',
      domain: 'CLN',
      description: '门诊闭环',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(app.name).toBe('丰麟云临床·门诊工作站')
    expect(app.entryPath).toBe('/apps/cln?tab=patient')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')

    const registration = normalizeAppManifest({
      appId: 'fl-cln-registration', name: '号源与挂号', availability: 'PLANNED', entryPath: null
    })
    const visit = normalizeAppManifest({
      appId: 'fl-cln-visit', name: '签到分诊与接诊', availability: 'PLANNED', entryPath: null
    })
    const emr = normalizeAppManifest({
      appId: 'fl-cln-emr', name: '医嘱与门诊病历', availability: 'PLANNED', entryPath: null
    })
    const charge = normalizeAppManifest({
      appId: 'fl-fin-medical', name: '医疗收费', availability: 'PLANNED', entryPath: null
    })
    const insurance = normalizeAppManifest({
      appId: 'fl-fin-insurance', name: '医保结算', availability: 'PLANNED', entryPath: null
    })
    expect(registration.entryPath).toBe('/apps/cln?tab=registration')
    expect(visit.entryPath).toBe('/apps/cln?tab=visit')
    expect(emr.entryPath).toBe('/apps/cln?tab=emr')
    expect(charge.entryPath).toBe('/apps/cln?tab=charge')
    expect(insurance.entryPath).toBe('/apps/cln?tab=insurance')
    expect([registration, visit, emr, charge, insurance]
      .every(item => item.availability === 'READY')).toBe(true)
  })

  it('零售 POS 套件入口接管为可启动的门店收银微应用并深链收银台页签', () => {
    const app = normalizeAppManifest({
      appId: 'fl-pos',
      name: '丰麟云零售',
      brand: '丰麟云零售',
      domain: 'CRM',
      description: '门店收银与全渠道履约',
      subscription: 'NOT_SUBSCRIBED',
      availability: 'PLANNED',
      entryPath: null
    })
    expect(app.name).toBe('丰麟云零售·门店收银')
    expect(app.entryPath).toBe('/apps/pos?tab=pos')
    expect(app.subscription).toBe('SUBSCRIBED')
    expect(app.availability).toBe('READY')

    const posUnit = normalizeAppManifest({
      appId: 'fl-crm-pos', name: 'POS 收银与门店日结', availability: 'PLANNED', entryPath: null
    })
    const omniUnit = normalizeAppManifest({
      appId: 'fl-crm-omni', name: '全渠道订单中心', availability: 'PLANNED', entryPath: null
    })
    const promoUnit = normalizeAppManifest({
      appId: 'fl-crm-promo', name: '促销与价格引擎', availability: 'PLANNED', entryPath: null
    })
    expect(posUnit.entryPath).toBe('/apps/pos?tab=pos')
    expect(omniUnit.entryPath).toBe('/apps/pos?tab=omni')
    expect(promoUnit.entryPath).toBe('/apps/pos?tab=promo')
    expect([posUnit, omniUnit, promoUnit].every(item => item.availability === 'READY')).toBe(true)
  })
})
