<template>
  <section class="management-page">
    <header class="management-heading">
      <div>
        <h1>{{ route.meta.title }}</h1>
        <p v-if="maintaining">修改产品、保费、状态或有效期，审核通过后生效。</p>
        <p v-else-if="canExport">按下方条件导出，留空导出全部保单。单次最多 10,000 条，手机号和证件号自动脱敏。</p>
        <p v-else-if="canList">查询保单、被保险人和保单有效期。</p>
      </div>
      <ListActions :available="canList" v-model:collapsed="collapsed" :loading="loading" @refresh="load">
        <el-button v-if="maintaining" @click="router.push({ name: 'MyPolicyChanges' })">查看变更记录</el-button>
        <el-button v-if="canImport" type="primary" :icon="Upload" @click="importVisible = true">导入 Excel</el-button>
        <el-button v-if="canExport" :icon="Download" :loading="exporting" @click="download">导出 Excel</el-button>
      </ListActions>
    </header>

    <el-card v-if="canList || canExport" v-show="!canList || !collapsed" class="management-surface" shadow="never">
      <el-form class="management-filters" label-position="top" @submit.prevent="search">
        <el-form-item label="保单号"><el-input v-model.trim="filters.policyNo" maxlength="80" clearable placeholder="输入保单号" /></el-form-item>
        <el-form-item label="被保险人"><el-input v-model.trim="filters.insuredName" maxlength="100" clearable placeholder="输入姓名" /></el-form-item>
        <el-form-item label="保单状态">
          <el-select v-model="filters.status" clearable placeholder="全部状态">
            <el-option v-for="item in policyStatuses" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="登记日期" class="management-date-filter">
          <el-date-picker v-model="filters.dates" type="daterange" value-format="YYYY-MM-DD"
                          range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" />
        </el-form-item>
        <div class="management-filter-actions">
          <el-button v-if="canList" type="primary" :icon="Search" native-type="submit" :loading="loading">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </div>
      </el-form>
      <el-alert v-if="canExport && exportError" class="export-error" :title="exportError" type="error" :closable="false" show-icon />
    </el-card>

    <el-card v-if="canList" class="management-surface" shadow="never">
      <div class="management-table-heading"><h2>保单列表</h2><span v-if="!error">共 {{ total }} 份</span></div>
      <el-alert v-if="error" class="management-alert" :title="error" type="error" :closable="false" show-icon />
      <el-table v-loading="loading" class="management-table desktop-records" :data="rows" stripe row-key="id"
                :empty-text="error ? '保单加载失败' : '暂无符合条件的保单'">
        <el-table-column prop="policyNo" label="保单号" min-width="145" show-overflow-tooltip />
        <el-table-column prop="productName" label="保险产品" min-width="160" show-overflow-tooltip />
        <el-table-column prop="insuredName" label="被保险人" min-width="115" />
        <el-table-column label="状态" width="105">
          <template #default="{ row }"><el-tag :type="policyStatusInfo(row.status).type">{{ policyStatusInfo(row.status).label }}</el-tag></template>
        </el-table-column>
        <el-table-column label="有效期" min-width="210">
          <template #default="{ row }">{{ formatDate(row.startDate) }} 至 {{ formatDate(row.endDate) }}</template>
        </el-table-column>
        <el-table-column label="操作" :width="maintaining ? 165 : 102" fixed="right">
          <template #default="{ row }">
            <el-button v-if="canAccess('POLICY_VIEW')" type="primary" link @click="openPolicy(row)">查看详情</el-button>
            <el-button v-if="maintaining" type="primary" link @click="editing = row">提交变更</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div v-loading="loading" class="compact-records">
        <el-empty v-if="!rows.length" :image-size="60" :description="error ? '保单加载失败' : '暂无符合条件的保单'" />
        <ul v-else class="policy-cards">
          <li v-for="row in rows" :key="row.id">
            <div class="policy-card-title">
              <div><strong>{{ row.productName || '未填写保险产品' }}</strong><small>{{ row.policyNo || '—' }}</small></div>
              <el-tag :type="policyStatusInfo(row.status).type">{{ policyStatusInfo(row.status).label }}</el-tag>
            </div>
            <dl>
              <dt>被保险人</dt><dd>{{ row.insuredName || '—' }}</dd>
              <dt>有效期</dt><dd>{{ formatDate(row.startDate) }} 至 {{ formatDate(row.endDate) }}</dd>
            </dl>
            <el-button v-if="canAccess('POLICY_VIEW')" type="primary" link @click="openPolicy(row)">查看详情</el-button>
            <el-button v-if="maintaining" type="primary" link @click="editing = row">提交变更</el-button>
          </li>
        </ul>
      </div>

      <div v-if="total > 0" class="management-pagination">
        <el-pagination :current-page="page" :page-size="size" :total="total" :page-sizes="pageSizes"
          layout="sizes, prev, pager, next" @current-change="changePage" @size-change="changeSize" />
      </div>
    </el-card>
    <PolicyChangeForm v-if="editing" :policy-id="editing.id" @close="editing = null" />
    <PolicyImportDialog v-if="canImport && importVisible" v-model="importVisible" @imported="search" />
  </section>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Download, Search, Upload } from '@element-plus/icons-vue'
