<template>
  <el-popover v-if="tasks.length" v-model:visible="open" trigger="click" placement="bottom-end"
              :width="270" @show="!loading && load()">
    <template #reference>
      <button type="button" class="header-action" aria-label="待办事项" :aria-expanded="open">
        <el-badge :value="total" :max="99" :hidden="!total"><el-icon :size="20"><Bell /></el-icon></el-badge>
      </button>
    </template>
    <section aria-label="待办事项" :aria-busy="loading">
      <div class="task-heading"><strong>待办事项</strong><el-button text size="small" :loading="loading" @click="load">刷新</el-button></div>
      <ul class="tasks">
        <li v-for="task in tasks" :key="task.name">
          <button type="button" @click="go(task)">
            {{ task.label }}
            <span>{{ loading ? '加载中' : counts[task.name] ?? '暂不可用' }}</span>
          </button>
        </li>
      </ul>
    </section>
  </el-popover>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { Bell } from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { canAccess } from '@/utils/permissions'
import request from '@/utils/request'

const sources = [
  { name: 'PayeeReview', label: '待审核赔案', permissions: ['CASE_REVIEW'], url: '/api/service-record/page', params: { reviewPending: true } },
  { name: 'PolicyAudit', label: '待审核保单变更', permissions: ['POLICY_REVIEW'], url: '/api/policy/changes', params: { status: 'PENDING', scope: 'review' } }
]
const router = useRouter()
const route = useRoute()
const open = ref(false)
const counts = ref({})
const tasks = computed(() => sources.filter(task => task.permissions.every(canAccess)))
const total = computed(() => tasks.value.reduce((sum, task) => sum + (counts.value[task.name] || 0), 0))
const { loading, run, cancel } = useLatestRequest()

const taskNames = computed(() => tasks.value.map(task => task.name).join(','))
watch([taskNames, () => route.name === 'Dashboard'], ([names, onDashboard], [previousNames]) => {
  if (names !== previousNames || onDashboard) load()
}, { immediate: true })

defineExpose({ load })

function load() {
  const active = tasks.value
  if (!active.length) {
    cancel()
    counts.value = {}
    return
  }
  return run(signal => Promise.allSettled(active.map(task => request.get(task.url, {
    params: { ...task.params, page: 1, size: 1 }, signal
  }))), results => {
    counts.value = Object.fromEntries(results.map((item, index) => {
      const count = item.status === 'fulfilled' ? item.value.data.data?.total : null
      return [active[index].name, Number.isFinite(count) ? count : null]
    }))
  })
}

function go(task) {
  open.value = false
  router.push({ name: task.name })
}
</script>

<style scoped>
.task-heading { display: flex; align-items: center; justify-content: space-between; padding: 0 4px; }
.tasks { list-style: none; padding: 0; margin: 4px 0 0; display: grid; gap: 3px; }
.tasks button {
  display: flex; align-items: center; justify-content: space-between; gap: 10px;
  border: 0; border-radius: 6px; background: transparent; color: inherit; cursor: pointer;
  width: 100%; padding: 10px 8px; text-align: left; font: inherit;
}
.tasks button:hover, .tasks button:focus-visible { background: var(--el-fill-color-light); }
.tasks span { color: var(--el-text-color-secondary); }
</style>
