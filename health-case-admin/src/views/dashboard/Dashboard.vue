<template>
  <section class="management-page">
    <header class="management-heading">
      <div><h1>数据统计</h1><p>查看案件处理和保单登记情况，进入日常工作。</p></div>
      <el-button :icon="Refresh" :loading="loading || loadingTrends || loadingRecent" @click="refresh">刷新</el-button>
    </header>
    <el-alert v-if="summaryError" :title="summaryError" type="error" :closable="false" show-icon />
    <ul v-loading="loading" class="dashboard-totals">
      <li v-for="item in summaryCards" :key="item.key">
        <component :is="item.target ? RouterLink : 'div'" :to="item.target" class="dashboard-total-card">
          <span>{{ item.title }}</span>
          <strong>{{ totals[item.key] == null ? '—' : totals[item.key].toLocaleString('zh-CN') }}</strong>
        </component>
      </li>
    </ul>

    <el-card class="management-surface" shadow="never">
      <div class="management-table-heading">
        <h2>案件数据变化</h2>
        <div class="trend-controls">
          <el-date-picker v-model="trendDates" type="daterange" value-format="YYYY-MM-DD"
            range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期"
            aria-label="图表统计时段" :shortcuts="trendShortcuts" size="small" @change="changeTrendDates" />
          <el-radio-group v-model="chartType" aria-label="图表类型" size="small">
            <el-radio-button value="bar">条形图</el-radio-button>
            <el-radio-button value="line">折线图</el-radio-button>
            <el-radio-button value="pie">扇形图</el-radio-button>
          </el-radio-group>
        </div>
      </div>
      <p v-if="trendRange" class="trend-range">{{ trendRange }}</p>
      <el-alert v-if="trendsError" :title="trendsError" type="error" :closable="false" show-icon />
      <div v-loading="loadingTrends" class="trend-grid">
        <CaseTrendChart v-if="trends.length" title="案件数量" :entries="submittedTrend" :kind="chartType" />
        <CaseTrendChart v-if="trends.length" class="completed-trend" title="完成数量"
          :entries="completedTrend" :kind="chartType" />
      </div>
    </el-card>

    <el-card v-if="canViewCases" class="management-surface" shadow="never">
      <div class="management-table-heading">
        <h2>最近提交</h2>
        <el-button type="primary" link @click="router.push({ name: 'CaseList' })">查看全部</el-button>
      </div>
      <el-alert v-if="recentError" :title="recentError" type="error" :closable="false" show-icon />
      <div v-loading="loadingRecent" class="dashboard-recent">
        <el-empty v-if="!loadingRecent && !recent.length && !recentError" :image-size="66" description="暂无案件记录" />
        <ul v-else>
          <li v-for="record in recent" :key="record.id">
            <router-link :to="{ name: 'CaseDetail', params: { id: record.id }, query: { fromPage: 'Dashboard' } }">
              <span><strong>{{ record.caseTitle || '未填写病例名称' }}</strong>
                <small>案件号 {{ record.id }} · {{ formatDateTime(record.createTime) }}</small></span>
              <el-tag :type="caseStatusInfo(record).type" effect="light">{{ caseStatusInfo(record).label }}</el-tag>
            </router-link>
          </li>
        </ul>
      </div>
    </el-card>
  </section>
</template>

