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

export const batches = settlementEndpoint + '/batches'
export const states = {
  DRAFT: '待核对', DISPUTED: '差异待处理', READY: '待确认', CONFIRMED: '已确认', ARCHIVED: '已归档', VOID: '已作废'
}
export function stateType(status) {
  if (status === 'DISPUTED') return 'warning'
  if (status === 'ARCHIVED' || status === 'CONFIRMED') return 'success'
  return status === 'VOID' ? 'info' : 'primary'
}
