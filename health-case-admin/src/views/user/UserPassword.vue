<template>
  <el-card shadow="never" style="max-width: 480px">
    <template #header>修改密码</template>
    <AdminPasswordForm v-if="auth.user?.superAdmin" />
    <p v-else>密码由超级管理员管理。</p>
  </el-card>
</template>
<script setup>
import AdminPasswordForm from '@/components/AdminPasswordForm.vue'
import { auth } from '@/utils/auth'
</script>
