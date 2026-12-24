<template>
  <CaseUpdateDialog :record="record" title="审核报案" submit-label="提交审核"
    action="review" confirmation-title="确认审核结果" :can-save="canSave" :prepare="prepare"
    @close="$emit('close')" @reload="$emit('reload')">
    <el-form-item label="审核结果" required>
      <el-radio-group v-model="decision">
        <el-radio value="APPROVED">通过</el-radio>
        <el-radio value="SUPPLEMENT">要求补件</el-radio>
        <el-radio value="REJECTED">驳回</el-radio>
      </el-radio-group>
    </el-form-item>
    <el-form-item v-if="decision === 'APPROVED'" label="赔付金额（元）" required>
      <el-input v-model.trim="amount" inputmode="decimal" maxlength="13" placeholder="请输入金额，最多两位小数" />
    </el-form-item>
    <el-form-item :label="remarkLabel" :required="decision === 'REJECTED' || decision === 'SUPPLEMENT'">
      <el-input v-model="remark" type="textarea" :rows="3" maxlength="200" show-word-limit />
    </el-form-item>
  </CaseUpdateDialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import CaseUpdateDialog from './CaseUpdateDialog.vue'
import { formatPayout } from '@/utils/format'

const props = defineProps({ record: { type: Object, required: true } })
defineEmits(['close', 'reload'])
const decision = ref('')
const amount = ref('')
const remark = ref('')
const remarkLabel = computed(() => {
  if (decision.value === 'SUPPLEMENT') return '待补充材料及要求（用户可见）'
  return decision.value === 'REJECTED' ? '驳回原因（用户可见）' : '审核备注（用户可见）'
})
const canSave = computed(() => decision.value === 'APPROVED'
  ? /^[0-9]{1,10}(\.[0-9]{1,2})?$/.test(amount.value) && Number(amount.value) > 0
  : ['REJECTED', 'SUPPLEMENT'].includes(decision.value) && remark.value.trim().length > 0)

function prepare() {
  const approved = decision.value === 'APPROVED'
  const supplement = decision.value === 'SUPPLEMENT'
  return {
    confirmation: approved
      ? '确认审核通过，核定赔付金额为 ' + formatPayout(amount.value) + '？保存后进入待线下赔付。'
      : supplement ? '确认要求用户补充材料？收到补件后案件将重新进入待审核。' : '确认驳回该报案？用户将看到驳回原因。',
    payload: {
      expectedStatus: props.record.status, expectedRemark: props.record.processRemark || '',
      decision: decision.value, payoutAmount: approved ? amount.value : null, remark: remark.value.trim()
    },
    successMessage: approved ? '审核通过，待线下赔付' : supplement ? '已发出补件要求' : '已驳回报案'
  }
}
</script>
