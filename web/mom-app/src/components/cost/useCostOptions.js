// 成本核算页签共用的主数据选项：工厂、物料与工单均由接口返回，页面不写死编码
import { inject, reactive } from 'vue'

export function useCostOptions() {
  const { client, showToast } = inject('mom')
  const options = reactive({ plants: [], materials: [], orders: [], loading: false, error: '' })

  async function loadOptions() {
    options.loading = true
    options.error = ''
    try {
      const data = await client.value.costOptions()
      options.plants = data.plants || []
      options.materials = data.materials || []
      options.orders = data.orders || []
    } catch (error) {
      options.error = error.message || '主数据加载失败'
      options.plants = []
      options.materials = []
      options.orders = []
    } finally {
      options.loading = false
    }
  }

  return { client, showToast, options, loadOptions }
}
