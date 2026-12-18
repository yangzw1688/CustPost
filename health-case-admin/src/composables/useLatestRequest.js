import { onBeforeUnmount, ref } from 'vue'
import { errorMessage } from '@/utils/request'

/** 管理可替换的请求，统一取消旧请求、维护状态并阻止过期结果覆盖页面。 */
export function useLatestRequest() {
  const loading = ref(false)
  const error = ref('')
  let controller

  /** 取消当前请求。组件卸载时也会使用同一个取消入口。 */
  function cancel() {
    controller?.abort()
  }

  /** 执行新的请求，按需处理最新的成功结果或清理失败状态。 */
  async function run(fetch, apply, onFailure) {
    cancel()
    const current = new AbortController()
    controller = current
    loading.value = true
    error.value = ''
    try {
      const result = await fetch(current.signal)
      if (current.signal.aborted) return false
      apply?.(result)
      return true
    } catch (failure) {
      if (!current.signal.aborted) {
        error.value = errorMessage(failure)
        onFailure?.()
      }
      return false
    } finally {
      if (controller === current) loading.value = false
    }
  }

  onBeforeUnmount(cancel)
  return { loading, error, run, cancel }
}
