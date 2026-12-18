<template>
  <figure class="trend-figure">
    <figcaption>
      <span>{{ title }}</span>
      <strong>{{ total.toLocaleString('zh-CN') }} <small>件</small></strong>
    </figcaption>
    <div ref="plot" class="trend-plot" :tabindex="scrollable ? 0 : undefined">
      <canvas v-show="kind !== 'pie' || total > 0" ref="canvas" role="img" :aria-label="description"
        :style="{ minWidth: plotMinWidth }" />
    </div>
    <p v-if="scrollable" class="scroll-hint">左右滚动查看其余日期</p>
    <el-empty v-if="kind === 'pie' && !total" :image-size="64" description="这段时间暂无记录" />
    <ul v-if="legendEntries.length" class="trend-legend" :aria-label="showPieLegend ? '时段占比' : '时段明细'">
      <li v-for="(entry, index) in legendEntries" :key="entry.date">
        <span v-if="showPieLegend" class="swatch" :style="{ backgroundColor: sliceColors[index] }" aria-hidden="true" />
        <span>{{ periodLabel(entry) }}</span>
        <strong>{{ entry.count.toLocaleString('zh-CN') }} 件</strong>
        <span v-if="showPieLegend" class="share">{{ percent.format(entry.count / total) }}</span>
      </li>
    </ul>
  </figure>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  title: { type: String, required: true },
  entries: { type: Array, required: true },
  kind: { type: String, required: true }
})

const canvas = ref(null)
const plot = ref(null)
const scrollable = ref(false)
const sliceColors = ['#1677ff', '#239987', '#7559d9', '#bd7218', '#3780a6', '#b74977', '#61728a']
const percent = new Intl.NumberFormat('zh-CN', { style: 'percent', maximumFractionDigits: 1 })
const compact = new Intl.NumberFormat('zh-CN', { notation: 'compact' })
const total = computed(() => props.entries.reduce((sum, entry) => sum + entry.count, 0))
const grouped = computed(() => props.entries.some(entry => entry.endDate && entry.endDate !== entry.date))
const showPieLegend = computed(() => props.kind === 'pie' && total.value > 0)
const pieEntries = computed(() => {
  const size = Math.ceil(props.entries.length / sliceColors.length)
  if (size <= 1) return props.entries

  const slices = []
  for (let index = 0; index < props.entries.length; index += size) {
    const entries = props.entries.slice(index, index + size)
    const last = entries[entries.length - 1]
    slices.push({
      date: entries[0].date,
      endDate: last.endDate || last.date,
      count: entries.reduce((sum, entry) => sum + entry.count, 0)
    })
  }
  return slices
})
const legendEntries = computed(() => {
  if (props.kind === 'pie') return showPieLegend.value ? pieEntries.value : []
  return grouped.value ? props.entries : []
})
const firstDate = computed(() => props.entries[0].date)
const lastDate = computed(() => {
  const last = props.entries[props.entries.length - 1]
  return last.endDate || last.date
})
const spansYears = computed(() => firstDate.value.slice(0, 4) !== lastDate.value.slice(0, 4))
const plotMinWidth = computed(() => {
  if (props.kind === 'pie') return undefined
  const labelWidth = spansYears.value ? 76 : 36
  return (48 + props.entries.length * labelWidth) + 'px'
})
const step = computed(() => Math.max(1, Math.ceil(Math.max(...props.entries.map(entry => entry.count)) / 4)))
const description = computed(() => {
  const entries = props.kind === 'pie' ? pieEntries.value : props.entries
  return [props.title, ...entries.map(entry => periodLabel(entry, true) + ' ' + entry.count + ' 件')].join('，')
})
let observer

function shortDate(date) {
  return date.slice(5).replace('-', '/')
}

function periodLabel(entry, full = spansYears.value) {
  const label = full ? entry.date : shortDate(entry.date)
  if (!entry.endDate || entry.endDate === entry.date) return label
  return label + ' 至 ' + (full ? entry.endDate : shortDate(entry.endDate))
}

