<template>
  <el-dialog :model-value="true" :title="title" width="min(520px, calc(100vw - 32px))"
    :show-close="!saving" :close-on-click-modal="false" :close-on-press-escape="!saving" @close="$emit('close')">
    <p>案件 #{{ record.id }} · {{ record.caseTitle }}</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <el-form label-position="top" :disabled="saving || conflict" @submit.prevent="save">
      <slot />
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="$emit('close')">取消</el-button>
      <el-button v-if="conflict" type="primary" @click="$emit('reload')">刷新列表</el-button>
      <el-button v-else type="primary" :loading="saving" :disabled="!canSave" @click="save">{{ submitLabel }}</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { inject, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request, { errorMessage } from '@/utils/request'

const props = defineProps({
  record: { type: Object, required: true },
  title: { type: String, required: true },
  submitLabel: { type: String, required: true },
  confirmationTitle: { type: String, required: true },
  action: { type: String, required: true },
  canSave: Boolean,
  prepare: { type: Function, required: true }
})
const emit = defineEmits(['close', 'reload'])
const refreshAdminTasks = inject('refreshAdminTasks')
const saving = ref(false)
const error = ref('')
const conflict = ref(false)

async function save() {
  if (saving.value || conflict.value || !props.canSave) return
  saving.value = true
  error.value = ''
  try {
    const { confirmation, payload, successMessage } = props.prepare()
    try {
      await ElMessageBox.confirm(confirmation, props.confirmationTitle, { type: 'warning' })
    } catch {
      return
    }
    payload.supplementId = props.record.supplementId
    await request.put(`/api/service-record/manage/${props.record.id}/${props.action}`, payload)
    if (props.action === 'review' || payload.status === 'CANCELLED') refreshAdminTasks()
    ElMessage.success(successMessage)
    emit('reload')
  } catch (failure) {
    conflict.value = failure.response?.status === 409
    error.value = errorMessage(failure)
  } finally {
    saving.value = false
  }
}
</script>
