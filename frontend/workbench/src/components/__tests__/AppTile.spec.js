import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import AppTile from '../AppTile.vue'

const readyApp = {
  appId: 'fl-exp',
  name: '丰麟云财务·费用报销',
  brand: '丰麟云财务',
  domain: 'EXP',
  description: '报销申请、借款、预算占用与审批',
  subscription: 'SUBSCRIBED',
  availability: 'READY',
  entryPath: '/apps/expense',
  lastUsedAt: '2026-12-17T00:40:00Z'
}

describe('AppTile 应用卡片', () => {
  it('已订阅且可用的应用展示打开入口并触发启动', async () => {
    const onLaunch = vi.fn()
    render(AppTile, { props: { app: readyApp, onLaunch } })

    expect(screen.getByText('丰麟云财务·费用报销')).toBeInTheDocument()
    expect(screen.getByText('已订阅')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: '打开应用' }))
    expect(onLaunch).toHaveBeenCalledWith(readyApp)
  })

  it('已订阅但未上线的应用不可启动', () => {
    render(AppTile, {
      props: {
        app: { ...readyApp, appId: 'fl-hcm', availability: 'PLANNED', entryPath: null, lastUsedAt: null }
      }
    })

    const button = screen.getByRole('button', { name: '即将上线' })
    expect(button).toBeDisabled()
    expect(screen.queryByRole('button', { name: '打开应用' })).not.toBeInTheDocument()
  })

  it('未开通应用展示订阅 CTA 并回传订阅动作', async () => {
    const onSubscribe = vi.fn()
    render(AppTile, {
      props: {
        app: {
          ...readyApp,
          appId: 'fl-asset',
          name: '丰麟云资产',
          brand: '丰麟云资产',
          domain: 'AST',
          subscription: 'NOT_SUBSCRIBED',
          availability: 'PLANNED',
          entryPath: null,
          lastUsedAt: null
        },
        onSubscribe
      }
    })

    expect(screen.getByText('未开通')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '订阅开通' }))
    expect(onSubscribe).toHaveBeenCalledTimes(1)
    expect(onSubscribe.mock.calls[0][0].appId).toBe('fl-asset')
  })
})
