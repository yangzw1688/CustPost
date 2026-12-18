import { dateKey } from '@/utils/format'
import { downloadSpreadsheet } from '@/utils/request'

export const settlementEndpoint = '/api/service-record/settlement'

export function defaultSettlementScope() {
  const now = new Date()
  return {
    dates: [
      dateKey(new Date(now.getFullYear(), now.getMonth() - 1, 1)),
      dateKey(new Date(now.getFullYear(), now.getMonth(), 0))
    ],
    insurerId: undefined,
    projectId: undefined
  }
}

export function settlementParams({ dates, insurerId, projectId }) {
  const [from, to] = dates
  return { from, to, insurerId: insurerId || undefined, projectId: projectId || undefined }
}

export function downloadSettlement(params, signal) {
  const filename = 'settlement-' + params.from + '_' + params.to + '.xlsx'
  return downloadSpreadsheet(settlementEndpoint + '/export', params, filename, signal)
}
