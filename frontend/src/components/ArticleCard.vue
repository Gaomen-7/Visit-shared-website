<script setup lang="ts">
import { useRouter } from 'vue-router'
import type { ArticleCard } from '@/api/types'
import SafeImage from '@/components/SafeImage.vue'

const props = defineProps<{ article: ArticleCard; showAuthor?: boolean }>()
const router = useRouter()

function open() {
  router.push(`/article/${props.article.id}`)
}
</script>

<template>
  <article class="card" @click="open">
    <div class="cover">
      <SafeImage :src="article.coverImg" :alt="article.title" />
    </div>
    <div class="body">
      <h3 class="title" :title="article.title">{{ article.title }}</h3>
      <div class="meta">
        <span v-if="showAuthor !== false">作者：{{ article.authorNickname || '匿名' }}</span>
        <span v-if="article.days !== null">{{ article.days }} 天</span>
        <span v-if="article.cost !== null">¥{{ article.cost }} / 人</span>
      </div>
      <div class="stats">
        <span>浏览 {{ article.viewCount }}</span>
        <span>点赞 {{ article.likeCount }}</span>
        <span>收藏 {{ article.collectCount }}</span>
        <span>评论 {{ article.commentCount }}</span>
      </div>
    </div>
  </article>
</template>

<style scoped>
.card {
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 10px;
  overflow: hidden;
  cursor: pointer;
  transition: box-shadow 0.2s, transform 0.2s;
  display: flex;
  flex-direction: column;
}
.card:hover {
  box-shadow: 0 6px 20px rgba(64, 158, 255, 0.16);
  transform: translateY(-2px);
}
.cover {
  height: 160px;
  overflow: hidden;
}
.body {
  padding: 12px 14px 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.title {
  margin: 0;
  font-size: 15px;
  color: #303133;
  line-height: 1.4;
  height: 42px;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}
.meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  font-size: 12px;
  color: #909399;
}
.stats {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  font-size: 12px;
  color: #606266;
}
</style>