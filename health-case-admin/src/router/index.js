import { createRouter, createWebHistory } from 'vue-router'
import { canAccess } from '@/utils/permissions'
import { authClient } from '@/utils/auth'
import { onUnauthorized } from '@/utils/request'
import { installAuthGuard } from '@shared/auth/auth-client.mjs'

import AdminLayout from '@/layout/AdminLayout.vue'

// ============================
// 数据统计
// ============================
import Dashboard from '@/views/dashboard/Dashboard.vue'

// ============================
// 案件管理
// ============================
import CaseList from '@/views/case/CaseList.vue'
import CaseDetail from '@/views/case/CaseDetail.vue'

// ============================
// 保单管理
// ============================
import PolicyList from '@/views/policy/PolicyList.vue'
import PolicyDetail from '@/views/policy/PolicyDetail.vue'

// ============================
// 项目管理
// ============================
import ProjectList from '@/views/project/ProjectList.vue'
import ProjectConfig from '@/views/project/ProjectConfig.vue'

// ============================
// 平台管理
// ============================
import PlatformList from '@/views/platform/PlatformList.vue'
import RoleList from '@/views/platform/RoleList.vue'
import PermissionList from '@/views/platform/PermissionList.vue'

// ============================
// 用户中心
// ============================
import UserList from '@/views/user/UserList.vue'
import UserDetail from '@/views/user/UserDetail.vue'


