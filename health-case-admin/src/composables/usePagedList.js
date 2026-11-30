import { ref } from 'vue'
import { useLatestRequest } from './useLatestRequest'

export function usePagedList(fetchPage, { clearOnError = true, invalidMessage = '列表数据格式不正确' } = {}) {
  const page = ref(1)
  const total = ref(0)
  const rows = ref([])
  const { loading, error, run, cancel } = useLatestRequest()

  function clear() {
    rows.value = []
    total.value = 0
  }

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
