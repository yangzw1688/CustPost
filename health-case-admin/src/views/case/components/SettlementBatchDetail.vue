<template>
  <el-drawer :model-value="true" title="结算批次详情" size="min(1080px, 96vw)" :before-close="close"
    :close-on-click-modal="false" :close-on-press-escape="!busy">
    <div v-loading="busy" class="detail">
      <el-alert v-if="error || fileError" type="error" :title="error || fileError" :closable="false" show-icon>
        <el-button v-if="error" link type="primary" @click="refresh">刷新批次</el-button>
      </el-alert>
      <template v-if="batch">
        <header>
          <div><h2>{{ batch.insurerName }} · {{ batch.projectName || '批次内全部项目' }}</h2>
            <p>{{ batchNo }} · {{ batch.dateFrom }} 至 {{ batch.dateTo }}</p></div>
          <el-tag :type="stateType(batch.status)" size="large">{{ states[batch.status] }}</el-tag>
        </header>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="系统账单">{{ batch.systemCount }} 笔 · {{ money(batch.systemTotal) }}</el-descriptions-item>
          <el-descriptions-item label="合作方账单">{{ batch.roundNo ? batch.partnerCount + ' 笔 · ' + money(batch.partnerTotal) : '等待上传' }}</el-descriptions-item>
          <el-descriptions-item label="核对结果">{{ batch.roundNo ? '第 ' + batch.roundNo + ' 轮 · 一致 ' + batch.matchedCount + ' 笔' : '未核对' }}</el-descriptions-item>
          <el-descriptions-item label="差异处理">{{ batch.pendingCount }} 笔待处理 / 共 {{ batch.differenceCount }} 笔</el-descriptions-item>
        </el-descriptions>
        <div class="actions">
          <template v-if="canAccess('CASE_SETTLEMENT_EXPORT')">
            <el-button @click="download(false)">下载批次账单</el-button>
            <el-button v-if="batch.differenceCount" @click="download(true)">导出差异明细</el-button>
          </template>
          <template v-if="canAccess('CASE_SETTLEMENT_CONFIRM')">
            <el-button v-if="batch.status === 'READY'" type="primary" @click="act('CONFIRM')">确认系统账单</el-button>
            <el-button v-if="batch.status === 'CONFIRMED'" type="primary" @click="act('ARCHIVE')">登记合作方确认并归档</el-button>
            <el-button v-if="['CONFIRMED','ARCHIVED'].includes(batch.status)" @click="act('REOPEN')">撤销确认并重审</el-button>
            <el-button v-if="editable" type="danger" plain @click="act('VOID')">作废批次</el-button>
          </template>
          <el-button @click="refresh">刷新</el-button>
        </div>
        <el-collapse @change="toggleItems">
          <el-collapse-item title="建批时的系统账单明细" name="items">
            <el-alert v-if="itemError" type="error" :title="itemError" :closable="false" />
            <SettlementRows v-if="itemsOpened" :loading="loadingItems" :rows="rows" :error="itemError" />
            <el-pagination v-if="total > size" v-model:current-page="itemPage" :page-size="size" :total="total"
              layout="total, prev, pager, next" @current-change="loadItems" />
          </el-collapse-item>
        </el-collapse>
        <section v-if="editable" class="upload">
          <h3>合作方账单</h3>
          <p>上传 5 MB 以内的 Excel 文件。明细首行须含「案件编号」和「赔付金额（元）」。重新核对将开启新一轮差异处理。</p>
          <div class="actions">
            <input ref="fileInput" :key="batch.revision" type="file" accept=".xls,.xlsx" aria-label="合作方账单 Excel" @change="selectFile" />
            <el-button type="primary" :disabled="!file" @click="compare">{{ batch.roundNo ? '重新核对' : '开始核对' }}</el-button>
          </div>
        </section>
        <section v-if="batch.differenceCount">
          <div class="actions">
            <h3>差异明细</h3>
            <el-select v-model="type" clearable placeholder="全部差异" aria-label="差异类别" style="width: 165px">
              <el-option v-for="(label,key) in labels" :key="key" :label="label" :value="key" />
            </el-select>
            <el-checkbox v-model="pendingOnly">仅看待处理</el-checkbox>
          </div>
          <el-table :data="visibleRows" row-key="caseId" stripe empty-text="没有符合条件的差异">
            <el-table-column prop="caseId" label="案件编号" min-width="110" />
            <el-table-column label="差异类型" min-width="130"><template #default="{row}">{{ labels[row.differenceType] }}</template></el-table-column>
            <el-table-column label="系统金额" min-width="112" align="right"><template #default="{row}">{{ money(row.systemAmount) }}</template></el-table-column>
            <el-table-column label="合作方金额" min-width="112" align="right"><template #default="{row}">{{ money(row.partnerAmount) }}</template></el-table-column>
            <el-table-column label="处理意见" min-width="200">
              <template #default="{row}">
                <template v-if="row.resolution">{{ row.resolution }}<p>{{ maskPhone(row.resolvedBy) }} · {{ formatDateTime(row.resolvedAt) }}</p></template>
                <el-button v-else-if="editable" link type="primary" @click="act('RESOLVE', row.caseId)">登记处理结果</el-button>
                <span v-else>未处理</span>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination v-if="filtered.length > size" v-model:current-page="page" :page-size="size" :total="filtered.length" layout="total, prev, pager, next" />
        </section>
        <el-alert v-else-if="batch.roundNo" type="success" :closable="false" title="双方账单明细一致" />
        <h3>批次操作记录</h3>
        <el-timeline>
          <el-timeline-item v-for="(event,index) in batch.events" :key="index" :timestamp="formatDateTime(event.createdAt)" placement="top">
            <strong>{{ actions[event.actionName] }} · {{ maskPhone(event.actor) }}</strong>
            <p v-if="event.remark">{{ event.remark }}</p>
          </el-timeline-item>
        </el-timeline>
      </template>
    </div>
  </el-drawer>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SettlementRows from './SettlementRows.vue'
