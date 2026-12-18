<template>
  <el-dialog :model-value="modelValue" title="导出赔付结算账单" width="min(560px, 94vw)"
    :close-on-click-modal="!exporting" :close-on-press-escape="!exporting" :show-close="!exporting"
    @update:model-value="emit('update:modelValue', $event)">
    <el-form label-position="top" :disabled="exporting" @submit.prevent="download">
      <SettlementFilters v-model="scope" />
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    </el-form>
    <template #footer>
      <el-button :disabled="exporting" @click="emit('update:modelValue', false)">关闭</el-button>
      <el-button type="primary" :loading="exporting" :disabled="scope.dates?.length !== 2" @click="download">导出 Excel</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref } from 'vue'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { defaultSettlementScope, downloadSettlement, settlementParams } from '../settlement'
import SettlementFilters from './SettlementFilters.vue'

defineProps({ modelValue: Boolean })
const emit = defineEmits(['update:modelValue'])
const scope = ref(defaultSettlementScope())
const { loading: exporting, error, run: runExport } = useLatestRequest()

function download() {
  if (exporting.value || scope.value.dates?.length !== 2) return
  const params = settlementParams(scope.value)
  return runExport(signal => downloadSettlement(params, signal))
}
</script>
