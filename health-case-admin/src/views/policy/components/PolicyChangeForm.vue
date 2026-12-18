<template>
  <el-dialog :model-value="true" title="提交保单变更" width="min(640px, 94vw)"
             :show-close="!saving" :close-on-click-modal="false" :close-on-press-escape="!saving" @close="emit('close')">
    <div v-loading="loading" class="form-content">
      <el-alert v-if="error || saveError" :title="error || saveError" type="error" :closable="false" show-icon />
      <el-button v-if="error" @click="load">重新加载</el-button>
      <el-form v-if="original" id="policy-change-form" label-position="top" :disabled="saving" @submit.prevent="submit">
        <el-form-item label="保单号">{{ policyNo }}</el-form-item>
        <el-form-item label="保险产品" required>
          <el-input v-model="proposed.productName" maxlength="200" />
        </el-form-item>
        <div class="field-pair">
          <el-form-item label="保单状态" required>
            <el-select v-model="proposed.status">
              <el-option v-for="item in policyStatuses" :key="item.value" :label="item.label" :value="item.value" />
              <el-option v-if="original.status && !knownStatus(original.status)" :label="original.status" :value="original.status" />
            </el-select>
          </el-form-item>
          <el-form-item label="保费（元）">
            <el-input v-model.trim="proposed.premium" inputmode="decimal" maxlength="13" clearable />
          </el-form-item>
          <el-form-item label="生效日期"><el-date-picker v-model="proposed.startDate" value-format="YYYY-MM-DD" /></el-form-item>
          <el-form-item label="失效日期"><el-date-picker v-model="proposed.endDate" value-format="YYYY-MM-DD" /></el-form-item>
        </div>
        <el-form-item label="变更原因" required>
          <el-input v-model="reason" type="textarea" :rows="3" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button :disabled="saving" @click="emit('close')">取消</el-button>
      <el-button type="primary" form="policy-change-form" native-type="submit" :loading="saving" :disabled="!original">提交审核</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { inject, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { policyStatuses } from '@/utils/format'
import request, { errorMessage } from '@/utils/request'

const props = defineProps({ policyId: { type: [Number, String], required: true } })
const emit = defineEmits(['close'])
const refreshAdminTasks = inject('refreshAdminTasks')
const { loading, error, run } = useLatestRequest()
const policyNo = ref('')
const original = ref(null)
const proposed = reactive({})
const reason = ref('')
const saving = ref(false)
const saveError = ref('')

function load() {
  return run(signal => request.get('/api/policy/' + props.policyId + '/change-fields', { signal }), ({ data }) => {
    const { policyNo: number, fields } = data.data
    const { productName, status, premium, startDate, endDate } = fields
    original.value = { productName, status, premium, startDate, endDate }
    policyNo.value = number
    Object.assign(proposed, original.value, { premium: premium == null ? '' : String(premium) })
  })
}

function knownStatus(value) {
  return policyStatuses.some(item => item.value === value)
}

async function submit() {
  if (!original.value || saving.value) return
  const { productName, status, premium, startDate, endDate } = proposed
  if (!productName?.trim() || !reason.value.trim() || (status !== original.value.status && !knownStatus(status))) {
    saveError.value = '请填写保险产品、保单状态和变更原因'
    return
  }
  if (premium && !/^\d{1,10}(\.\d{1,2})?$/.test(premium)) {
    saveError.value = '保费须为非负金额，最多两位小数'
    return
  }
  saving.value = true
  saveError.value = ''
  try {
    await request.post('/api/policy/' + props.policyId + '/changes', {
      original: original.value,
      proposed: { productName, status, premium: premium || null, startDate: startDate || null, endDate: endDate || null },
      reason: reason.value
    })
    refreshAdminTasks()
    ElMessage.success('变更已提交，等待审核')
    emit('close')
  } catch (failure) {
    saveError.value = errorMessage(failure)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.form-content { min-height: 88px; }
.form-content > .el-alert { margin-bottom: 12px; }
.field-pair { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 0 16px; }
.field-pair :deep(.el-date-editor) { width: 100%; }
</style>
