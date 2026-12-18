<template>
  <el-select :model-value="modelValue" :disabled="disabled" filterable remote clearable :remote-method="search" :loading="loading"
             placeholder="搜索保险公司名称或编码" @update:model-value="$emit('update:modelValue', $event)">
    <el-option v-for="item in options" :key="item.id" :label="item.name + ' · ' + item.code" :value="item.id" />
  </el-select>
  <span v-if="error" class="select-error" role="alert">{{ error }}</span>
</template>
<script setup>
/* global defineProps, defineEmits */
import { ref, watch } from 'vue'
import { useLatestRequest } from '@/composables/useLatestRequest'
import request from '@/utils/request'
const props = defineProps({ modelValue: Number, disabled: Boolean })
defineEmits(['update:modelValue'])
const options = ref([])
const { loading, error, run } = useLatestRequest()

function search(keyword = '') {
  return run(signal => request.get('/api/insurers/options', {
    params: { keyword, size: 50, selected: props.modelValue }, signal
  }), ({ data }) => { options.value = data.data })
}
watch(() => props.modelValue, () => search(), { immediate: true })
</script>
<style scoped>.select-error { display: block; color: #cb5960; font-size: 12px; }</style>
