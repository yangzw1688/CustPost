<template>
  <div class="admin-layout">

    <button v-if="isCompact && mobileMenuOpen" class="mobile-menu-scrim" type="button"
        aria-label="关闭导航菜单" tabindex="-1" @click="closeMobileMenu" />
    <!-- ================= 左侧菜单 ================= -->
    <aside
        id="admin-navigation"
        class="sidebar"
        aria-label="管理端导航"
        :class="{ 'sidebar-collapsed': !isCompact && isCollapse, 'sidebar-open': isCompact && mobileMenuOpen }"
        :inert="isCompact && !mobileMenuOpen"
    >

      <!-- Logo -->
      <div class="logo-wrapper">
        <div class="logo-icon">
          <span>创</span>
        </div>

        <transition name="fade">
          <span v-if="isCompact || !isCollapse" class="logo-title">
            创新支付健康管理平台
          </span>
        </transition>
        <button v-if="isCompact" ref="mobileCloseButton" class="mobile-close-button" type="button"
            aria-label="收起导航菜单" @click="closeMobileMenu"><el-icon :size="19"><Close /></el-icon></button>
      </div>

      <!-- 菜单 -->
      <el-menu
          ref="navigationMenu"
          :default-active="activeMenu"
          :default-openeds="activeMenuGroups"
          :unique-opened="true"
          @open="handleMenuOpen"
          router
          class="side-menu"
      >

        <!-- 数据统计 -->
        <el-menu-item v-if="canOpen('/dashboard')" index="/dashboard">
          <el-icon>
            <DataAnalysis />
          </el-icon>
          <template #title>
            <span>数据统计</span>
          </template>
        </el-menu-item>


        <!-- 案件管理 -->
        <el-sub-menu v-if="hasMenu('case')" index="case">
          <template #title>
            <el-icon>
              <Document />
            </el-icon>
            <span>案件管理</span>
          </template>

          <el-menu-item v-if="canOpen('/case/list')" index="/case/list">
            案件列表
          </el-menu-item>

          <el-menu-item v-if="canOpen('/case/query')" index="/case/query">
            综合查询
          </el-menu-item>

          <el-menu-item v-if="canOpen('/case/maintain')" index="/case/maintain">
            案件维护
          </el-menu-item>

          <el-menu-item v-if="canOpen('/case/payee-review')" index="/case/payee-review">
            领款人审核
          </el-menu-item>

          <el-menu-item v-if="canOpen('/case/claim-push')" index="/case/claim-push">
            赔案推送
          </el-menu-item>

          <el-menu-item v-if="canOpen('/case/claim-image')" index="/case/claim-image">
            理赔影像
          </el-menu-item>

          <el-menu-item v-if="canOpen('/case/caring-claim')" index="/case/caring-claim">
            理赔
          </el-menu-item>
          <el-menu-item v-if="canOpen('/case/settlement')" index="/case/settlement">
            赔付账单核对
          </el-menu-item>

          <!-- 案件详情保留在路由中，但不显示在左侧导航 -->
        </el-sub-menu>



        <!-- 保单管理 -->
        <el-sub-menu v-if="hasMenu('policy')" index="policy">
          <template #title>
            <el-icon><Document /></el-icon>
            <span>保单管理</span>
          </template>

          <el-menu-item v-if="canOpen('/policy/list')" index="/policy/list">
            保单列表
          </el-menu-item>
          <el-menu-item v-if="canOpen('/policy/query')" index="/policy/query">保单查询</el-menu-item>
          <el-menu-item v-if="canOpen('/policy/maintain')" index="/policy/maintain">保单维护</el-menu-item>
          <el-menu-item v-if="canOpen('/policy/audit')" index="/policy/audit">保单审核</el-menu-item>

          <el-menu-item v-if="canOpen('/policy/transfer')" index="/policy/transfer">
            保单导入与导出
          </el-menu-item>
          <el-menu-item v-if="canOpen('/policy/partner-transfer')" index="/policy/partner-transfer">
            合作保单传递
          </el-menu-item>

          <el-menu-item v-if="canOpen('/policy/operation-log')" index="/policy/operation-log">
            保单操作记录
          </el-menu-item>
        </el-sub-menu>


        <!-- 项目管理 -->
        <el-sub-menu v-if="hasMenu('project')" index="project">
          <template #title>
            <el-icon>
              <Folder />
            </el-icon>
            <span>项目管理</span>
          </template>

          <el-menu-item v-if="canOpen('/project/list')" index="/project/list">
            项目列表
          </el-menu-item>

          <el-menu-item v-if="canOpen('/project/insurers')" index="/project/insurers">
            保险公司管理
          </el-menu-item>
        </el-sub-menu>

        <!-- 平台管理 -->
        <el-sub-menu v-if="hasMenu('platform')" index="platform">
          <template #title>
            <el-icon>
              <Setting />
            </el-icon>
            <span>平台管理</span>
          </template>

          <el-menu-item v-if="canOpen('/platform/list')" index="/platform/list">
            平台列表
          </el-menu-item>

          <el-menu-item v-if="canOpen('/platform/role')" index="/platform/role">
            角色管理
          </el-menu-item>

          <el-menu-item v-if="canOpen('/platform/permission')" index="/platform/permission">
            权限管理
          </el-menu-item>
          <el-menu-item v-if="canOpen('/platform/ui')" index="/platform/ui">用户端页面</el-menu-item>
          <el-menu-item v-if="canOpen('/platform/ui-images')" index="/platform/ui-images">素材管理</el-menu-item>
          <el-menu-item v-if="canOpen('/platform/operation-log')" index="/platform/operation-log">平台操作日志</el-menu-item>
        </el-sub-menu>

        <!-- 用户中心 -->
        <el-sub-menu v-if="hasMenu('user')" index="user">
          <template #title>
            <el-icon>
              <User />
            </el-icon>
            <span>用户中心</span>
          </template>

          <el-menu-item v-if="canOpen('/user/list')" index="/user/list">
            用户列表
          </el-menu-item>

        </el-sub-menu>

      </el-menu>

      <!-- 底部版本信息 -->
      <div v-if="!isCollapse" class="sidebar-footer">
        健康服务管理平台
        <span>v1.0.0</span>
      </div>

    </aside>


    <!-- ================= 右侧主体 ================= -->
    <section class="main-container">

      <!-- 顶部 Header -->
      <header class="header">

        <!-- 左侧 -->
        <div class="header-left">

          <!-- 折叠菜单 -->
          <button
              type="button"
              ref="navigationToggle"
              class="collapse-button"
              aria-controls="admin-navigation"
              :aria-label="navigationExpanded ? '收起导航菜单' : '展开导航菜单'"
              :aria-expanded="navigationExpanded"
              @click="toggleCollapse"
          >
            <el-icon :size="20">
              <Expand v-if="!navigationExpanded" />
              <Fold v-else />
            </el-icon>
          </button>

          <!-- 面包屑 -->
          <el-breadcrumb separator="/">
            <el-breadcrumb-item>
              管理后台
            </el-breadcrumb-item>

            <el-breadcrumb-item>
              {{ currentTitle }}
            </el-breadcrumb-item>
          </el-breadcrumb>

        </div>


        <!-- 右侧 -->
        <div class="header-right">

          <AdminTasks ref="adminTasks" />

          <!-- 用户 -->
          <el-dropdown
              trigger="click"
              @command="handleCommand"
          >

            <div class="user-info">

              <el-avatar :size="34">
                管
              </el-avatar>

              <div class="user-detail">
                <span class="username">
                  {{ accountPhone }}
                </span>

                <span class="user-role">
                  {{ accountRole }}
                </span>
              </div>

              <el-icon class="arrow">
                <ArrowDown />
              </el-icon>

            </div>

            <template #dropdown>

              <el-dropdown-menu>

                <el-dropdown-item command="profile">
                  <el-icon>
                    <User />
                  </el-icon>
                  个人信息
                </el-dropdown-item>

                <el-dropdown-item v-if="canAccess('superAdmin')" command="password">
                  <el-icon>
                    <Lock />
                  </el-icon>
                  修改密码
                </el-dropdown-item>

                <el-dropdown-item divided command="logout">
                  <el-icon>
                    <SwitchButton />
                  </el-icon>
                  退出登录
                </el-dropdown-item>

              </el-dropdown-menu>

            </template>

          </el-dropdown>

        </div>

      </header>


      <!-- ================= 页面内容 ================= -->
      <main class="content">

        <router-view />

      </main>

    </section>

  </div>