import request, { downloadSpreadsheet } from '@/utils/request'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { useRecordList } from '@/composables/useRecordList'
import ListActions from '@/components/ListActions.vue'
import { formatDate, policyStatuses, policyStatusInfo } from '@/utils/format'
import { canAccess } from '@/utils/permissions'
import PolicyChangeForm from './components/PolicyChangeForm.vue'
import PolicyImportDialog from './components/PolicyImportDialog.vue'

const route = useRoute()
const router = useRouter()
const maintaining = computed(() => route.meta.policyMode === 'maintain')
const canList = computed(() => canAccess(maintaining.value ? 'POLICY_MAINTAIN' : 'POLICY_VIEW'))
const canImport = computed(() => route.name === 'PolicyList' && canAccess('POLICY_IMPORT'))
const canExport = computed(() => route.name === 'PolicyList' && canAccess('POLICY_EXPORT'))
const importVisible = ref(false)
const { loading: exporting, error: exportError, run: runExport, cancel: cancelExport } = useLatestRequest()
const { rows, page, total, loading, error, load, form: filters, editing, collapsed, size, pageSizes,
  filterParams, search, reset, changePage, changeSize } = useRecordList({
  routes: ['PolicyList', 'PolicyMaintain'],
  fields: { policyNo: 80, insuredName: 100 },
  statuses: policyStatuses,
  defaultSize: 15,
  enabled: () => canList.value,
  fetchPage: (params, signal) => request.get('/api/policy/page', {
    params: { ...params, workbench: maintaining.value ? 'maintain' : undefined }, signal
  })
})

function openPolicy(row) {
  router.push({ name: 'PolicyDetail', params: { id: row.id }, query: { ...route.query, source: route.meta.policyMode } })
}

function download() {
  if (!canExport.value || exporting.value) return
  collapsed.value = false
  return runExport(signal => downloadSpreadsheet('/api/policy/export', filterParams(), 'policies.xlsx', signal))
}

watch(canImport, allowed => { if (!allowed) importVisible.value = false })
watch(canExport, allowed => {
  if (!allowed) {
    cancelExport()
    exportError.value = ''
  }
})
</script>

<style scoped>
.management-heading { flex-wrap: wrap; }
.export-error { margin-top: 14px; }
.policy-cards { display: grid; gap: 12px; list-style: none; padding: 0; margin: 0; }
.policy-cards li { border: 1px solid var(--management-border); border-radius: 10px; padding: 13px; }
.policy-card-title { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
.policy-card-title > div { display: grid; gap: 5px; overflow-wrap: anywhere; }
.policy-card-title small, dt { color: var(--management-muted); }
dl { display: grid; grid-template-columns: auto 1fr; gap: 8px 12px; margin: 13px 0; font-size: 13px; }
dd { margin: 0; overflow-wrap: anywhere; }
</style>
