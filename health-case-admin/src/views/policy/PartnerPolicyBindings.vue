<template>
  <section class="partner-bindings">
    <PagedRecords ref="pendingList" title="合作保单归属" :endpoint="endpoint" :columns="columns"
      search-hint="搜索合作方或用户标识">
      <template #rowActions="{ row }">
        <el-button type="primary" link @click="openBinding(row)">绑定账号</el-button>
      </template>
    </PagedRecords>

    <el-dialog v-model="visible" title="绑定合作保单归属" width="min(480px, 94vw)"
      :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="!saving">
      <el-form v-if="selected" label-position="top" @submit.prevent="bind">
        <el-form-item label="合作方"><span>{{ selected.companyName }}</span></el-form-item>
        <el-form-item label="合作方用户标识"><span>{{ selected.customerReference }}</span></el-form-item>
        <el-form-item label="已登录用户的手机号" required>
          <el-input v-model.trim="phone" inputmode="numeric" maxlength="11" autocomplete="off" :disabled="saving" />
        </el-form-item>
        <p class="binding-help">请核对账号归属。绑定后，该标识下的保单会出现在对应用户的「我的保单」。</p>
        <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="!validPhone" @click="bind">确认绑定</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PagedRecords from '@/components/PagedRecords.vue'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { PHONE_PATTERN } from '@/utils/auth'
import request from '@/utils/request'

const endpoint = '/api/policy/partner-bindings'
const columns = [
  { prop: 'companyName', label: '合作方', minWidth: 160 },
  { prop: 'customerReference', label: '待绑定用户标识', minWidth: 180, showOverflowTooltip: true }
]
const pendingList = ref(null)
const selected = ref(null)
const visible = ref(false)
const phone = ref('')
const { loading: saving, error, run } = useLatestRequest()
const validPhone = computed(() => PHONE_PATTERN.test(phone.value))

/** 为选中的归属记录打开表单，并清除上一次输入和错误提示。 */
function openBinding(row) {
  selected.value = row
  phone.value = ''
  error.value = ''
  visible.value = true
}

/** 提交合作方标识和已核对的手机号，通过后刷新剩余待绑定记录。 */
function bind() {
  if (saving.value || !validPhone.value || !selected.value) return
  const { companyId, customerReference } = selected.value
  return run(signal => request.put(endpoint, { companyId, customerReference, phone: phone.value }, { signal }),
    () => {
      visible.value = false
      ElMessage.success('保单归属已绑定')
      pendingList.value?.load()
    })
}
</script>

<style scoped>
.binding-help { color: var(--el-text-color-secondary); margin: 0 0 16px; line-height: 1.6; }
</style>