</template>


<script>
import AdminTasks from '@/components/AdminTasks.vue'
import { auth, authClient, logout } from '@/utils/auth'
import { maskPhone } from '@/utils/format'
import { adminRoleLabel, canAccess } from '@/utils/permissions'
import {
  DataAnalysis,
  Document,
  Folder,
  Setting,
  User,
  Expand,
  Fold,
  ArrowDown,
  Lock,
  Close,
  SwitchButton
} from '@element-plus/icons-vue'

export default {
  name: 'AdminLayout',

  components: {
    AdminTasks,
    DataAnalysis,
    Document,
    Folder,
    Setting,
    User,
    Expand,
    Fold,
    ArrowDown,
    Lock,
    Close,
    SwitchButton
  },

  data() {
    return {
      dashboardFilters: { dates: null, chartType: 'bar' },
      isCollapse: false,
      isCompact: false,
      mobileMenuOpen: false,
      viewportQuery: null
    }
  },

  provide() {
    return {
      dashboardFilters: this.dashboardFilters,
      refreshAdminTasks: () => this.$refs.adminTasks?.load()
    }
  },

  mounted() {
    this.viewportQuery = window.matchMedia('(max-width: 768px)')
    this.updateViewport()
    this.viewportQuery.addEventListener('change', this.updateViewport)
    window.addEventListener('keydown', this.handleNavigationKey)
    window.addEventListener('focus', this.refreshPermissions)
  },

  beforeUnmount() {
    this.viewportQuery?.removeEventListener('change', this.updateViewport)
    window.removeEventListener('keydown', this.handleNavigationKey)
    window.removeEventListener('focus', this.refreshPermissions)
  },

  watch: {
    '$route.path'() {
      if (this.mobileMenuOpen) this.closeMobileMenu()
      this.$nextTick(() => {
        const group = this.activeMenuGroups[0]
        if (group) this.$refs.navigationMenu?.open(group)
      })
    },
    isCollapse(value) {
      if (value) this.$nextTick(() => {
        for (const group of ['case', 'policy', 'project', 'platform', 'user']) this.$refs.navigationMenu?.close(group)
      })
    }
  },

  computed: {
    accountPhone() { return maskPhone(auth.user?.phone) },
    accountRole() { return adminRoleLabel(auth.user) },
    navigationExpanded() {
      return this.isCompact ? this.mobileMenuOpen : !this.isCollapse
    },
    // 始终使用纵向内联菜单；只收窄侧栏，不启用会弹出子菜单的 collapse 模式。
    activeMenuGroups() {
      const group = this.$route.path.split('/')[1]
      return ['case', 'policy', 'project', 'platform', 'user'].includes(group) ? [group] : []
    },

    /**
     * 当前菜单
     */
    activeMenu() {
      const path = this.$route.path
      return path.startsWith('/case/detail/') ? '/case/list'
          : path.startsWith('/policy/detail/') ? '/policy/list'
          : path === '/policy/my-changes' ? '/policy/maintain'
          : path.startsWith('/user/detail/') || path === '/user/detail' ? '/user/list'
          : path.startsWith('/project/insurer/') || path === '/project/insurer' ? '/project/insurers'
          : path.startsWith('/project/config') ? '/project/list' : path
    },

    /**
     * 当前页面标题
     */
    currentTitle() {
      return this.$route.meta.title || '数据统计'
    }
  },

  methods: {
    canAccess,
    canOpen(path) {
      return canAccess(this.$router.resolve(path).meta.permission)
    },
    hasMenu(group) {
      return this.$router.getRoutes().some(route => route.path.startsWith('/' + group + '/')
        && !route.meta.hidden && route.meta.permission && !['ProjectConfig', 'UserProfile', 'UserPassword'].includes(route.name)
        && canAccess(route.meta.permission))
    },
    updateViewport() {
      this.isCompact = this.viewportQuery.matches
      this.mobileMenuOpen = false
    },
    closeMobileMenu() {
      this.mobileMenuOpen = false
      this.$nextTick(() => this.$refs.navigationToggle?.focus())
    },
    handleNavigationKey(event) {
      if (event.key === 'Escape' && this.mobileMenuOpen) this.closeMobileMenu()
    },
    async refreshPermissions() {
      try {
        const loggedIn = await authClient.currentUser()
        const route = this.$route
        if (!loggedIn) this.$router.replace({ name: 'Login', query: { redirect: route.fullPath } })
        else if (!canAccess(route.meta.permission)) this.$router.replace({ name: 'NoAccess' })
      } catch {
        // 保留当前页面，下一次导航或请求时继续由服务端校验。
      }
    },
    handleMenuOpen() {
      if (!this.isCompact) this.isCollapse = false
    },

    /**
     * 折叠菜单
     */
    toggleCollapse() {
      if (!this.isCompact) {
        this.isCollapse = !this.isCollapse
        return
      }
      if (this.mobileMenuOpen) this.closeMobileMenu()
      else {
        this.mobileMenuOpen = true
        this.$nextTick(() => this.$refs.mobileCloseButton?.focus())
      }
    },

    /**
     * 用户菜单
     */
    handleCommand(command) {

      switch (command) {

        case 'profile':

          this.$router.push('/user/profile')
          break

        case 'password':

          this.$router.push('/user/password')
          break

        case 'logout':

          this.handleLogout()
          break

      }
    },

    /**
     * 退出登录
     */
    handleLogout() {

      this.$confirm(
          '确定要退出当前账号吗？',
          '退出登录',
          {
            confirmButtonText: '确定',
            cancelButtonText: '取消',
            type: 'warning'
          }
      )
          .then(async () => {

            await logout()

            this.$router.replace('/login')

          })
          .catch(error => {
            if (error !== 'cancel' && error !== 'close') this.$message.error(error.message || '退出失败，请重试')
          })
    }

  }
}
</script>


