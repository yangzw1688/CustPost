<template>
  <section class="supplement">
    <h2>补件要求</h2>
    <p class="requirement">{{ record.processRemark }}</p>
    <p v-if="sent" role="status">材料已提交，等待审核。</p>
    <form v-else @submit.prevent="submit">
      <p>支持 PDF、JPG、PNG、GIF、WebP，每次最多 {{ MAX_CASE_FILES }} 份，每份不超过 10 MB。</p>
      <ul v-if="images.length">
        <li v-for="(image, index) in images" :key="image.id">
          <a :href="image.url" target="_blank" rel="noopener noreferrer">{{ image.file.name }}</a>
          <el-button type="danger" text :disabled="saving" @click="remove(index)">移除</el-button>
        </li>
      </ul>
      <p v-if="error" role="alert">{{ error }}</p>
      <input ref="picker" hidden multiple type="file" accept="application/pdf,.pdf,image/jpeg,image/png,image/webp,image/gif"
        aria-label="选择补充材料" @change="selectFiles" />
      <div class="actions">
        <el-button :disabled="saving || images.length >= MAX_CASE_FILES" @click="picker.click()">添加材料</el-button>
        <el-button type="primary" native-type="submit" :loading="saving" :disabled="!images.length">提交补件</el-button>
      </div>
    </form>
  </section>
</template>

<script setup>
/* global defineProps, defineEmits */
import { ref, onBeforeUnmount } from 'vue'
import { MAX_CASE_FILES, appendCaseFiles } from '@shared/files/case-files.mjs'
import request from '@/utils/request'

const props = defineProps({ record: { type: Object, required: true } })
const emit = defineEmits(['submitted'])
const images = ref([])
const picker = ref(null)
const error = ref('')
const saving = ref(false)
const sent = ref(false)
const controller = new AbortController()

function selectFiles(event) {
  if (saving.value) return
  error.value = appendCaseFiles(images.value, event.target.files)
  event.target.value = ''
}

function remove(index) {
  URL.revokeObjectURL(images.value[index].url)
  images.value.splice(index, 1)
  error.value = ''
}

async function submit() {
  if (saving.value || sent.value || !images.value.length) return
  saving.value = true
  error.value = ''
  const body = new FormData()
  body.append('supplementId', props.record.supplementId)
  images.value.forEach(item => body.append('files', item.file))
  try {
    await request.post('/api/service-record/' + props.record.id + '/supplement', body,
      { signal: controller.signal, timeout: 120000 })
    if (controller.signal.aborted) return
    sent.value = true
    emit('submitted')
  } catch (failure) {
    error.value = failure.response?.data?.message || failure.message || '补件提交失败，请重试'
  } finally {
    saving.value = false
  }
}

onBeforeUnmount(() => {
  controller.abort()
  images.value.forEach(item => URL.revokeObjectURL(item.url))
})
</script>

<style scoped>
.supplement { background: white; border-radius: 13px; padding: 16px; margin-bottom: 14px; }
h2 { margin: 0; font-size: 16px; }
p { font-size: 13px; line-height: 1.65; color: var(--hc-secondary); }
.requirement { white-space: pre-wrap; overflow-wrap: anywhere; color: var(--hc-ink); }
ul { padding: 0; list-style: none; }
li, .actions { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
a { overflow-wrap: anywhere; font-size: 14px; color: var(--hc-primary); }
.actions .el-button { flex: 1; margin: 0; min-height: 42px; }
[role="alert"] { color: var(--el-color-danger); }
</style>