function draw() {
  const element = canvas.value
  if (!element || !plot.value) return
  scrollable.value = element.clientWidth > plot.value.clientWidth
  if (element.clientWidth < 80) return

  const { clientWidth: width, clientHeight: height } = element
  const ratio = window.devicePixelRatio || 1
  element.width = Math.round(width * ratio)
  element.height = Math.round(height * ratio)
  const context = element.getContext('2d')
  if (!context) return
  context.scale(ratio, ratio)

  if (props.kind === 'pie') {
    drawPie(context, width, height)
    return
  }
  const style = getComputedStyle(element)
  context.font = '11px ' + style.fontFamily
  drawCartesian(context, width, height, style)
}

function drawCartesian(context, width, height, style) {
  const left = 38
  const right = width - 10
  const top = 25
  const bottom = height - 30
  const spacing = (right - left) / props.entries.length
  const points = props.entries.map((entry, index) => ({
    x: left + (index + 0.5) * spacing,
    y: bottom - entry.count * (bottom - top) / (step.value * 4),
    ...entry
  }))

  context.textBaseline = 'middle'
  context.textAlign = 'right'
  context.fillStyle = style.getPropertyValue('--hc-secondary').trim()
  context.strokeStyle = style.getPropertyValue('--hc-border').trim()
  for (let tick = 0; tick <= 4; tick++) {
    const y = bottom - tick * (bottom - top) / 4
    context.beginPath()
    context.moveTo(left, y)
    context.lineTo(right, y)
    context.stroke()
    context.fillText(compact.format(tick * step.value), left - 6, y)
  }
  context.textAlign = 'center'
  points.forEach(point => context.fillText(spansYears.value ? point.date : shortDate(point.date), point.x, bottom + 17))

  context.fillStyle = style.color
  context.strokeStyle = style.color
  if (props.kind === 'line') {
    context.lineWidth = 2
    context.beginPath()
    context.moveTo(points[0].x, points[0].y)
    points.slice(1).forEach(point => context.lineTo(point.x, point.y))
    context.stroke()
    points.forEach(point => {
      context.beginPath()
      context.arc(point.x, point.y, 3, 0, Math.PI * 2)
      context.fill()
    })
  } else {
    const barWidth = Math.min(36, spacing * 0.56)
    points.forEach(point => context.fillRect(point.x - barWidth / 2, point.y, barWidth, bottom - point.y))
  }
  points.forEach(point => context.fillText(compact.format(point.count), point.x, point.y - 12))
}

function drawPie(context, width, height) {
  if (!total.value) return
  const radius = Math.min(width / 2, height / 2) - 10
  let angle = -Math.PI / 2
  context.strokeStyle = '#fff'
  context.lineWidth = 1
  pieEntries.value.forEach((entry, index) => {
    if (!entry.count) return
    const end = angle + entry.count / total.value * 2 * Math.PI
    context.fillStyle = sliceColors[index]
    context.beginPath()
    context.moveTo(width / 2, height / 2)
    context.arc(width / 2, height / 2, radius, angle, end)
    context.closePath()
    context.fill()
    context.stroke()
    angle = end
  })
}

onMounted(() => {
  observer = new ResizeObserver(draw)
  observer.observe(plot.value)
  observer.observe(canvas.value)
  draw()
})
onBeforeUnmount(() => observer?.disconnect())
watch(() => [props.entries, props.kind], draw, { flush: 'post' })
</script>

<style scoped>
.trend-figure { min-width: 0; margin: 0; padding: 14px; border: 1px solid var(--management-border); border-radius: 10px; }
figcaption { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; font-weight: 600; }
figcaption strong { color: var(--trend-color, var(--hc-primary)); font-size: 22px; font-variant-numeric: tabular-nums; }
figcaption small { font-size: 12px; font-weight: 400; }
.trend-plot { overflow-x: auto; }
canvas { display: block; width: 100%; height: 200px; color: var(--trend-color, var(--hc-primary)); }
.scroll-hint { margin: 6px 0 0; color: var(--management-muted); font-size: 12px; }
.trend-legend { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(170px, 100%), 1fr)); gap: 6px 12px; list-style: none; margin: 0; padding: 0; }
.trend-legend li { display: flex; flex-wrap: wrap; align-items: center; gap: 4px 6px; font-size: 12px; color: var(--management-muted); }
.trend-legend strong { color: var(--management-ink); }
.swatch { flex: 0 0 8px; height: 8px; border-radius: 2px; }
.share { margin-left: auto; font-variant-numeric: tabular-nums; }
</style>
