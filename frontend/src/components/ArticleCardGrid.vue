<script setup lang="ts">
import { useRouter } from 'vue-router'
import type { ArticleCard } from '@/api/article'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

defineProps<{ records: ArticleCard[] }>()

const router = useRouter()

function openArticle(id: number) {
  router.push(`/article/${id}`)
}
</script>

<template>
  <div class="cards">
    <article v-for="card in records" :key="card.id" class="card" @click="openArticle(card.id)">
      <div class="cover">
        <img :src="card.coverImg || coverPlaceholder" :alt="card.title" />
      </div>
      <div class="card-body">
        <h3 class="card-title">{{ card.title }}</h3>
        <p class="author">{{ card.authorNickname }} · {{ card.createTime }}</p>
        <p class="summary">
          <span v-if="card.days !== null">{{ card.days }} 天</span>
          <span v-if="card.cost !== null">人均 ¥{{ card.cost }}</span>
        </p>
        <p class="counts">
          <span>浏览 {{ card.viewCount }}</span>
          <span>赞 {{ card.likeCount }}</span>
          <span>藏 {{ card.collectCount }}</span>
          <span>评 {{ card.commentCount }}</span>
        </p>
      </div>
    </article>
  </div>
</template>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(250px, 1fr));
  gap: 20px;
}
.card {
  background: #fff;
  border-radius: 10px;
  overflow: hidden;
  cursor: pointer;
  transition: transform 0.2s, box-shadow 0.2s;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
}
.card:hover {
  transform: translateY(-3px);
  box-shadow: 0 10px 24px rgba(64, 158, 255, 0.18);
}
.cover {
  height: 150px;
  background: #eff6ff;
}
.cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.card-body {
  padding: 14px 16px 16px;
}
.card-title {
  margin: 0 0 8px;
  font-size: 16px;
  color: #303133;
  line-height: 1.4;
}
.author,
.summary,
.counts {
  margin: 6px 0 0;
  font-size: 12px;
  color: #909399;
}
.summary {
  color: #606266;
  display: flex;
  gap: 12px;
}
.counts {
  display: flex;
  gap: 12px;
}
</style>
