import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import SpcView from './SpcView.vue'
import { createApi } from '../../api'
import { createMockTransport } from '../../mock/transport'
import { createSeed } from '../../mock/data'

function setup() {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = {
    value: createApi({ mock: true, transport, userName: '孙倩' })
  }
  render(SpcView, {
    global: {
      provide: {
        mom: { client, showToast: () => {}, permissionSet: new Set(), userName: '孙倩' }
      }
    }
  })
}

describe('SPC 控制图视图', () => {
  it('渲染控制图、规格线与越限点，并可切换质量特性', async () => {
    setup()

    await waitFor(() => {
      expect(screen.getByText('总装螺钉扭矩（N·m）')).toBeInTheDocument()
    })
    expect(screen.getByText('Cpk')).toBeInTheDocument()
    expect(screen.getAllByText('UCL').length).toBeGreaterThan(0)
    expect(screen.getByText(/越限点 1 个/)).toBeInTheDocument()
    expect(document.querySelectorAll('.mom-spc-point.is-out')).toHaveLength(1)

    await fireEvent.click(screen.getByRole('button', { name: /计量误差/ }))
    await waitFor(() => {
      expect(screen.getByText('计量误差（%）')).toBeInTheDocument()
    })
    expect(screen.getAllByText(/越限点 0 个/).length).toBeGreaterThan(0)
  })
})
