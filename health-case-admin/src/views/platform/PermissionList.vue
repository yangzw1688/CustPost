<template>
  <section class="permission-page">
    <el-card shadow="never">
      <template #header>
        <div class="toolbar">
          <h1>权限管理</h1>
          <div v-if="canManage">
            <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
            <el-button type="primary" :icon="Plus" :disabled="!catalog.length" @click="edit()">添加管理员</el-button>
          </div>
        </div>
      </template>
      <el-alert v-if="!auth.user?.superAdmin" title="请使用超级管理员账号和密码登录后管理权限" type="warning" show-icon :closable="false" />
      <div v-else-if="!canManage">
        <el-alert title="请联系拥有全部数据范围的超级管理员调整权限。" type="info" :closable="false" />
        <el-button text type="primary" @click="passwordDialog = true">修改密码</el-button>
      </div>
      <template v-else>
        <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" />
        <el-table v-loading="loading" :data="rows" row-key="phone">
          <el-table-column prop="phone" label="登录手机号" min-width="135" />
          <el-table-column label="角色" min-width="125">
            <template #default="{ row }">
              <el-tag :type="row.superAdmin ? 'success' : 'info'">{{ adminRoleLabel(row) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="已开启模块" min-width="240">
            <template #default="{ row }">
              <span v-if="row.superAdmin">全部模块</span>
              <span v-else>{{ enabledModules(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="数据范围" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">{{ scopeLabel(row.dataScope) }}</template>
          </el-table-column>
          <el-table-column label="权限设置" min-width="150">
            <template #default="{ row }">
              <el-button v-if="row.superAdmin && row.phone === auth.user?.phone" type="primary" link @click="passwordDialog = true">修改密码</el-button>
              <template v-if="row.phone && !row.primaryAdmin && (!row.superAdmin || auth.user?.primaryAdmin)">
                <el-button type="primary" link :disabled="saving || !catalog.length" @click="edit(row)">编辑</el-button>
                <el-button type="danger" link :disabled="saving" @click="revoke(row.phone)">撤销</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </el-card>
    <el-dialog v-model="dialog" :title="editing ? '编辑管理员' : '添加管理员'" width="min(720px, 94vw)"
      :close-on-click-modal="false" :close-on-press-escape="!saving" :show-close="!saving" @closed="form.adminPassword = ''">
      <el-form :model="form" label-position="top" :disabled="saving" @submit.prevent="save">
        <el-form-item label="登录手机号" :error="phoneError" required>
          <el-input v-model="form.phone" type="tel" inputmode="numeric" maxlength="11" :disabled="editing"
            autocomplete="off" placeholder="请输入 11 位手机号" @input="phoneError = ''" />
        </el-form-item>
        <el-form-item v-if="!editing || auth.user?.primaryAdmin" label="账号角色">
          <el-radio-group v-model="form.superAdmin">
            <el-radio :value="false">管理员</el-radio>
            <el-radio :value="true">超级管理员</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="业务数据范围">
          <el-radio-group v-model="form.all">
            <el-radio :value="false">指定保险公司或项目</el-radio>
            <el-radio :value="true">全部数据</el-radio>
          </el-radio-group>
          <el-select v-if="!form.all" v-model="form.scope" multiple filterable clearable
            placeholder="选择公司或项目，留空时无业务数据权限" style="width: 100%">
            <el-option v-for="item in options" :key="item.value" :value="item.value" :label="item.label" />
          </el-select>
          <small v-if="!form.all">选择公司会包含其当前及今后的所有项目。仅选择项目时，只能访问对应项目数据。</small>
          <small v-else>包含未关联项目的历史数据。</small>
        </el-form-item>
        <p v-if="form.superAdmin" class="role-note">超级管理员仍受数据范围限制。管理其他账号需拥有全部数据范围。</p>
        <fieldset v-else class="feature-groups">
          <legend>模块和功能权限</legend>
          <section v-for="module in moduleOptions" :key="module.key" class="feature-group">
            <div class="module-switch">
              <strong>{{ module.label }}</strong>
              <el-switch v-model="form.modules[module.key]" :aria-label="module.label" @change="removeUnavailable" />
            </div>
            <ul v-if="form.modules[module.key]" class="feature-switches">
              <li v-for="feature in catalogByModule[module.key]" :key="feature.key" class="module-switch">
                <div>
                  <span>{{ feature.label }}</span>
                  <small v-if="!prerequisitesMet(feature)">需要{{ prerequisites(feature) }}</small>
                </div>
                <el-switch :aria-label="feature.label" :model-value="form.features.includes(feature.key)"
                           :disabled="!prerequisitesMet(feature)" @update:model-value="toggleFeature(feature, $event)" />
              </li>
              <li v-if="module.key === 'platform'" class="fixed-permission">权限管理由超级管理员角色控制</li>
            </ul>
          </section>
        </fieldset>
        <el-form-item :label="editing ? '重设管理员密码' : '管理员密码'" :required="!editing" :error="credentialError">
          <el-input v-model="form.adminPassword" type="password" show-password autocomplete="new-password"
            maxlength="128" :placeholder="editing ? '留空保留现有密码' : '至少 12 个字符'" @input="credentialError = ''" />
        </el-form-item>
        <el-alert v-if="formError" :title="formError" type="error" show-icon :closable="false" />
        <div class="dialog-actions">
          <el-button :disabled="saving" @click="dialog = false">取消</el-button>
          <el-button type="primary" native-type="submit" :loading="saving" :disabled="saving">保存权限</el-button>
        </div>
      </el-form>
    </el-dialog>
    <el-dialog v-model="passwordDialog" title="修改超级管理员密码" width="min(480px, 94vw)"
      :close-on-click-modal="false" :close-on-press-escape="!passwordSaving" :show-close="!passwordSaving" destroy-on-close>
      <AdminPasswordForm v-model:saving="passwordSaving" @saved="passwordDialog = false">
        <template #cancel><el-button :disabled="passwordSaving" @click="passwordDialog = false">取消</el-button></template>
      </AdminPasswordForm>
    </el-dialog>
  </section>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import AdminPasswordForm from '@/components/AdminPasswordForm.vue'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { auth, PHONE_PATTERN } from '@/utils/auth'
import { adminRoleLabel, allData, moduleOptions } from '@/utils/permissions'
import request, { errorMessage, getList } from '@/utils/request'

const path = '/api/admin/permissions'
const rows = ref([])
const catalog = ref([])
const canManage = computed(() => auth.user?.superAdmin && allData())
const options = ref([])
function scopeLabel(scope) {
  if (scope === 'ALL') return '全部数据'
  if (!scope) return '未授权'
  return scope.split(',').map(key => options.value.find(item => item.value === key)?.label || key).join('、')
}
const catalogByModule = computed(() => Object.fromEntries(
  moduleOptions.map(module => [module.key, catalog.value.filter(feature => feature.module === module.key)])
))
const { loading, error, run } = useLatestRequest()
const saving = ref(false)
const formError = ref('')
const phoneError = ref('')
const credentialError = ref('')
const dialog = ref(false)
const editing = ref(false)
const passwordDialog = ref(false)
const passwordSaving = ref(false)
const form = reactive({ phone: '', modules: {}, features: [], adminPassword: '', superAdmin: false })
function load() {
  if (!canManage.value) return
  return run(signal => Promise.all([
    getList(path, { signal }),
    getList(path + '/scopes', { signal }),
    catalog.value.length ? catalog.value : getList(path + '/features', { signal })
  ]), ([result, directory, available]) => {
    const choices = new Map()
    for (const item of directory) {
      choices.set('C:' + item.insurerId, item.insurerName + ' · 全部项目')
      if (item.projectId) choices.set('P:' + item.projectId, item.insurerName + ' · ' + item.projectName)
    }
    options.value = Array.from(choices, ([value, label]) => ({ value, label }))
    rows.value = result
    catalog.value = available
  })
}

function edit(row) {
  editing.value = Boolean(row)
  Object.assign(form, {
    phone: row?.phone || '',
    all: row?.dataScope === 'ALL',
    scope: row?.dataScope && row.dataScope !== 'ALL' ? row.dataScope.split(',') : [],
    modules: Object.fromEntries(moduleOptions.map(module => [module.key, row?.modules?.[module.key] === true])),
    features: [...(row?.features || [])],
    adminPassword: '',
    superAdmin: row?.superAdmin === true
  })
  formError.value = ''
  phoneError.value = ''
  credentialError.value = ''
  dialog.value = true
}

function enabledModules(row) {
  return moduleOptions.filter(module => row.modules?.[module.key]).map(module => module.label).join('、') || '暂无授权'
}

function prerequisitesMet(feature) {
  return feature.requires.every(key => form.features.includes(key))
}

function prerequisites(feature) {
  return catalog.value.filter(option => feature.requires.includes(option.key)).map(option => option.label).join('、')
}

function removeUnavailable() {
  const allowed = new Set()
  for (const option of catalog.value) {
    if (form.modules[option.module] && form.features.includes(option.key)
        && option.requires.every(key => allowed.has(key))) allowed.add(option.key)
  }
  form.features = [...allowed]
}

function toggleFeature(feature, enabled) {
  form.features = enabled ? [...form.features, feature.key] : form.features.filter(key => key !== feature.key)
  removeUnavailable()
}

async function save() {
  if (saving.value) return
  formError.value = ''
  const phone = form.phone.trim()
  phoneError.value = PHONE_PATTERN.test(phone) ? '' : '请输入正确的 11 位手机号'
  const password = form.adminPassword
  credentialError.value = (password || !editing.value) && (password.length < 12 || !password.trim())
    ? '请输入至少 12 个字符的管理员密码' : ''
  if (phoneError.value || credentialError.value) return
  saving.value = true
  try {
    await request.put(path + '/' + phone, {
      modules: form.modules,
      features: form.features,
      dataScope: form.all ? 'ALL' : form.scope.join(','),
      adminPassword: password,
      superAdmin: form.superAdmin,
      createOnly: !editing.value
    })
    dialog.value = false
    ElMessage.success('权限已保存')
    await load()
  } catch (failure) {
    formError.value = errorMessage(failure)
  } finally {
    saving.value = false
  }
}

async function revoke(phone) {
  if (!PHONE_PATTERN.test(phone) || saving.value) return
  try {
    await ElMessageBox.confirm(`撤销 ${phone} 的全部管理权限？`, '撤销权限', {
      type: 'warning',
      confirmButtonText: '撤销',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  saving.value = true
  try {
    await request.delete(path + '/' + phone)
    ElMessage.success('权限已撤销')
    await load()
  } catch (failure) {
    error.value = errorMessage(failure)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.feature-groups { margin: 0 0 16px; padding: 0; border: 0; min-width: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(245px, 1fr)); gap: 12px; }
.feature-groups legend { margin-bottom: 8px; font-size: 14px; font-weight: 600; }
.feature-group { align-self: start; padding: 10px 12px; border: 1px solid var(--el-border-color-lighter); border-radius: 8px; }
.feature-switches { list-style: none; margin: 7px 0 0; padding: 6px 0 0; border-top: 1px solid var(--el-border-color-lighter); }
.feature-switches .module-switch { padding: 2px 0; gap: 10px; }
.feature-switches .module-switch :deep(.el-switch) { flex-shrink: 0; }
.feature-switches small, .fixed-permission { display: block; font-size: 12px; color: var(--el-text-color-secondary); }
.fixed-permission { padding-top: 7px; }
@media (max-width: 480px) {
  .feature-groups { grid-template-columns: minmax(0, 1fr); }
}
.permission-page {
  min-width: 0;
}

.toolbar, .dialog-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

h1 {
  margin: 0;
  font-size: 20px;
}

.dialog-actions {
  justify-content: flex-end;
  margin-top: 16px;
}

.module-switches {
  width: 100%;
  display: grid;
  gap: 8px 14px;
  grid-template-columns: repeat(auto-fit, minmax(175px, 1fr));
}

.module-switch {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.role-note {
  margin: 0 0 16px;
  color: var(--el-text-color-secondary);
}
</style>
