<template>
  <el-form label-position="top" :disabled="saving" @submit.prevent="save">
    <el-form-item label="当前密码">
      <el-input v-model="currentPassword" type="password" autocomplete="current-password" show-password maxlength="128" />
    </el-form-item>
    <el-form-item label="新密码">
      <el-input v-model="newPassword" type="password" autocomplete="new-password" show-password maxlength="128"
        :placeholder="`至少 ${minLength} 个字符`" />
    </el-form-item>
    <el-form-item label="确认新密码">
      <el-input v-model="confirmation" type="password" autocomplete="new-password" maxlength="128" />
    </el-form-item>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <div class="password-actions">
      <slot name="cancel" />
      <el-button type="primary" native-type="submit" :loading="saving" :disabled="!canSave">保存并重新登录</el-button>
    </div>
  </el-form>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { auth, authClient } from '@/utils/auth'
import request, { errorMessage } from '@/utils/request'

const saving = defineModel('saving', { type: Boolean, default: false })
const emit = defineEmits(['saved'])
const route = useRoute()
const router = useRouter()
const currentPassword = ref('')
const newPassword = ref('')
const confirmation = ref('')
const error = ref('')
const minLength = computed(() => auth.user?.primaryAdmin ? 8 : 12)
const canSave = computed(() => currentPassword.value.length > 0 && newPassword.value.length >= minLength.value
  && newPassword.value === confirmation.value)

async function save() {
  if (!canSave.value || saving.value) return
  const redirect = route.fullPath
  saving.value = true
  error.value = ''
  try {
    await request.put('/api/admin/auth/password', {
      currentPassword: currentPassword.value,
      newPassword: newPassword.value
    })
    currentPassword.value = ''
    newPassword.value = ''
    confirmation.value = ''
    emit('saved')
    authClient.clearAuth()
    ElMessage.success('密码已修改，请重新登录')
    await router.replace({ name: 'Login', query: { redirect } })
  } catch (failure) {
    error.value = errorMessage(failure)
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.password-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