<style scoped lang="scss">

/* ==============================
   整体布局
============================== */

.admin-layout {
  width: 100%;
  height: 100vh;
  display: flex;
  overflow: hidden;
  background: var(--hc-canvas);
}


/* ==============================
   左侧菜单
============================== */

.sidebar {
  width: 230px;
  height: 100vh;
  flex-shrink: 0;

  display: flex;
  flex-direction: column;

  background: var(--hc-surface);
  color: var(--hc-ink);

  transition: width 0.3s;

  border-inline-end: 1px solid var(--hc-border);
  box-shadow: 2px 0 8px #29446a0c;
}

.sidebar-collapsed {
  width: 64px;
}

.sidebar-collapsed :deep(.el-sub-menu__title > span),
.sidebar-collapsed :deep(.el-menu-item > span),
.sidebar-collapsed :deep(.el-sub-menu__icon-arrow),
.sidebar-collapsed :deep(.el-sub-menu > .el-menu) { display: none; }


/* Logo */

.logo-wrapper {
  height: 64px;

  display: flex;
  align-items: center;

  padding: 0 18px;

  box-sizing: border-box;

  border-bottom: 1px solid var(--hc-border);

  overflow: hidden;
}

.logo-icon {
  width: 34px;
  height: 34px;

  flex-shrink: 0;

  display: flex;
  align-items: center;
  justify-content: center;

  border-radius: 8px;

  background: var(--hc-brand-gradient);
  color: white;

  font-size: 17px;
  font-weight: bold;
}

