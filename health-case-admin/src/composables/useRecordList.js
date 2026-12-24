import { inject, nextTick, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { usePagedList } from './usePagedList'
import { listQuery, readListFilters, readPage, readText } from '@/utils/list-filters'

/** 案件与保单共用地址栏筛选、分页和详情返回时的滚动恢复。 */
export function useRecordList({ routes, fields, statuses, fetchPage, defaultSize = 10, enabled = () => true }) {
  const route = useRoute()
  const router = useRouter()
  const navigation = inject('listNavigation')
  const form = reactive({})
  const size = ref(defaultSize)
  const editing = ref(null)
  const collapsed = ref(false)
  const pageSizes = [10, 15, 20, 50, 100]
  let applied = {}
  const list = usePagedList((page, signal) => fetchPage({ ...applied, page, size: size.value }, signal))

  function filterParams() {
    const { dates, ...filters } = form
    return { ...filters, from: dates?.[0], to: dates?.[1] }
  }

  function restore(query) {
    const { status, from, to } = readListFilters(query, statuses.map(item => item.value))
    applied = { status: route.meta.reviewCases ? '' : status, from, to }
    for (const [name, limit] of Object.entries(fields)) applied[name] = readText(query[name], limit)
    const { from: start, to: end, ...values } = applied
    Object.assign(form, values, { dates: start && end ? [start, end] : null })
    list.page.value = readPage(query.page)
    const requestedSize = readPage(query.size)
    size.value = pageSizes.includes(requestedSize) ? requestedSize : defaultSize
  }

  function navigate(filters, page = 1, newSize = size.value) {
    if (!enabled()) return
    const target = { name: route.name, query: listQuery(filters, page, newSize, defaultSize) }
    if (router.resolve(target).fullPath !== route.fullPath) return router.push(target)
    restore(route.query)
    return list.load()
  }

  function reset() {
    restore({})
    return navigate({})
  }

  onBeforeRouteLeave((to, from) => {
    const container = navigation.container()
    navigation.position = to.name === 'CaseDetail' || to.name === 'PolicyDetail'
      ? { path: from.fullPath, top: container.scrollTop, collapsed: collapsed.value } : null
    container.scrollTop = 0
  })

  watch([() => route.name, () => route.query, enabled], async ([name, query, allowed]) => {
    if (!routes.includes(name)) return
    list.cancel()
    list.clear()
    editing.value = null
    restore(query)
    const saved = navigation.position
    navigation.position = null
    const returning = saved?.path === route.fullPath
    if (returning) collapsed.value = saved.collapsed
    if (!allowed || !await list.load()) return
    await nextTick()
    const container = navigation.container()
    if (container && route.name === name) container.scrollTop = returning ? saved.top : 0
  }, { immediate: true })

  return {
    ...list, form, editing, collapsed, size, pageSizes, filterParams, reset,
    search: () => navigate(filterParams()),
    changePage: page => { if (page !== list.page.value) navigate(applied, page) },
    changeSize: value => { if (value !== size.value) navigate(applied, 1, value) }
  }
}