const routes = [

  // ============================
  // 登录
  // ============================
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/Login.vue'),
    meta: {
      title: '登录'
    }
  },

  {
    path: '/page-preview',
    name: 'MobilePagePreview',
    component: () => import('@/views/ui/preview/PagePreview.vue'),
    meta: { public: true }
  },

  // ============================
  // 管理后台
  // ============================
  {
    path: '/',
    component: AdminLayout,
    redirect: '/dashboard',

    children: [

      // ============================
      // 数据统计
      // ============================
      {
        path: 'no-access',
        name: 'NoAccess',
        component: () => import('@/views/platform/NoModuleAccess.vue'),
        meta: { title: '访问权限' }
      },
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: Dashboard,
        meta: {
          title: '数据统计',
          permission: 'DASHBOARD_VIEW'
        }
      },


      // ============================
      // 案件管理
      // ============================
      {
        path: 'case',
        name: 'case',

        children: [

          {
            path: 'list',
            name: 'CaseList',
            component: CaseList,
            meta: {
              permission: 'CASE_VIEW',
              title: '案件列表'
            }
          },

          {
            path: 'query',
            name: 'CaseQuery',
            component: CaseList,
            meta: {
              permission: 'CASE_VIEW',
              title: '综合查询'
            }
          },

          {
            path: 'maintain',
            name: 'CaseMaintain',
            component: CaseList,
            meta: {
              permission: ['CASE_MAINTAIN','CASE_PAY'],
              title: '案件维护',
              editProgress: true
            }
          },

          {
            path: 'payee-review',
            name: 'PayeeReview',
            component: CaseList,
            meta: {
              permission: 'CASE_REVIEW',
              title: '领款人审核',
              reviewCases: true
            }
          },

          {
            path: 'claim-push',
            name: 'ClaimPush',
            component: () => import('@/views/case/ClaimPush.vue'),
            meta: {
              permission: 'CASE_PUSH',
              title: '赔案推送'
            }
          },

          {
            path: 'claim-image',
            name: 'ClaimImage',
            component: () => import('@/views/case/ClaimImage.vue'),
            meta: {
              permission: 'CASE_IMAGES',
              title: '理赔影像'
            }
          },

          {
            path: 'caring-claim',
            name: 'CaringClaim',
            component: () => import('@/views/case/CaringClaim.vue'),
            meta: {
              permission: 'CASE_PAID',
              title: '理赔'
            }
          },

          {
            path: 'settlement',
            name: 'SettlementReconciliation',
            component: () => import('@/views/case/SettlementReconciliation.vue'),
            meta: { permission: 'CASE_SETTLEMENT_RECONCILE', title: '赔付账单核对' }
          },

          // 案件详情，不显示左侧菜单
          {
            path: 'detail/:id',
            name: 'CaseDetail',
            component: CaseDetail,
            meta: {
              permission: ['CASE_VIEW','CASE_MAINTAIN','CASE_REVIEW','CASE_PAY','CASE_PAID','CASE_PUSH','CASE_IMAGES'],
              title: '案件详情',
              hidden: true
            }
          }
        ]
      },


      // ============================
      // 保单管理
      // ============================
      {
        path: 'policy',
        name: 'policy',

        children: [

          {
            path: 'list',
            name: 'PolicyList',
            component: PolicyList,
            meta: {
              permission: 'POLICY_VIEW',
              title: '保单管理'
            }
          },

          {
            path: 'query',
            name: 'PolicyQuery',
            component: PolicyList,
            meta: {
              permission: 'POLICY_VIEW',
              title: '保单查询',
              policyMode: 'query'
            }
          },

          {
            path: 'maintain',
            name: 'PolicyMaintain',
            component: PolicyList,
            meta: { title: '保单维护', permission: 'POLICY_MAINTAIN', policyMode: 'maintain' }
          },

          {
            path: 'audit',
            name: 'PolicyAudit',
            component: () => import('@/views/policy/PolicyChanges.vue'),
            meta: { title: '保单审核', permission: 'POLICY_REVIEW', reviewPolicyChanges: true }
          },

          {
            path: 'my-changes',
            name: 'MyPolicyChanges',
            component: () => import('@/views/policy/PolicyChanges.vue'),
            meta: { title: '保单变更记录', permission: 'POLICY_MAINTAIN', hidden: true }
          },

          {
            path: 'transfer',
            name: 'PolicyTransfer',
            component: () => import('@/views/policy/PolicyTransfer.vue'),
            meta: { title: '保单导入与导出', permission: ['POLICY_IMPORT','POLICY_EXPORT'] }
          },
          {
            path: 'partner-transfer',
            alias: 'partner-bindings',
            name: 'PartnerPolicyBindings',
            component: () => import('@/views/policy/PartnerPolicyTransfer.vue'),
            meta: { title: '合作保单传递', permission: ['POLICY_PARTNER_BIND', 'POLICY_PARTNER_EXPORT'] }
          },

          {
            path: 'operation-log',
            name: 'PolicyOperationLog',
            component: () => import('@/views/policy/PolicyOperationLog.vue'),
            meta: {
              permission: 'POLICY_LOG',
              title: '保单操作记录'
            }
          },

          // 保单详情，不显示左侧菜单
          {
            path: 'detail/:id',
            name: 'PolicyDetail',
            component: PolicyDetail,
            meta: {
              permission: ['POLICY_VIEW','POLICY_MAINTAIN'],
              title: '保单详情',
              hidden: true
            }
          }
        ]
      },


      // ============================
      // 项目管理
      // ============================
      {
        path: 'project',
        name: 'project',

        children: [
          { path: 'insurers', name: 'InsuranceCompanyList', component: () => import('@/views/project/InsuranceCompanyList.vue'), meta: {
              permission: 'INSURER_VIEW',
              title: '保险公司管理' } },
          { path: 'insurer/:id?', name: 'InsuranceCompanyDetail', component: () => import('@/views/project/InsuranceCompanyDetail.vue'), meta: {
              permission: 'INSURER_VIEW',
              title: '保险公司详情', hidden: true } },

          {
            path: 'list',
            name: 'ProjectList',
            component: ProjectList,
            meta: {
              permission: 'PROJECT_VIEW',
              title: '项目列表'
            }
          },

          {
            path: 'config/:id?',
            name: 'ProjectConfig',
            component: ProjectConfig,
            meta: {
              permission: 'PROJECT_VIEW',
              title: '项目资料'
            }
          }
        ]
      },


      // ============================
      // 平台管理
      // ============================
      {
        path: 'platform',
        name: 'platform',

        children: [
          {
            path: 'ui',
            name: 'UserPages',
            component: () => import('@/views/ui/UserPages.vue'),
            meta: { title: '用户端页面', permission: 'UI_PAGES' }
          },
          {
            path: 'ui-images',
            name: 'UiImages',
            component: () => import('@/views/ui/UiImages.vue'),
            meta: { title: '素材管理', permission: 'UI_ASSETS' }
          },

          {
            path: 'operation-log',
            name: 'OperationLog',
            component: () => import('@/views/platform/OperationLog.vue'),
            meta: {
              permission: 'PLATFORM_LOG',
              title: '平台操作日志' }
          },
          {
            path: 'list',
            name: 'PlatformList',
            component: PlatformList,
            meta: {
              permission: 'PLATFORM_VIEW',
              title: '平台列表'
            }
          },

          {
            path: 'role',
            name: 'RoleList',
            component: RoleList,
            meta: {
              permission: 'PLATFORM_ROLES',
              title: '角色管理'
            }
          },

          {
            path: 'permission',
            name: 'PermissionList',
            component: PermissionList,
            meta: {
              title: '权限管理',
              permission: 'superAdmin'
            }
          }
        ]
      },


      // ============================
      // 用户中心
      // ============================
      {
        path: 'user',
        name: 'user',

        children: [

          {
            path: 'list',
            name: 'UserList',
            component: UserList,
            meta: {
              permission: 'USER_VIEW',
              title: '用户列表'
            }
          },

          {
            path: 'detail/:id?',
            name: 'UserDetail',
            component: UserDetail,
            meta: {
              permission: 'USER_VIEW',
              title: '用户详情',
              hidden: true
            }
          },

          {
            path: 'profile',
            name: 'UserProfile',
            component: () => import('@/views/user/UserProfile.vue'),
            meta: {
              title: '个人信息',
              permission: null
            }
          },

          {
            path: 'password',
            name: 'UserPassword',
            component: () => import('@/views/user/UserPassword.vue'),
            meta: {
              title: '修改密码',
              permission: 'superAdmin'
            }
          }
        ]
      }
    ]
  },


  // ============================
  // 404
  // ============================
  {
    path: '/:pathMatch(.*)*',
    redirect: '/dashboard'
  }
]

