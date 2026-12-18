import { ref, toValue } from 'vue'
import request from '@/utils/request'
import { useLatestRequest } from '@/composables/useLatestRequest'

/** 按当前位置加载素材，可复用在素材管理和页面素材选择中。 */
export function useUiAssetList(slot, endpoint = '/api/ui/manage') {
  const items = ref([])
  const { loading, error, run } = useLatestRequest()

  /** 读取最新素材位置并请求列表，成功时更新素材数据。 */
  function load() {
    return run(signal => request.get(endpoint, { params: { slot: toValue(slot) }, signal }), ({ data }) => {
      if (!Array.isArray(data.data)) throw new Error('图片配置数据格式异常')
      items.value = data.data
    })
  }

  return { items, loading, error, load }
}
