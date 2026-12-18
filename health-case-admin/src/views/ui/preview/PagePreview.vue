<template>
  <SharedPagePreview />
</template>
<script setup>
import { onBeforeMount, onBeforeUnmount } from 'vue'
import SharedPagePreview from '@shared/ui/PagePreview.vue'
import './preview-theme.css'

onBeforeMount(() => document.documentElement.classList.add('mobile-page-preview'))
onBeforeUnmount(() => document.documentElement.classList.remove('mobile-page-preview'))
</script>