.logo-title {
  margin-left: 12px;

  white-space: nowrap;

  font-size: 16px;
  font-weight: 600;
}


/* 菜单 */

.side-menu {
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: thin;
  scrollbar-color: var(--el-color-primary-light-8) transparent;
}

.side-menu,
.side-menu :deep(.el-menu) {
  --el-menu-bg-color: var(--hc-surface);
  --el-menu-text-color: var(--hc-secondary);
  --el-menu-active-color: var(--hc-primary-strong);
  --el-menu-hover-bg-color: var(--hc-primary-soft);
  border-right: none;
}

.side-menu :deep(.el-menu-item),
.side-menu :deep(.el-sub-menu__title) {
  height: 52px;
  line-height: 52px;
  font-size: 13px;
}

.side-menu :deep(.el-sub-menu .el-menu) {
  --el-menu-bg-color: var(--hc-page);
}

.side-menu :deep(.el-menu-item.is-active) {
  background: var(--hc-primary-soft);
  box-shadow: inset 3px 0 var(--hc-primary);
  font-weight: 600;
}

.side-menu :deep(.el-sub-menu .el-menu-item) {
  min-width: 230px;
}

.side-menu :deep(.el-sub-menu.is-active > .el-sub-menu__title) {
  color: var(--hc-primary-strong);
  font-weight: 600;
}


/* 底部 */

.sidebar-footer {
  padding: 15px;

  text-align: center;

  font-size: 11px;

  color: var(--hc-secondary);

  border-top: 1px solid var(--hc-border);
}

