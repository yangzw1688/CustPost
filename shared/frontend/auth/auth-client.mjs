// 两端统一通过服务端 Session 鉴权，不使用本地存储模拟登录状态。
export const PHONE_PATTERN = /^1[3-9]\d{9}$/
export const CODE_PATTERN = /^\d{6}$/

/** 为指定登录接口组维护会话状态。新登录或退出会让较早的会话查询结果失效。 */
export function createAuthClient(request, state, { basePath = '/api/auth', credentialField = 'code' } = {}) {
  let pending
  let revision = 0
  /** 清除本地会话视图并使现有探测请求失效。 */
  function clearAuth() { revision++; state.user = null }

  /** 合并并发的当前用户查询。服务端返回未登录时清除身份，网络故障继续抛出。 */
  function currentUser() {
    if (!pending) {
      const startedAt = revision
      const task = request.get(`${basePath}/me`, { skipAuthRedirect: true }).then(response => {
        if (startedAt !== revision) return !!state.user
        state.user = response.data.data
        return !!state.user
      }).catch(error => {
        if (error.response?.status !== 401) throw error
        if (startedAt !== revision) return !!state.user
        clearAuth()
        return false
      }).finally(() => { if (pending === task) pending = null })
      pending = task
    }
    return pending
  }
  /** 提交用户验证码或管理员密码，写入当前登录接口返回的用户信息。 */
  async function login(phone, credential, metadata = {}) {
    // 附加审计信息不能覆盖账号与登录凭据。
    const response = await request.post(`${basePath}/login`, { ...metadata, phone, [credentialField]: credential })
    revision++
    pending = null
    state.user = response.data.data
  }
  /** 请求服务端结束会话身份，成功后清除本地状态。 */
  async function logout() {
    await request.post(`${basePath}/logout`)
    clearAuth()
    pending = null
  }
  /** 请求用户端登录验证码，返回服务端提示及适用的冷却时间。 */
  async function sendCode(phone) {
    const response = await request.post('/api/auth/send-code', { phone })
    return response.data.data
  }
  return { currentUser, clearAuth, login, logout, sendCode }
}

/** 仅允许跳回可识别的站内业务路由，其他地址使用默认页面。 */
export function safeRedirect(value, router, fallback = '/') {
  if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//') || value.includes('\\')) return fallback
  const route = router.resolve(value)
  return route.name && !['Login', 'NotFound'].includes(route.name) ? value : fallback
}

/** 为受保护页面校验会话，并在登录失效时保留跳转前的页面地址。 */
export function installAuthGuard(router, client, onUnauthorized, fallback = '/') {
  router.beforeEach(async to => {
    if (to.meta.public === true && to.name !== 'Login') return true
    try {
      const loggedIn = await client.currentUser()
      if (to.name === 'Login') return loggedIn ? safeRedirect(to.query.redirect, router, fallback) : true
      return loggedIn ? true : { name: 'Login', query: { redirect: to.fullPath } }
    } catch (error) {
      return to.name === 'Login' ? true : { name: 'Login', query: { redirect: to.fullPath, reason: 'unavailable' } }
    }
  })
  onUnauthorized(() => {
    client.clearAuth()
    const current = router.currentRoute.value
    if (current.name !== 'Login') router.replace({ name: 'Login', query: { redirect: current.fullPath } })
  })
}
