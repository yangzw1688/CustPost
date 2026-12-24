<template>
  <div class="list-actions">
    <slot />
    <el-button v-if="available" :aria-expanded="!collapsed" @click="$emit('update:collapsed', !collapsed)">
      {{ collapsed ? '展开筛选' : '收起筛选' }}
    </el-button>
    <el-button v-if="available" :icon="Refresh" :loading="loading" @click="$emit('refresh')">刷新</el-button>
  </div>
</template>

<script setup>
import { Refresh } from '@element-plus/icons-vue'
defineProps({ available: { type: Boolean, default: true }, collapsed: Boolean, loading: Boolean })
defineEmits(['update:collapsed', 'refresh'])
</script>

<style scoped>
.list-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.list-actions :deep(.el-button) { margin: 0; }
</style>