import { usePagedList } from '@/composables/usePagedList'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { formatDateTime, formatPayout, maskPhone } from '@/utils/format'
import { canAccess } from '@/utils/permissions'
import request, { downloadSpreadsheet } from '@/utils/request'
import { batches, states, stateType } from '../settlement'

const props = defineProps({ batchNo: { type: String, required: true } })
const emit = defineEmits(['close', 'changed'])
const endpoint = batches + '/' + encodeURIComponent(props.batchNo)
const { run, loading: busy, error } = useLatestRequest()
const batch = ref(null)
const file = ref(null)
const fileInput = ref(null)
const fileError = ref('')
const editable = computed(() => ['DRAFT', 'DISPUTED', 'READY'].includes(batch.value?.status))
const actions = {
  CREATE: '生成结算批次', COMPARE: '核对账单', RESOLVE: '处理差异', CONFIRM: '确认系统账单',
  ARCHIVE: '登记合作方确认并归档', REOPEN: '撤销确认并重审', VOID: '作废批次'
}
const prompts = {
  ARCHIVE: '请填写合作方确认人及回执编号或其他确认依据。归档后账单将锁定。',
  REOPEN: '请填写撤销原因。批次将退回待确认状态，案件仍保留在本批次中。',
  VOID: '作废后保留历史记录并释放案件，允许重新建批。请填写作废原因。'
}
const labels = { ONLY_SYSTEM: '仅系统有记录', ONLY_PARTNER: '仅合作方有记录', AMOUNT_MISMATCH: '金额不一致' }
const type = ref('')
const pendingOnly = ref(false)
const page = ref(1)
const size = 20
const itemsOpened = ref(false)
const { rows, total, page: itemPage, loading: loadingItems, load: loadItems, error: itemError } = usePagedList(
  (page, signal) => request.get(endpoint + '/items', { params: { page, size }, signal }))

