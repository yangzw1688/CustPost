<template>
  <CaseUpdateDialog :record="record" :title="confirmingPayment ? '确认线下赔付完成' : '更新案件进度'"
    :submit-label="confirmingPayment ? '确认完成' : '保存'" action="progress" confirmation-title="确认更新案件进度"
    :can-save="Boolean(canSave)" :prepare="prepare" @close="$emit('close')" @reload="$emit('reload')">
    <el-form-item v-if="confirmingPayment" label="核定赔付金额">
      <strong>{{ formatPayout(record.payoutAmount) }}</strong>
    </el-form-item>
    <el-form-item v-else label="案件状态" required>
      <el-select v-model="status" style="width: 100%">
        <el-option v-for="option in availableStatuses" :key="option" :label="labels[option] || option" :value="option" />
      </el-select>
    </el-form-item>
    <el-form-item label="处理结果（用户可见）" :required="needsReason">
      <el-input v-model="remark" type="textarea" :rows="4" maxlength="200" show-word-limit />
    </el-form-item>
    <el-checkbox v-if="confirmingPayment" v-model="paymentConfirmed">我确认已在线下完成赔付</el-checkbox>
  </CaseUpdateDialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import CaseUpdateDialog from './CaseUpdateDialog.vue'
import { formatPayout } from '@/utils/format'

const props = defineProps({ record: { type: Object, required: true }, confirmingPayment: Boolean })
defineEmits(['close', 'reload'])
const labels = { PENDING: '待审核', PROCESSING: props.record.reviewDecision === 'APPROVED' ? '待线下赔付' : '处理中', COMPLETED: '已完成', REJECTED: '已驳回', CANCELLED: '已取消' }
const expectedStatus = props.record.status
const expectedRemark = props.record.processRemark || ''
const status = ref(props.confirmingPayment ? 'COMPLETED' : expectedStatus)
const paymentConfirmed = ref(false)
const remark = ref(expectedRemark)
const availableStatuses = expectedStatus === 'PENDING' ? ['PENDING', 'CANCELLED'] : [expectedStatus]
const needsReason = computed(() => ['REJECTED', 'CANCELLED'].includes(status.value))
const canSave = computed(() => props.confirmingPayment ? paymentConfirmed.value : availableStatuses.includes(status.value)
  && (!needsReason.value || remark.value.trim())
  && (status.value !== expectedStatus || remark.value.trim() !== expectedRemark))

function prepare() {
  let confirmation = '保存后，用户端会显示更新后的处理结果。'
  if (props.confirmingPayment) confirmation = '确认实际赔付已完成，并将该案件标记为「已完成」？'
  else if (status.value !== expectedStatus) confirmation = '保存后，用户端会显示新状态，并自动创建赔案推送任务。'
  return {
    confirmation,
    payload: {
      expectedStatus, expectedRemark, status: status.value, processRemark: remark.value.trim(),
      paymentConfirmed: props.confirmingPayment && paymentConfirmed.value
    },
    successMessage: '案件进度已更新'
  }
}
</script>
