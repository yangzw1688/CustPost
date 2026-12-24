<template>
  <el-table v-loading="loading" :data="rows" row-key="caseId" stripe
    :empty-text="error ? '案件列表加载失败' : '所选范围内暂无已赔付案件'">
    <el-table-column prop="caseId" label="案件编号" min-width="110" />
    <el-table-column prop="policyNo" label="保单号" min-width="150" show-overflow-tooltip />
    <el-table-column prop="insurerName" label="保险公司" min-width="150" show-overflow-tooltip />
    <el-table-column prop="projectName" label="项目" min-width="130" show-overflow-tooltip />
    <el-table-column label="赔付确认时间" min-width="160">
      <template #default="{ row }">{{ formatDateTime(row.paymentConfirmedAt) }}</template>
    </el-table-column>
    <el-table-column label="赔付金额" min-width="120" align="right">
      <template #default="{ row }">{{ formatPayout(row.payoutAmount) }}</template>
    </el-table-column>
  </el-table>
</template>

<script setup>
import { formatDateTime, formatPayout } from '@/utils/format'

defineProps({ rows: { type: Array, required: true }, loading: Boolean, error: String })
</script>