.sidebar-footer span {
  display: block;

  margin-top: 4px;
}


/* ==============================
   右侧主体
============================== */

.main-container {
  flex: 1;

  min-width: 0;

  display: flex;
  flex-direction: column;
}


/* ==============================
   Header
============================== */

.header {
  height: 64px;
  flex-shrink: 0;

  display: flex;
  align-items: center;
  justify-content: space-between;

  padding: 0 24px;

  background: var(--hc-surface);

  border-bottom: 1px solid var(--hc-border);

  box-sizing: border-box;
}


/* Header 左侧 */

.header-left {
  display: flex;
  align-items: center;

  gap: 20px;
}

.collapse-button {
  width: 32px;
  height: 32px;

  display: flex;
  align-items: center;
  justify-content: center;

  border-radius: 6px;

  cursor: pointer;

  color: var(--hc-secondary);
}

.collapse-button:hover {
  background: var(--hc-primary-soft);
  color: var(--hc-primary-strong);
}


/* Header 右侧 */

.header-right {
  display: flex;
  align-items: center;

  gap: 22px;
}

.header-action {
  display: flex;
  align-items: center;

  cursor: pointer;

  color: var(--hc-secondary);
}


/* 用户 */

.user-info {
  display: flex;
  align-items: center;

  cursor: pointer;

  user-select: none;
}

.user-detail {
  margin-left: 10px;

  display: flex;
  flex-direction: column;
}

.username {
  font-size: 14px;
  color: var(--hc-ink);
}

.user-role {
  margin-top: 3px;

  font-size: 11px;
  color: var(--hc-secondary);
}

.arrow {
  margin-left: 8px;

  color: var(--hc-secondary);
}


/* ==============================
   内容区域
============================== */

.content {
  flex: 1;

  overflow-y: auto;

  padding: 20px;

  box-sizing: border-box;

  background: var(--hc-canvas);
}


/* ==============================
   动画
============================== */

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.2s;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}


/* ==============================
   响应式
============================== */

@media screen and (max-width: 768px) {

  .admin-layout { height: 100dvh; }
  .sidebar {
    position: fixed;
    inset: 0 auto 0 0;
    z-index: 1000;
    width: min(286px, calc(100vw - 40px));
    height: 100dvh;
    visibility: hidden;
    pointer-events: none;
    transform: translateX(-100%);
    transition: transform .2s ease, visibility .2s;
  }
  .sidebar.sidebar-open {
    visibility: visible;
    pointer-events: auto;
    transform: translateX(0);
  }
  .mobile-menu-scrim {
    position: fixed;
    inset: 0;
    z-index: 999;
    display: block;
    width: 100%;
    border: 0;
    background: #172b4d80;
  }
  .mobile-close-button {
    display: inline-grid;
    flex: 0 0 32px;
    place-items: center;
    width: 32px;
    height: 32px;
    margin-left: auto;
    padding: 0;
    border: 0;
    border-radius: 5px;
    background: transparent;
    color: var(--hc-secondary);
    cursor: pointer;
  }
  .mobile-close-button:hover { background: var(--hc-primary-soft); color: var(--hc-primary-strong); }
  .mobile-close-button:focus-visible { outline: 2px solid var(--hc-focus); }
  .logo-title { min-width: 0; overflow: hidden; text-overflow: ellipsis; }
  .header-left { min-width: 0; gap: 9px; }
  .header-left :deep(.el-breadcrumb) { display: flex; align-items: center; }
  .header-left :deep(.el-breadcrumb__inner) { white-space: nowrap; }

  .sidebar-footer {
    display: none;
  }

  .user-detail {
    display: none;
  }

  .header {
    padding: 0 12px;
  }

  .content {
    padding: 12px;
  }

}


.logo-title { font-size: 13px; letter-spacing: .3px; }
.logo-icon { border-radius: 10px; box-shadow: 0 4px 10px var(--hc-brand-shadow); }
.collapse-button, .header-action { border: 0; padding: 0; font: inherit; background: transparent; }
.collapse-button:focus-visible, .header-action:focus-visible { outline: 3px solid var(--hc-focus); outline-offset: 4px; }
.header { box-shadow: 0 1px 4px #29446a08; }
.user-info :deep(.el-avatar) { background: var(--hc-primary-soft); color: var(--hc-primary-strong); }
</style>
