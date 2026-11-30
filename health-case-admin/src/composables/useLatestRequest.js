import { onBeforeUnmount, ref } from 'vue'
import { errorMessage } from '@/utils/request'

export function useLatestRequest() {
  const loading = ref(false)
  const error = ref('')
  let controller

  function cancel() {
    controller?.abort()
  }

  async function run(fetch, apply, onFailure) {
    cancel()
    const current = new AbortController()
    controller = current
    loading.value = true
    error.value = ''
    try {
      const result = await fetch(current.signal)
      if (current.signal.aborted) return false
      apply(result)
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
