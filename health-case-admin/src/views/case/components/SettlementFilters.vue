<template>
  <div class="scope-fields">
    <el-form-item label="赔付确认日期" required>
      <el-date-picker :model-value="modelValue.dates" type="daterange" value-format="YYYY-MM-DD" range-separator="至"
        start-placeholder="开始日期" end-placeholder="结束日期" @update:model-value="update({ dates: $event })" />
    </el-form-item>
    <el-form-item label="保险公司">
      <el-select :model-value="modelValue.insurerId" filterable clearable :loading="loading" placeholder="全部保险公司"
        @update:model-value="changeInsurer">
        <el-option v-for="company in insurers" :key="company.id" :label="company.name" :value="company.id" />
      </el-select>
    </el-form-item>
    <el-form-item label="项目">
      <el-select :model-value="modelValue.projectId" filterable clearable :loading="loading" placeholder="全部项目"
        @update:model-value="update({ projectId: $event })">
        <el-option v-for="project in projects" :key="project.projectId" :value="project.projectId"
          :label="modelValue.insurerId ? project.projectName : project.projectName + ' · ' + project.insurerName" />
      </el-select>
    </el-form-item>
  </div>
  <el-alert v-if="error" :title="error" type="warning" :closable="false" show-icon>
    <el-button link type="primary" @click="loadOptions">重新加载筛选项</el-button>
  </el-alert>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { getList } from '@/utils/request'
import { settlementEndpoint } from '../settlement'

const props = defineProps({ modelValue: { type: Object, required: true } })
const emit = defineEmits(['update:modelValue'])
const options = ref([])
const { loading, error, run } = useLatestRequest()
const insurers = computed(() => [...new Map(options.value.map(option =>
  [option.insurerId, { id: option.insurerId, name: option.insurerName }])).values()])
const projects = computed(() => options.value.filter(option =>
  option.projectId && (!props.modelValue.insurerId || option.insurerId === props.modelValue.insurerId)))

function update(values) {
  emit('update:modelValue', { ...props.modelValue, ...values })
}

function changeInsurer(insurerId) {
  const { projectId } = props.modelValue
  const projectMatches = !insurerId || options.value.some(option =>
    option.insurerId === insurerId && option.projectId === projectId)
  update({ insurerId, projectId: projectMatches ? projectId : undefined })
}

function loadOptions() {
  return run(signal => getList(settlementEndpoint + '/options', { signal }), result => { options.value = result })
}

onMounted(loadOptions)
</script>

<style scoped>
.scope-fields { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(260px, 100%), 1fr)); gap: 0 16px; }
.scope-fields .el-date-editor, .scope-fields .el-select { width: 100%; }
</style>
