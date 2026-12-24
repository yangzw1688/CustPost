<template>
  <el-card class="management-surface" shadow="never">
    <template #header><h2>案件流转记录</h2></template>
    <el-form v-if="canNote" @submit.prevent="saveNote">
      <el-input v-model="note" type="textarea" :rows="2" maxlength="500" show-word-limit
        aria-label="内部备注" placeholder="内部备注，仅审核和维护人员可见" :disabled="saving" />
      <el-button type="primary" native-type="submit" :disabled="!note.trim()" :loading="saving">添加内部备注</el-button>
    </el-form>
    <el-alert v-if="error" type="error" :title="error" :closable="false" />
    <el-timeline>
      <el-timeline-item v-for="event in events" :key="event.id" :timestamp="formatDateTime(event.createdAt)"
          placement="top" :type="event.type === 'NOTE' ? 'warning' : 'primary'">
        <strong>{{ labels[event.type] || '更新进度' }}</strong>
        <span v-if="event.actor"> · {{ maskPhone(event.actor) }}</span>
        <div v-if="event.previousStatus && event.previousStatus !== event.nextStatus" class="transition">
          {{ statusInfo(event.previousStatus).label }} → {{ statusInfo(event.nextStatus).label }}
        </div>
        <p v-if="event.remark">{{ event.remark }}</p>
      </el-timeline-item>
    </el-timeline>
  </el-card>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { canAccess } from '@/utils/permissions'
import { formatDateTime, maskPhone, statusInfo } from '@/utils/format'
import { useLatestRequest } from '@/composables/useLatestRequest'
import request from '@/utils/request'

const props = defineProps({ record: { type: Object, required: true } })
const emit = defineEmits(['reload'])
const note = ref('')
const canNote = computed(() => canAccess(['CASE_MAINTAIN', 'CASE_REVIEW']))
const { loading: saving, error, run } = useLatestRequest()
const labels = {
  SUBMIT: '提交报案', APPROVED: '审核通过', REJECTED: '审核驳回', PAYMENT: '确认赔付',
  REQUEST: '要求补充材料', RESUBMIT: '用户已补件', NOTE: '内部备注', PROGRESS: '更新进度'
}
const events = computed(() => {
  const row = props.record
  const items = (row.events || []).filter(item => item.type !== 'NOTE' || canNote.value)
  // 旧案件按已有时间字段补显示历史节点，不推断未知的状态变化。
  function include(type, createdAt, actor, remark) {
    if (createdAt && !items.some(item => item.type === type)) {
      items.push({ id: type, type, createdAt, actor, remark })
    }
  }
  include('SUBMIT', row.createTime, row.phone)
  include(row.reviewDecision, row.reviewedAt, row.reviewerPhone, row.reviewRemark)
  include('PAYMENT', row.paymentConfirmedAt, row.paymentConfirmedBy)
  return items.reverse().sort((a, b) => Date.parse(String(b.createdAt).replace(' ', 'T')) - Date.parse(String(a.createdAt).replace(' ', 'T')))
})

function saveNote() {
  if (!canNote.value || saving.value || !note.value.trim()) return
  const body = new URLSearchParams({ remark: note.value.trim() })
  return run(signal => request.post('/api/service-record/manage/' + props.record.id + '/notes', body, { signal }), () => {
    note.value = ''
    ElMessage.success('内部备注已保存')
    emit('reload')
  })
}
</script>

<style scoped>
h2 { font-size: 16px; margin: 0; }
.el-form { display: grid; gap: 10px; justify-items: start; margin-bottom: 20px; }
.el-timeline { margin: 10px 0 0; padding-left: 5px; }
span, .transition { color: var(--management-muted); font-size: 13px; }
.transition, p { margin: 6px 0 0; }
p { white-space: pre-wrap; overflow-wrap: anywhere; }
</style>
