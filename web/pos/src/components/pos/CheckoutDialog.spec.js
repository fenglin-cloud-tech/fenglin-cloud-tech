import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import CheckoutDialog from './CheckoutDialog.vue'

function buttonByText(wrapper, text) {
  return wrapper.findAll('button').find(button => button.text().includes(text))
}

describe('CheckoutDialog · 聚合支付拆分校验', () => {
  it('默认按应收全额生成一笔微信支付并提交', async () => {
    const wrapper = mount(CheckoutDialog, { props: { total: 100 } })
    const submit = wrapper.get('[data-test="checkout-submit"]')
    expect(submit.attributes('disabled')).toBeUndefined()

    await submit.trigger('click')
    const payments = wrapper.emitted('submit')[0][0]
    expect(payments).toEqual([{ method: 'WECHAT', amount: 100, transactionNo: undefined }])
  })

  it('支付合计与应收不一致时禁用提交', async () => {
    const wrapper = mount(CheckoutDialog, { props: { total: 100 } })
    await wrapper.get('[data-test="pay-amount"]').setValue(50)
    const submit = wrapper.get('[data-test="checkout-submit"]')
    expect(submit.attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('待分配')
  })

  it('组合支付补齐差额后可提交，并保留渠道流水', async () => {
    const wrapper = mount(CheckoutDialog, { props: { total: 100 } })
    await wrapper.get('[data-test="pay-amount"]').setValue(60)

    await buttonByText(wrapper, '组合支付').trigger('click')
    const amountInputs = wrapper.findAll('[data-test="pay-amount"]')
    expect(amountInputs).toHaveLength(2)
    await amountInputs[1].setValue(40)

    const methodSelects = wrapper.findAll('[data-test="pay-method"]')
    await methodSelects[1].setValue('ALIPAY')

    const transactionInputs = wrapper.findAll('input[type="text"]')
    await transactionInputs[1].setValue('ALI-TEST-1')

    const submit = wrapper.get('[data-test="checkout-submit"]')
    expect(submit.attributes('disabled')).toBeUndefined()

    await submit.trigger('click')
    const payments = wrapper.emitted('submit')[0][0]
    expect(payments).toEqual([
      { method: 'WECHAT', amount: 60, transactionNo: undefined },
      { method: 'ALIPAY', amount: 40, transactionNo: 'ALI-TEST-1' }
    ])
  })

  it('快捷支付按钮可切换支付方式', async () => {
    const wrapper = mount(CheckoutDialog, { props: { total: 88.8 } })
    await buttonByText(wrapper, '现金').trigger('click')
    await wrapper.get('[data-test="checkout-submit"]').trigger('click')
    const payments = wrapper.emitted('submit')[0][0]
    expect(payments[0]).toMatchObject({ method: 'CASH', amount: 88.8 })
  })

  it('提交中禁用确认收款按钮', () => {
    const wrapper = mount(CheckoutDialog, { props: { total: 50, submitting: true } })
    expect(wrapper.get('[data-test="checkout-submit"]').attributes('disabled')).toBeDefined()
  })
})
