import { ref } from 'vue'
import { useLatestRequest } from './useLatestRequest'

/** 将后端分页结果映射为列表状态，可配置查询失败时是否清除已有数据。 */
export function usePagedList(fetchPage, { clearOnError = true, invalidMessage = '列表数据格式不正确' } = {}) {
  const page = ref(1)
  const total = ref(0)
  const rows = ref([])
  const { loading, error, run, cancel } = useLatestRequest()

  /** 清空当前页数据与总数，保留筛选和请求页码。 */
  function clear() {
    rows.value = []
    total.value = 0
  }

  /** 请求当前页，并以服务端校正后的页码更新分页控件。 */
  function load() {
    return run(signal => fetchPage(page.value, signal), ({ data }) => {
      const result = data.data
      if (!Array.isArray(result?.rows) || !Number.isFinite(result.total)) throw new Error(invalidMessage)
      rows.value = result.rows
      total.value = result.total
      page.value = result.page
    }, clearOnError ? clear : undefined)
  }

  return { page, total, rows, loading, error, load, cancel, clear }
}
