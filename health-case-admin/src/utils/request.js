import axios from 'axios'
import { createApiClient } from '@shared/http/api-client.mjs'

const { request, onUnauthorized } = createApiClient(axios, 20000)
export { onUnauthorized }

/** 请求使用统一响应格式的列表接口，并校验数据字段是数组。 */
export async function getList(url, config) {
  const { data } = await request.get(url, config)
  if (data?.code !== 200 || !Array.isArray(data.data)) {
    throw new Error(data?.message || '数据暂时无法加载，请稍后重试')
  }
  return data.data
}

/** 优先显示后端业务提示，并为超时及网络中断提供可读信息。 */
export function errorMessage(error) {
  return error.response?.data?.message || (error.code === 'ECONNABORTED'
    ? '请求超时，请检查网络后重试' : error.message === 'Network Error'
      ? '无法连接服务，请稍后重试' : error.message || '加载失败，请稍后重试')
}

/**
 * 下载 Excel 响应。使用响应头文件名或备用名称，并从 JSON 错误响应中恢复业务提示。
 * @param {string} endpoint 导出接口路径。
 * @param {object} params 业务筛选条件。
 * @param {string} fallbackFilename 响应未提供可用文件名时的备用名称。
 * @param {AbortSignal} [signal] 页面离开或导出取消时使用的信号。
 */
export async function downloadSpreadsheet(endpoint, params, fallbackFilename, signal) {
  try {
    const { data, headers } = await request.get(endpoint, { params, responseType: 'blob', signal, timeout: 60000 })
    if (signal?.aborted) return
    if (!data.type.includes('spreadsheetml.sheet')) throw new Error('导出响应不是 Excel 文件')
    const url = URL.createObjectURL(data)
    const link = document.createElement('a')
    link.href = url
    link.download = /filename="?([\w-]+\.xlsx)"?/i.exec(headers['content-disposition'] || '')?.[1] || fallbackFilename
    document.body.appendChild(link)
    link.click()
    link.remove()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  } catch (failure) {
    const body = failure.response?.data
    if (body instanceof Blob && body.type.includes('json') && !signal?.aborted) {
      const result = await body.text().then(JSON.parse).catch(() => null)
      if (result?.message) throw new Error(result.message)
    }
    throw failure
  }
}

export default request