const router = createRouter({
  history: createWebHistory(process.env.BASE_URL),
  routes,

  scrollBehavior () {
    return {
      top: 0
    }
  }
})

installAuthGuard(router, authClient, onUnauthorized, '/dashboard')

const menuRoutes = {
  'case': [
    'CaseList',
    'CaseMaintain',
    'PayeeReview',
    'ClaimPush',
    'ClaimImage',
    'CaringClaim'
  ],
  'policy': [
    'PolicyList',
    'PolicyMaintain',
    'PolicyAudit',
    'PolicyTransfer',
    'PartnerPolicyBindings',
    'PolicyOperationLog'
  ],
  'project': [
    'ProjectList',
    'InsuranceCompanyList'
  ],
  'platform': [
    'PlatformList',
    'RoleList',
    'PermissionList',
    'UserPages',
    'UiImages',
    'OperationLog'
  ],
  'user': [
    'UserList'
  ]
}

function firstAllowed(names) {
  const name = names.find(candidate => canAccess(router.resolve({ name: candidate }).meta.permission))
  return { name: name || 'NoAccess' }
}

router.beforeEach(to => {
  if (Object.prototype.hasOwnProperty.call(menuRoutes, to.name)) return firstAllowed(menuRoutes[to.name])
  if (to.name === 'ProjectConfig' && !to.params.id && !canAccess('PROJECT_EDIT')) return { name: 'NoAccess' }
  if (to.name === 'InsuranceCompanyDetail' && !to.params.id && !canAccess('INSURER_EDIT')) return { name: 'NoAccess' }
  if (canAccess(to.meta.permission)) return true
  if (to.name !== 'Dashboard') return { name: 'NoAccess' }
  return firstAllowed(Object.values(menuRoutes).flat())
})

export default router
