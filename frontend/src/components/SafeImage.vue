<script setup lang="ts">
/**
 * 图片统一渲染组件：src 为空或加载失败（如 seed.sql 占位的 /uploads/seed/*.jpg 本地暂无文件）时
 * 自动回退到本地占位图，避免满屏破图（GDD §0.4 封面缺失显示占位图）。
 */
import { ref, watch } from 'vue'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

const props = withDefaults(
  defineProps<{
    src?: string | null
    alt?: string
    fallback?: string
    round?: boolean
  }>(),
  { alt: '', fallback: coverPlaceholder, round: false },
)

const current = ref(props.src || props.fallback)

watch(
  () => props.src,
  (value) => {
    current.value = value || props.fallback
  },
)

function onError() {
  if (current.value !== props.fallback) {
    current.value = props.fallback
  }
}
</script>

<template>
  <img
    class="safe-image"
    :class="{ round }"
    :src="current"
    :alt="alt"
    loading="lazy"
    @error="onError"
  />
</template>

<style scoped>
.safe-image {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  background: #eef3f9;
}
.safe-image.round {
  border-radius: 50%;
}
</style>