import { afterEach, describe, expect, it } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import App from './App.vue'
import { POS_PERMISSIONS } from './constants'

async function tick(ms = 260) {
  await new Promise(resolve => setTimeout(resolve, ms))
  await flushPromises()
}

function navModule(wrapper, label) {
  return wrapper.findAll('.pos-nav-module').find(item => item.text().includes(label))
}

function navItem(wrapper, label) {
  return wrapper.findAll('.pos-nav-item').find(item => item.text().includes(label))
}

describe('App · 演示数据烟囱', () => {
  let wrapper

  afterEach(() => {
    wrapper?.unmount()
    wrapper = null
  })

  it('加载门店与商品，并可在收银、促销、全渠道、库存模块间切换', async () => {
    wrapper = mount(App, {
      props: {
        permissions: Object.values(POS_PERMISSIONS),
        mock: true,
        userName: '测试店长',
        tenantName: '测试租户'
      },
      attachTo: document.body
    })

    await tick(500)
    expect(wrapper.text()).toContain('丰麟云枢 · 零售 POS')
    expect(wrapper.text()).toContain('扫码开单')
    expect(wrapper.text()).toContain('手冲咖啡豆 250g · 耶加雪菲')
    expect(wrapper.text()).toContain('当前班次')

    await navModule(wrapper, '促销与分摊').trigger('click')
    await tick(400)
    expect(wrapper.text()).toContain('静安店满 100 减 15')
    expect(wrapper.text()).toContain('促销规则')

    await navItem(wrapper, '价格试算').trigger('click')
    await tick(500)
    expect(wrapper.text()).toContain('价格试算与优惠分摊')

    await navModule(wrapper, '全渠道履约').trigger('click')
    await tick(400)
    expect(wrapper.text()).toContain('MP-20261220-0091')
    expect(wrapper.text()).toContain('待路由')

    await navItem(wrapper, '渠道管理').trigger('click')
    await tick(300)
    expect(wrapper.text()).toContain('天猫旗舰店')
    expect(wrapper.text()).toContain('美团闪购')

    await navModule(wrapper, '门店库存').trigger('click')
    await tick(400)
    expect(wrapper.text()).toContain('在库 SKU')
    expect(wrapper.text()).toContain('SKU-1001')

    await navItem(wrapper, '渠道对账').trigger('click')
    await tick(400)
    expect(wrapper.text()).toContain('渠道库存对账')
    expect(wrapper.text()).toContain('待确认')
  })

  it('套件深链 tab=pos 归一化为收银台模块', async () => {
    wrapper = mount(App, {
      props: {
        permissions: Object.values(POS_PERMISSIONS),
        mock: true,
        initialTab: 'pos'
      },
      attachTo: document.body
    })
    await tick(400)
    const cashier = navModule(wrapper, '收银台')
    expect(cashier.classes()).toContain('active')
    expect(wrapper.text()).toContain('扫码开单')
  })

  it('只读视角隐藏开班并禁用收款', async () => {
    wrapper = mount(App, {
      props: {
        permissions: [
          POS_PERMISSIONS.RETAIL_READ,
          POS_PERMISSIONS.POS_READ,
          POS_PERMISSIONS.PROMO_READ,
          POS_PERMISSIONS.OMNI_READ,
          POS_PERMISSIONS.INVENTORY_READ
        ],
        mock: true,
        userName: '只读用户'
      },
      attachTo: document.body
    })
    await tick(400)
    expect(wrapper.text()).toContain('收银工作台')
    const buttons = wrapper.findAll('button')
    expect(buttons.some(item => item.text().includes('开班'))).toBe(false)
    const payButton = buttons.find(item => item.text().includes('收款'))
    expect(payButton).toBeTruthy()
    expect(payButton.attributes('disabled')).toBeDefined()
  })

  it('无零售权限时展示拒绝访问提示', async () => {
    wrapper = mount(App, {
      props: { permissions: ['scm:product:read'], mock: false },
      attachTo: document.body
    })
    await tick(120)
    expect(wrapper.text()).toContain('无零售 POS 访问权限')
    expect(wrapper.findAll('.pos-nav-module')).toHaveLength(0)
  })
})