<script setup>
import { computed, inject, onMounted, ref, toRef, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { usePagedList } from '@/composables/usePagedList'
import request, { getList } from '@/utils/request'
import { canAccess } from '@/utils/permissions'
import { caseStatusInfo, formatDateTime } from '@/utils/format'
import CaseTrendChart from './CaseTrendChart.vue'
const router = useRouter()
const refreshAdminTasks = inject('refreshAdminTasks')
const filters = inject('dashboardFilters')
const counts = [
  { key: 'total', title: '全部案件', permission: 'CASE_VIEW', target: { name: 'CaseList' } },
  { key: 'pending', title: '待审核', permission: 'CASE_REVIEW', target: { name: 'PayeeReview' } },
  { key: 'processing', title: '处理中', permission: ['CASE_MAINTAIN', 'CASE_PAY'], target: { name: 'CaseMaintain', query: { status: 'PROCESSING' } } },
  { key: 'completed', title: '已完成', permission: 'CASE_VIEW', target: { name: 'CaseList', query: { status: 'COMPLETED' } } },
  { key: 'policies', title: '登记保单', permission: 'POLICY_VIEW', target: { name: 'PolicyList' } }
]
const summaryCards = computed(() => counts.map(item => ({
  ...item,
  target: canAccess(item.permission) ? item.target : undefined
})))
const totals = ref({})
const canViewCases = computed(() => canAccess('CASE_VIEW'))
const trends = ref([])
const trendDates = ref(filters.dates)
const chartType = toRef(filters, 'chartType')
const trendShortcuts = [7, 30, 90].map(days => ({
  text: '最近 ' + days + ' 天',
  value: () => {
    const end = new Date()
    const start = new Date(end)
    start.setDate(start.getDate() - days + 1)
    return [start, end]
  }
}))
const submittedTrend = computed(() => trends.value.map(({ date, endDate, submitted }) => ({ date, endDate, count: submitted })))
const completedTrend = computed(() => trends.value.map(({ date, endDate, completed }) => ({ date, endDate, count: completed })))
const trendRange = computed(() => {
  const first = trends.value[0]
  const last = trends.value[trends.value.length - 1]
  if (!first || !last) return ''
  const end = last.endDate || last.date
  const days = (Date.parse(end) - Date.parse(first.date)) / 86400000 + 1
  return '统计范围 ' + first.date + ' 至 ' + end + ' · 共 ' + days + ' 天'
})
const { loading, error: summaryError, run: runSummary } = useLatestRequest()
const { loading: loadingTrends, error: trendsError, run: runTrends } = useLatestRequest()
const { rows: recent, loading: loadingRecent, error: recentError, load: fetchRecent,
  cancel: cancelRecent, clear: clearRecent } = usePagedList((page, signal) =>
  request.get('/api/service-record/page', { params: { page, size: 6 }, signal }))

function changeTrendDates(dates) {
  // 只记住手动选择的范围，默认最近七天由服务端按当前日期计算。
  filters.dates = dates || null
  trendDates.value = filters.dates
  loadTrends()
}

function loadTrends() {
  const [from, to] = trendDates.value || []
  const params = from && to ? { from, to } : undefined
  trends.value = []
  return runTrends(signal => getList('/api/dashboard/case-trends', { params, signal }), points => {
    const first = points[0]
    const last = points[points.length - 1]
    if (!first || !last) throw new Error('未收到趋势统计时段')
    const endDate = last.endDate || last.date
    if (params && (first.date !== from || endDate !== to)) {
      throw new Error('返回的统计时段与所选日期不一致，请刷新后重试')
    }
    if (!params) trendDates.value = [first.date, endDate]
    trends.value = points
  })
}

function loadRecent() {
  if (canViewCases.value) return fetchRecent()
  cancelRecent()
  clearRecent()
  loadingRecent.value = false
  recentError.value = ''
}

function load() {
  runSummary(signal => request.get('/api/dashboard/summary', { signal }),
    ({ data }) => {
      if (!data.data) throw new Error('未收到统计数据')
      totals.value = data.data
    }, () => { totals.value = {} })
  loadTrends()
  loadRecent()
}

function refresh() {
  load()
  refreshAdminTasks()
}

watch(canViewCases, loadRecent)
onMounted(load)
</script>

<style scoped>
.dashboard-totals { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 13px; margin: 0; padding: 0; list-style: none; }
.dashboard-totals li { display: grid; min-width: 0; }
.dashboard-total-card {
  display: grid; justify-items: start; align-content: start; gap: 8px; padding: 16px;
  border: 1px solid var(--management-border); border-radius: 12px; background: #fff; min-width: 0;
  color: inherit; text-decoration: none;
}
.dashboard-total-card > span { color: var(--management-muted); font-size: 13px; }
.dashboard-total-card strong { font-size: clamp(24px, 3.2vw, 32px); font-variant-numeric: tabular-nums; line-height: 1.1; overflow-wrap: anywhere; }
a.dashboard-total-card:hover { background: var(--hc-primary-soft); border-color: var(--el-color-primary-light-5); }
a.dashboard-total-card:focus-visible { outline: 2px solid var(--hc-focus); outline-offset: 2px; }
.trend-controls { display: flex; align-items: center; flex-wrap: wrap; gap: 8px 12px; max-width: 100%; }
.trend-controls :deep(.el-date-editor) { width: min(100%, 270px); }
.trend-range { margin: 0 0 12px; color: var(--management-muted); font-size: 13px; }
.trend-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.trend-grid:empty { min-height: 44px; }
.completed-trend { --trend-color: #27835a; }
.dashboard-recent ul { list-style: none; padding: 0; margin: 0; }
.dashboard-recent li + li { border-top: 1px solid var(--management-border); }
.dashboard-recent a { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 13px 0; color: var(--management-ink); text-decoration: none; }
.dashboard-recent a:hover strong { color: var(--el-color-primary-dark-2); text-decoration: underline; }
.dashboard-recent a > span:first-child { min-width: 0; overflow-wrap: anywhere; }
.dashboard-recent small { display: block; margin-top: 4px; color: var(--management-muted); }
@media (max-width: 760px) {
  .dashboard-totals { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; }
  .dashboard-total-card { padding: 12px; }
}
@media (max-width: 1060px) {
  .trend-grid { grid-template-columns: 1fr; }
}
</style>
