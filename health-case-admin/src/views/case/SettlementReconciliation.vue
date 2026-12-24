<template>
  <section class="management-page">
    <header class="management-heading">
      <div><h1>赔付账单核对</h1><p>按线下赔付确认日期查询。每个批次仅包含一家保险公司的案件，最多 10,000 笔。</p></div>
    </header>
    <el-card shadow="never" class="management-surface">
      <el-form label-position="top" :disabled="saving" @submit.prevent="queryCases">
        <SettlementFilters v-model="scope" />
        <div class="actions">
          <el-button type="primary" native-type="submit" :loading="loadingCases" :disabled="!dateReady">查询案件</el-button>
          <el-button v-if="canAccess('CASE_SETTLEMENT_EXPORT')" :disabled="!dateReady" @click="download">导出当前筛选账单</el-button>
          <el-button type="primary" plain :disabled="!casesTotal || loadingCases || !!casesError" @click="create">
            生成结算批次{{ casesTotal ? '（' + casesTotal + ' 笔）' : '' }}
          </el-button>
        </div>
        <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      </el-form>
    </el-card>
    <el-card v-if="queriedScope" shadow="never">
      <template #header><strong>已赔付案件</strong></template>
      <el-alert v-if="casesError" :title="casesError" class="cases-error" type="error" :closable="false" show-icon />
      <SettlementRows :rows="cases" :loading="loadingCases" :error="casesError" />
      <el-pagination v-if="casesTotal" v-model:current-page="casesPage" class="result-gap"
        :page-size="casesSize" :total="casesTotal" layout="total, prev, pager, next"
        @current-change="queriedScope && loadCases()" />
    </el-card>

    <el-card shadow="never" class="management-surface">
      <template #header><div class="management-table-heading"><h2>历史账单与差异处理</h2>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div></template>
      <el-form inline @submit.prevent="search">
        <el-form-item><el-input v-model.trim="keyword" placeholder="批次号或保险公司" clearable aria-label="批次号或保险公司" /></el-form-item>
        <el-form-item><el-select v-model="status" clearable placeholder="全部状态" aria-label="结算状态" style="width: 150px">
          <el-option v-for="(label,key) in states" :key="key" :label="label" :value="key" />
        </el-select></el-form-item>
        <el-button native-type="submit" type="primary">查询批次</el-button>
        <el-button @click="reset">重置</el-button>
      </el-form>
      <el-alert v-if="historyError" :title="historyError" type="error" :closable="false" />
      <el-table v-loading="loading" :data="rows" row-key="batchNo" stripe empty-text="暂无结算批次">
        <el-table-column label="结算批次 / 创建时间" min-width="232">
          <template #default="{row}"><el-button type="primary" link @click="open(row.batchNo)">{{ row.batchNo }}</el-button>
            <div class="muted">{{ formatDateTime(row.createdAt) }}</div></template>
        </el-table-column>
        <el-table-column label="保险公司 / 项目" min-width="170">
          <template #default="{row}">{{ row.insurerName }}<div class="muted">{{ row.projectName || '批次内全部项目' }}</div></template>
        </el-table-column>
        <el-table-column label="赔付确认日期" min-width="185">
          <template #default="{row}">{{ row.dateFrom }} 至 {{ row.dateTo }}</template>
        </el-table-column>
        <el-table-column prop="systemCount" label="案件数" width="78" />
        <el-table-column label="系统金额" align="right" min-width="125">
          <template #default="{row}">{{ formatPayout(row.systemTotal) }}</template>
        </el-table-column>
        <el-table-column label="待处理 / 差异" width="114" align="center">
          <template #default="{row}">{{ row.roundNo ? row.pendingCount + ' / ' + row.differenceCount : '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{row}"><el-tag :type="stateType(row.status)">{{ states[row.status] }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="92">
          <template #default="{row}"><el-button link type="primary" @click="open(row.batchNo)">{{ row.status === 'DRAFT' ? '开始核对' : '查看详情' }}</el-button></template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total" v-model:current-page="page" class="result-gap" :page-size="10" :total="total"
        layout="total, prev, pager, next" @current-change="load" />
    </el-card>
    <SettlementBatchDetail v-if="batchNo" :key="batchNo" :batch-no="batchNo" @close="open('')" @changed="load" />
  </section>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { usePagedList } from '@/composables/usePagedList'
import { formatDateTime, formatPayout } from '@/utils/format'
import { canAccess } from '@/utils/permissions'
import request from '@/utils/request'
import SettlementFilters from './components/SettlementFilters.vue'
import SettlementRows from './components/SettlementRows.vue'
import SettlementBatchDetail from './components/SettlementBatchDetail.vue'
import { defaultSettlementScope, downloadSettlement, settlementEndpoint, settlementParams, batches, states, stateType } from './settlement'

const scope = ref(defaultSettlementScope())
const dateReady = computed(() => scope.value.dates?.length === 2)
const currentParams = computed(() => dateReady.value ? settlementParams(scope.value) : null)
const queriedScope = ref(null)
const casesSize = 20
const { page: casesPage, total: casesTotal, rows: cases, loading: loadingCases, error: casesError,
  load: loadCases, cancel: cancelCases, clear: clearCases } = usePagedList(
  (currentPage, signal) => request.get(settlementEndpoint + '/cases', {
    params: { ...queriedScope.value, page: currentPage, size: casesSize }, signal
  }))

const route = useRoute()
const router = useRouter()
const batchNo = computed(() => typeof route.query.batch === 'string' ? route.query.batch : '')
const keyword = ref('')
const status = ref('')
let applied = {}
const { loading: saving, error, run } = useLatestRequest()
const { rows, page, total, loading, error: historyError, load } = usePagedList((page, signal) =>
  request.get(batches, { params: { ...applied, page, size: 10 }, signal }))

function search() {
  applied = { keyword: keyword.value, status: status.value }
  page.value = 1
  return load()
}

function reset() {
  keyword.value = ''
  status.value = ''
  return search()
}

function open(no) {
  router.replace({ query: { ...route.query, batch: no || undefined } })
}

async function create() {
  if (saving.value || !queriedScope.value || !casesTotal.value) return
  const params = queriedScope.value
  try {
    await ElMessageBox.confirm('将按当前查询条件生成账单快照。已纳入批次的案件不能重复结算。', '确认生成结算批次', { type: 'warning' })
  } catch { return }
  if (saving.value || queriedScope.value !== params) return
  return run(signal => request.post(batches, null, { params, signal, timeout: 60000 }), ({ data }) => {
    reset()
    open(data.data)
  })
}

function download() {
  if (currentParams.value && !saving.value) return run(signal => downloadSettlement(currentParams.value, signal))
}

function queryCases() {
  const params = currentParams.value
  if (!params) return
  queriedScope.value = params
  casesPage.value = 1
  clearCases()
  return loadCases()
}

watch(currentParams, params => {
  error.value = ''
  const previous = queriedScope.value
  if (previous && params?.from === previous.from && params?.to === previous.to) {
    queryCases()
  } else {
    cancelCases()
    queriedScope.value = null
    clearCases()
  }
})
onMounted(load)
</script>

<style scoped>
.actions { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 8px; }
.actions .el-button + .el-button { margin-left: 0; }
.cases-error { margin-bottom: 12px; }
.result-gap { margin: 16px 0 8px; }
.muted { font-size: 12px; color: var(--management-muted); }
</style>
