<template>
  <section class="reconciliation">
    <h2>赔付账单核对</h2>
    <el-card shadow="never">
      <el-form label-position="top" :disabled="comparing || exporting" @submit.prevent="reconcile">
        <SettlementFilters v-model="scope" />
        <div class="actions scope-actions">
          <el-button type="primary" native-type="button" :loading="loadingCases" :disabled="!dateReady" @click="queryCases">
            查询案件
          </el-button>
          <el-button v-if="canAccess('CASE_SETTLEMENT_EXPORT')" :loading="exporting" :disabled="!dateReady" @click="download">
            导出当前筛选账单
          </el-button>
        </div>
        <el-form-item label="合作方账单 Excel" required>
          <input type="file" accept=".xls,.xlsx" aria-label="合作方账单 Excel" :disabled="comparing || exporting" @change="selectFile" />
          <p class="file-help">请选择 5 MB 以内的 Excel。明细表首行应包含「案件编号」和「赔付金额（元）」。</p>
        </el-form-item>
        <el-alert v-if="fileError || compareError || exportError" :title="fileError || compareError || exportError"
          type="error" :closable="false" show-icon />
        <div class="actions">
          <el-button type="primary" native-type="submit" :loading="comparing" :disabled="!dateReady || !file">
            开始核对
          </el-button>
        </div>
      </el-form>
    </el-card>

    <el-card v-if="queriedScope" shadow="never">
      <template #header><strong>已赔付案件</strong></template>
      <el-alert v-if="casesError" :title="casesError" class="cases-error" type="error" :closable="false" show-icon />
      <el-table v-loading="loadingCases" :data="cases" row-key="caseId" stripe
        :empty-text="casesError ? '案件列表加载失败' : '所选范围内暂无已赔付案件'">
        <el-table-column prop="caseId" label="案件编号" min-width="110" />
        <el-table-column prop="policyNo" label="保单号" min-width="150" show-overflow-tooltip />
        <el-table-column prop="insurerName" label="保险公司" min-width="150" show-overflow-tooltip />
        <el-table-column prop="projectName" label="项目" min-width="130" show-overflow-tooltip />
        <el-table-column label="赔付确认时间" min-width="160">
          <template #default="{ row }">{{ formatDateTime(row.paymentConfirmedAt) }}</template>
        </el-table-column>
        <el-table-column label="赔付金额" min-width="120" align="right">
          <template #default="{ row }">{{ money(row.payoutAmount) }}</template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="casesTotal" v-model:current-page="casesPage" class="result-gap"
        :page-size="casesSize" :total="casesTotal" layout="total, prev, pager, next"
        @current-change="queriedScope && loadCases()" />
    </el-card>

    <el-card v-if="result" shadow="never">
      <template #header><strong>核对结果</strong></template>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="系统账单">{{ result.systemCount }} 笔 · {{ money(result.systemTotal) }}</el-descriptions-item>
        <el-descriptions-item label="合作方账单">{{ result.partnerCount }} 笔 · {{ money(result.partnerTotal) }}</el-descriptions-item>
        <el-descriptions-item label="一致">{{ result.matchedCount }} 笔</el-descriptions-item>
        <el-descriptions-item label="差异">{{ result.differences.length }} 笔</el-descriptions-item>
      </el-descriptions>
      <el-alert v-if="!result.differences.length" class="result-gap"
        :title="result.systemCount ? '所选范围内的两份账单一致' : '所选范围内双方均无账单明细'"
        :type="result.systemCount ? 'success' : 'info'" :closable="false" show-icon />
      <template v-else>
        <el-select v-model="type" class="result-gap" aria-label="差异类别" placeholder="全部差异" clearable>
          <el-option v-for="(label, key) in differenceLabels" :key="key" :label="label" :value="key" />
        </el-select>
        <el-table :data="visibleDifferences" row-key="caseId" stripe>
          <el-table-column prop="caseId" label="案件编号" min-width="160" />
          <el-table-column label="差异类型" min-width="130">
            <template #default="{ row }">{{ differenceLabels[row.type] }}</template>
          </el-table-column>
          <el-table-column label="系统金额（元）" min-width="140" align="right">
            <template #default="{ row }">{{ money(row.systemAmount) }}</template>
          </el-table-column>
          <el-table-column label="合作方金额（元）" min-width="140" align="right">
            <template #default="{ row }">{{ money(row.partnerAmount) }}</template>
          </el-table-column>
        </el-table>
        <el-pagination v-if="differences.length > pageSize" v-model:current-page="page" class="result-gap"
          :page-size="pageSize" :total="differences.length" layout="total, prev, pager, next" />
      </template>
    </el-card>
  </section>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { usePagedList } from '@/composables/usePagedList'
