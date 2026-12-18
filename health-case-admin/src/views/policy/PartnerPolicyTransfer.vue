<template>
  <section>
    <h2>合作保单传递</h2>
    <el-tabs v-model="tab">
      <el-tab-pane v-if="canAccess('POLICY_PARTNER_BIND')" label="收单记录" name="received" lazy>
        <PagedRecords title="已接收保单" endpoint="/api/policy/partner-bindings/received" :columns="receivedColumns"
          search-hint="搜索合作方、外部保单标识或保单号" />
      </el-tab-pane>
      <el-tab-pane v-if="canAccess('POLICY_PARTNER_BIND')" label="归属绑定" name="bindings" lazy>
        <PartnerPolicyBindings />
      </el-tab-pane>
      <el-tab-pane v-if="canAccess('POLICY_PARTNER_EXPORT')" label="对外传递" name="export" lazy>
        <el-card class="transfer-form" shadow="never">
          <el-form label-position="top" :disabled="exporting" @submit.prevent="exportPolicies">
            <el-form-item label="合作方与项目" required>
              <el-select v-model="projectId" filterable :loading="loadingProjects" placeholder="选择运行中的项目">
                <el-option v-for="project in projects" :key="project.id" :value="project.id"
                  :label="project.insurerName + ' · ' + project.name + '（' + project.code + '）'" />
              </el-select>
            </el-form-item>
            <el-form-item label="保单号">
              <el-input v-model.trim="policyNo" maxlength="64" clearable placeholder="留空时导出所选项目的保单" />
            </el-form-item>
            <p class="transfer-note">文件包含保单号、产品、状态、保障日期和项目编码，可交付给所选项目的合作方。</p>
            <el-alert v-if="projectError" :title="projectError" type="warning" :closable="false">
              <el-button link type="primary" @click="loadProjects">重新加载项目</el-button>
            </el-alert>
            <el-alert v-if="exportError" :title="exportError" type="error" :closable="false" />
            <el-button class="export-action" type="primary" native-type="submit" :loading="exporting" :disabled="!projectId">
              下载脱敏保单 Excel
            </el-button>
          </el-form>
        </el-card>
      </el-tab-pane>
    </el-tabs>
  </section>
</template>

<script setup>
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import PagedRecords from '@/components/PagedRecords.vue'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { formatDateTime, policyStatusInfo } from '@/utils/format'
import { canAccess } from '@/utils/permissions'
import { downloadSpreadsheet, getList } from '@/utils/request'
import PartnerPolicyBindings from './PartnerPolicyBindings.vue'

const route = useRoute()
const endpoint = '/api/policy/partner-transfer'
const bindingLabels = { BOUND: '已绑定', PARTIAL: '部分绑定', PENDING: '待绑定', NONE: '无归属标识' }
const receivedColumns = [
  { prop: 'companyName', label: '合作方', minWidth: 140 },
  { prop: 'externalPolicyId', label: '外部保单标识', minWidth: 150, showOverflowTooltip: true },
  { prop: 'policyNo', label: '保单号', minWidth: 140 },
  { prop: 'productName', label: '产品', minWidth: 150, showOverflowTooltip: true },
  { prop: 'projectName', label: '项目', minWidth: 140 },
  { prop: 'status', label: '保单状态', width: 100, formatter: row => policyStatusInfo(row.status).label },
  { prop: 'bindingStatus', label: '归属', width: 110, formatter: row => bindingLabels[row.bindingStatus] || '—' },
  { prop: 'receivedAt', label: '接收时间', width: 165, formatter: row => formatDateTime(row.receivedAt) }
]
const tab = ref(canAccess('POLICY_PARTNER_BIND')
  ? (route.path.endsWith('/partner-bindings') ? 'bindings' : 'received')
  : 'export')
const projectId = ref()
const policyNo = ref('')
const projects = ref([])
const { loading: loadingProjects, error: projectError, run: runProjects } = useLatestRequest()
const { loading: exporting, error: exportError, run: runExport } = useLatestRequest()

function loadProjects() {
  return runProjects(signal => getList(endpoint + '/projects', { signal }), result => { projects.value = result })
}

function exportPolicies() {
  if (!projectId.value || exporting.value) return
  return runExport(signal => downloadSpreadsheet(endpoint + '/export',
    { projectId: projectId.value, policyNo: policyNo.value }, 'partner-policies.xlsx', signal))
}

watch(tab, value => { if (value === 'export' && !projects.value.length) loadProjects() }, { immediate: true })
</script>

<style scoped>
.transfer-form { max-width: 640px; }
.transfer-form .el-select { width: 100%; }
.transfer-note { margin: 0 0 16px; color: var(--el-text-color-secondary); line-height: 1.6; }
.export-action { margin-top: 12px; }
</style>
