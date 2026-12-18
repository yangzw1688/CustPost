<template>
  <section class="management-page">
    <header class="management-heading">
      <div><h1>{{ route.meta.title }}</h1></div>
      <el-button v-if="canAccess('POLICY_MAINTAIN')" @click="router.push({ name: 'PolicyMaintain' })">返回保单维护</el-button>
    </header>
    <el-card class="management-surface" shadow="never">
      <div class="management-table-heading">
        <el-select v-model="status" aria-label="审核状态" style="width: 150px" @change="filter">
          <el-option label="全部状态" value="" />
          <el-option v-for="(item, key) in statuses" :key="key" :label="item.label" :value="key" />
        </el-select>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
      <el-alert v-if="error" class="management-alert" :title="error" type="error" :closable="false" show-icon />
      <el-table v-loading="loading" :data="rows" row-key="id" stripe :empty-text="error ? '加载失败' : '暂无变更申请'">
        <el-table-column prop="policyNo" label="保单号" min-width="140" />
        <el-table-column label="提交人" min-width="125"><template #default="{ row }">{{ maskPhone(row.submittedBy) }}</template></el-table-column>
        <el-table-column label="提交时间" min-width="158"><template #default="{ row }">{{ formatDateTime(row.submittedAt) }}</template></el-table-column>
        <el-table-column prop="reason" label="变更原因" min-width="150" show-overflow-tooltip />
        <el-table-column label="状态" width="110">
          <template #default="{ row }"><el-tag :type="statuses[row.status].type">{{ statuses[row.status].label }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-button type="primary" link @click="open(row)">{{ reviewing && row.status === 'PENDING' ? '审核' : '查看详情' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total" v-model:current-page="page" class="management-pagination"
                     :page-size="size" :total="total" layout="total, prev, pager, next" :pager-count="5" @current-change="load" />
    </el-card>

    <el-dialog :model-value="Boolean(selected)" title="保单变更详情" width="min(640px, 94vw)"
               :show-close="!saving" :close-on-click-modal="false" :close-on-press-escape="!saving" @close="selected = null">
      <template v-if="selected">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="保单号">
            <RouterLink v-if="canAccess('POLICY_VIEW')" :to="{ name: 'PolicyDetail', params: { id: selected.policyId }, query: { source: reviewing ? 'audit' : 'history' } }">{{ selected.policyNo }}</RouterLink>
            <span v-else>{{ selected.policyNo }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="变更原因">{{ selected.reason }}</el-descriptions-item>
          <el-descriptions-item v-if="selected.reviewedAt" label="审核人">
            {{ maskPhone(selected.reviewedBy) }} · {{ formatDateTime(selected.reviewedAt) }}
          </el-descriptions-item>
          <el-descriptions-item v-if="selected.reviewedAt" label="审核意见">{{ selected.reviewRemark || '—' }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="differences" class="change-details" aria-label="变更前后对照">
          <el-table-column prop="label" label="字段" min-width="96" />
          <el-table-column prop="before" label="变更前" min-width="115" />
          <el-table-column prop="after" label="变更后" min-width="115" />
        </el-table>
        <el-form v-if="canDecide" label-position="top" :disabled="saving" class="change-details">
          <el-form-item label="审核意见（驳回时必填）">
            <el-input v-model="remark" type="textarea" :rows="3" maxlength="200" show-word-limit />
          </el-form-item>
        </el-form>
        <el-alert v-if="decisionError" :title="decisionError" type="error" :closable="false" show-icon />
      </template>
      <template #footer>
        <el-button :disabled="saving" @click="selected = null">关闭</el-button>
        <template v-if="canDecide">
          <el-button type="danger" plain :disabled="saving" @click="decide('REJECTED')">驳回</el-button>
          <el-button type="primary" :loading="saving" @click="decide('APPROVED')">通过并生效</el-button>
        </template>
      </template>
    </el-dialog>
  </section>
</template>

<script setup>
import { computed, inject, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { canAccess } from '@/utils/permissions'
import { usePagedList } from '@/composables/usePagedList'
import { formatDate, formatDateTime, formatPayout, maskPhone, policyStatusInfo } from '@/utils/format'
import request, { errorMessage } from '@/utils/request'

const statuses = {
  PENDING: { label: '待审核', type: 'warning' },
  APPROVED: { label: '已通过', type: 'success' },
  REJECTED: { label: '已驳回', type: 'danger' }
}
const fields = [
  ['productName', '保险产品', value => value || '—'],
  ['status', '保单状态', value => policyStatusInfo(value).label],
  ['premium', '保费', value => value == null ? '—' : formatPayout(value)],
  ['startDate', '生效日期', formatDate],
  ['endDate', '失效日期', formatDate]
]
const route = useRoute()
const router = useRouter()
const refreshAdminTasks = inject('refreshAdminTasks')
const reviewing = computed(() => Boolean(route.meta.reviewPolicyChanges))
const status = ref('')
const selected = ref(null)
const remark = ref('')
const decisionError = ref('')
const saving = ref(false)
const size = 15
const { rows, page, total, loading, error, load } = usePagedList((page, signal) =>
  request.get('/api/policy/changes', { params: { page, size, status: status.value, scope: reviewing.value ? 'review' : 'mine' }, signal }))

const canDecide = computed(() => reviewing.value && selected.value?.status === 'PENDING')
const differences = computed(() => {
  if (!selected.value) return []
  const { original, proposed } = selected.value
  return fields.filter(([key]) => original[key] !== proposed[key])
    .map(([key, label, format]) => ({ label, before: format(original[key]), after: format(proposed[key]) }))
})

function filter() {
  page.value = 1
  load()
}

function open(row) {
  selected.value = row
  remark.value = ''
  decisionError.value = ''
}

async function decide(status) {
  if (!canDecide.value || saving.value) return
  if (status === 'REJECTED' && !remark.value.trim()) {
    decisionError.value = '请填写驳回原因'
    return
  }
  saving.value = true
  decisionError.value = ''
  try {
    await request.put('/api/policy/changes/' + selected.value.id + '/decision', { status, remark: remark.value })
    refreshAdminTasks()
    ElMessage.success(status === 'APPROVED' ? '审核通过，变更已生效' : '已驳回变更')
    selected.value = null
    load()
  } catch (failure) {
    decisionError.value = errorMessage(failure)
  } finally {
    saving.value = false
  }
}

watch(reviewing, value => {
  selected.value = null
  status.value = value ? 'PENDING' : ''
  filter()
}, { immediate: true })
</script>

<style scoped>
.change-details { margin-top: 16px; }
</style>