import { formatDateTime, formatPayout } from '@/utils/format'
import { canAccess } from '@/utils/permissions'
import request from '@/utils/request'
import SettlementFilters from './components/SettlementFilters.vue'
import { defaultSettlementScope, downloadSettlement, settlementEndpoint, settlementParams } from './settlement'

const scope = ref(defaultSettlementScope())
const file = ref(null)
const fileError = ref('')
const result = ref(null)
const page = ref(1)
const pageSize = 25
const type = ref('')
const differenceLabels = { ONLY_SYSTEM: '仅系统有记录', ONLY_PARTNER: '仅合作方有记录', AMOUNT_MISMATCH: '金额不一致' }
const dateReady = computed(() => scope.value.dates?.length === 2)
const currentParams = computed(() => dateReady.value ? settlementParams(scope.value) : null)
const queriedScope = ref(null)
const casesSize = 20
const { page: casesPage, total: casesTotal, rows: cases, loading: loadingCases, error: casesError,
  load: loadCases, cancel: cancelCases, clear: clearCases } = usePagedList(
  (currentPage, signal) => request.get(settlementEndpoint + '/cases', {
    params: { ...queriedScope.value, page: currentPage, size: casesSize }, signal
  }))
const differences = computed(() => (result.value?.differences || []).filter(row => !type.value || row.type === type.value))
const visibleDifferences = computed(() => differences.value.slice((page.value - 1) * pageSize, page.value * pageSize))
const { loading: comparing, error: compareError, run: runCompare } = useLatestRequest()
const { loading: exporting, error: exportError, run: runExport } = useLatestRequest()

function money(value) { return value == null ? '—' : formatPayout(value) }

function queryCases() {
  const params = currentParams.value
  if (!params) return
  queriedScope.value = params
  casesPage.value = 1
  clearCases()
  return loadCases()
}

function selectFile(event) {
  const selected = event.target.files?.[0]
  result.value = null
  compareError.value = ''
  fileError.value = ''
  file.value = null
  if (!selected) return
  if (!/\.(xls|xlsx)$/i.test(selected.name) || !selected.size || selected.size > 5 * 1024 * 1024) {
    fileError.value = '请选择不超过 5 MB 的有效 Excel 文件'
    event.target.value = ''
    return
  }
  file.value = selected
}

function reconcile() {
  const params = currentParams.value
  if (!params || !file.value || comparing.value || exporting.value) return
  const data = new FormData()
  data.append('file', file.value)
  result.value = null
  type.value = ''
  page.value = 1
  return runCompare(signal => request.post(settlementEndpoint + '/reconcile', data,
    { params, signal, timeout: 60000 }), response => {
    if (response.data?.code !== 200 || !Array.isArray(response.data.data?.differences)) {
      throw new Error(response.data?.message || '无法读取核对结果')
    }
    result.value = response.data.data
  })
}

function download() {
  const params = currentParams.value
  if (!params || exporting.value || comparing.value) return
  return runExport(signal => downloadSettlement(params, signal))
}

watch(currentParams, params => {
  result.value = null
  compareError.value = ''
  exportError.value = ''
  const previous = queriedScope.value
  if (previous && params?.from === previous.from && params?.to === previous.to) {
    queryCases()
  } else {
    cancelCases()
    queriedScope.value = null
    clearCases()
  }
})
watch(type, () => { page.value = 1 })
</script>

<style scoped>
.reconciliation :deep(.el-card + .el-card) { margin-top: 16px; }
.actions { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 16px; }
.actions .el-button + .el-button { margin-left: 0; }
.scope-actions { margin: 0 0 20px; }
.cases-error { margin-bottom: 12px; }
.file-help { margin: 5px 0 0; width: 100%; line-height: 1.5; color: var(--el-text-color-secondary); }
.result-gap { margin: 16px 0 8px; }
.el-select.result-gap { width: 180px; }
</style>
