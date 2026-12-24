import { auth } from './auth'

export const adminRoleLabels = {
  primary: '主超级管理员',
  super: '超级管理员',
  admin: '管理员'
}

export function adminRoleKey(user) {
  if (!user) return null
  if (user.primaryAdmin) return 'primary'
  return user.superAdmin ? 'super' : 'admin'
}

export function adminRoleLabel(user) {
  return adminRoleLabels[adminRoleKey(user)] || '—'
}

export const moduleOptions = [
  { key: 'dashboard', label: '数据统计' },
  { key: 'cases', label: '案件管理' },
  { key: 'policy', label: '保单管理' },
  { key: 'project', label: '项目管理' },
  { key: 'platform', label: '平台管理' },
  { key: 'users', label: '用户中心' }
]

export function allData() { return auth.user?.dataScope === 'ALL' }

export function coversCompany(id) {
  if (allData()) return true
  return (auth.user?.dataScope || '').split(',').some(key => id ? key === 'C:' + id : key.startsWith('C:'))
}

export function canAccess(permission) {
  if (Array.isArray(permission)) return permission.some(canAccess)
  if (!permission) return true
  const user = auth.user
  if (['PROJECT_ASSIGN', 'PLATFORM_LOG'].includes(permission) && !allData()) return false
  if (['INSURER_CONNECTION', 'INSURER_EDIT', 'POLICY_PARTNER_BIND'].includes(permission) && !coversCompany()) return false
  if (user?.superAdmin) return true
  if (permission === 'superAdmin') return false
  if (/^[A-Z_]+$/.test(permission)) return user?.features?.includes(permission) === true
  if (permission === 'policyTransfer') return user?.modules?.policy === true && user.policyTransfer === true
  if (permission === 'uiManagement') return user?.modules?.platform === true && user.uiManagement === true
  return user?.modules?.[permission] === true
}
