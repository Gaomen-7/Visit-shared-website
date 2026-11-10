<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <div class="not-found">
    <el-result icon="warning" title="404" sub-title="你访问的页面不存在或已被移除">
      <template #extra>
        <p class="path">{{ route.fullPath }}</p>
        <router-link to="/">
          <el-button type="primary">返回首页</el-button>
        </router-link>
      </template>
    </el-result>
  </div>
</template>

<style scoped>
.not-found {
  max-width: 560px;
  margin: 96px auto 0;
  padding: 0 16px;
}
.path {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  word-break: break-all;
  margin-bottom: 16px;
}
</style>