function toggleItems(names) {
  itemsOpened.value = names.includes('items')
  if (itemsOpened.value && !rows.value.length && !loadingItems.value) loadItems()
}

const filtered = computed(() => (batch.value?.differences || []).filter(row =>
  (!type.value || type.value === row.differenceType) && (!pendingOnly.value || !row.resolution)))
const visibleRows = computed(() => filtered.value.slice((page.value - 1) * size, page.value * size))
watch([type, pendingOnly], () => { page.value = 1 })

function money(value) { return value == null ? '—' : formatPayout(value) }
function close() { if (!busy.value) emit('close') }
function refresh() {
  file.value = null
  if (fileInput.value) fileInput.value.value = ''
  fileError.value = ''
  return run(signal => request.get(endpoint, { signal }), ({ data }) => {
    batch.value = data.data
    page.value = Math.min(page.value, Math.max(1, Math.ceil(filtered.value.length / size)))
  })
}

function selectFile(event) {
  const selected = event.target.files?.[0]
  fileError.value = ''
  file.value = null
  if (!selected) return
  if (!/\.(xls|xlsx)$/i.test(selected.name) || !selected.size || selected.size > 5 * 1024 * 1024) {
    event.target.value = ''
    fileError.value = '请选择不超过 5 MB 的有效 Excel 文件'
    return
  }
  file.value = selected
}

async function save(path, body) {
  if (busy.value) return
  fileError.value = ''
  body.append('revision', batch.value.revision)
  if (await run(signal => request.post(endpoint + path, body, { signal, timeout: 60000 }))) {
    ElMessage.success('批次已更新')
    emit('changed')
    await refresh()
  }
}

async function compare() {
  if (!file.value || !editable.value) return
  if (batch.value.roundNo) {
    try { await ElMessageBox.confirm('新一轮核对会重新计算全部差异，之前的处理意见保留在操作记录中。', '重新核对') }
    catch { return }
  }
  const body = new FormData()
  body.append('file', file.value)
  type.value = ''
  pendingOnly.value = false
  page.value = 1
  return save('/compare', body)
}

async function act(action, caseId) {
  const body = new URLSearchParams({ action })
  try {
    if (action === 'CONFIRM') {
      await ElMessageBox.confirm('按系统账单 ' + money(batch.value.systemTotal) + ' 确认结算。处理意见不会改变账单金额。确认后将锁定本批次。', actions[action])
    } else {
      const message = caseId ? '请填写案件 ' + caseId + ' 的核实结果及处理依据。该操作不会修改系统赔付金额。' : prompts[action]
      const { value } = await ElMessageBox.prompt(message, actions[action], {
        inputType: 'textarea', inputValidator: text => !!text?.trim() && text.trim().length <= 500 || '请填写 1 至 500 字'
      })
      body.append('remark', value.trim())
      if (caseId) body.append('caseId', caseId)
    }
  } catch { return }
  return save('/actions', body)
}

function download(differences) {
  return run(signal => downloadSpreadsheet(endpoint + '/export', { differences }, props.batchNo + '.xlsx', signal))
}
onMounted(refresh)
</script>

<style scoped>
.detail { display: grid; gap: 18px; min-height: 180px; }
header, .actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
header { justify-content: space-between; }
.actions .el-button + .el-button { margin-left: 0; }
h2, h3, p { margin: 0; }
h2 { font-size: 19px; }
h3 { font-size: 16px; }
p { margin-top: 5px; font-size: 13px; line-height: 1.65; color: var(--management-muted); overflow-wrap: anywhere; }
.upload { background: var(--el-color-primary-light-9); padding: 16px; border-radius: 10px; }
.upload .actions, .el-table, .el-pagination { margin-top: 12px; }
.el-timeline { padding-left: 6px; }
</style>
