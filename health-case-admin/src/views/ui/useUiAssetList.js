import { ref, toValue } from 'vue'
import request from '@/utils/request'
import { useLatestRequest } from '@/composables/useLatestRequest'

export function useUiAssetList(slot, endpoint = '/api/ui/manage') {
  const items = ref([])
  const { loading, error, run } = useLatestRequest()

  function load() {
    return run(signal => request.get(endpoint, { params: { slot: toValue(slot) }, signal }), ({ data }) => {
      if (!Array.isArray(data.data)) throw new Error('图片配置数据格式异常')
      items.value = data.data
    })
  }

  return { items, loading, error, load }
}
