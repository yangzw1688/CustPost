import { onBeforeUnmount, ref } from 'vue'
import request from '@/utils/request'

/** 为用户端列表维护查询结果、加载和失败提示，并在离开页面时取消请求。 */
export function useRemoteList(endpoint, invalidMessage, fallbackMessage) {
  const items = ref([])
  const loading = ref(false)
  const error = ref('')
  let controller

  /** 重新加载数组数据，过期请求不会覆盖已显示的内容或提示。 */
  async function load() {
    controller?.abort()
    const current = new AbortController()
    controller = current
    loading.value = true
    error.value = ''

    try {
      const { data } = await request.get(endpoint, { signal: current.signal })
      if (current.signal.aborted) return false
      if (!Array.isArray(data?.data)) throw new Error(invalidMessage)
      items.value = data.data
      return true
    } catch (failure) {
      if (!current.signal.aborted && failure?.code !== 'ERR_CANCELED') {
        error.value = failure?.message || fallbackMessage
      }
      return false
    } finally {
      if (controller === current) loading.value = false
    }
  }

  onBeforeUnmount(() => controller?.abort())
  return { items, loading, error, load }
}
