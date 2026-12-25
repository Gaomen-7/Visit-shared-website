<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getArticleDetail } from '@/api/article'
import { cancelCollectArticle, cancelLikeArticle, collectArticle, likeArticle } from '@/api/interact'
import { createComment, deleteComment, pageComments } from '@/api/comment'
import { showError, type ApiError } from '@/api/http'
import type { ArticleDetail, CommentItem } from '@/api/types'
import { statusMeta } from '@/constants/articleStatus'
import { needsWithdrawConfirm } from '@/utils/articleForm'
import { useAuthStore } from '@/stores/auth'
import avatarPlaceholder from '@/assets/avatar-placeholder.svg'
import AppHeader from '@/components/AppHeader.vue'
import SafeImage from '@/components/SafeImage.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const articleId = computed(() => Number(route.params.id))
const detail = ref<ArticleDetail | null>(null)
const loading = ref(true)
const notFound = ref(false)
const acting = ref(false)

const approved = computed(() => detail.value?.status === 2)
const previewBanner = computed(() => {
  if (!detail.value || approved.value) return null
  const meta = statusMeta(detail.value.status)
  if (detail.value.status === 1) {
    return `预览视图：当前攻略「${meta.label}」，仅作者本人可见，审核通过前不会公开展示，不计入浏览量。`
  }
  if (needsWithdrawConfirm(detail.value.status)) {
    return `预览视图：当前攻略「${meta.label}」，仅作者本人可见（不计入浏览量）。`
  }
  return `预览视图：当前攻略「${meta.label}」，仅作者本人可见，不计入浏览量。`
})

const comments = ref<CommentItem[]>([])
const commentTotal = ref(0)
const commentPageNum = ref(1)
const commentPageSize = 10
const commentLoading = ref(false)
const commentText = ref('')
const posting = ref(false)

onMounted(() => {
  void loadDetail()
})

watch(
  () => route.params.id,
  () => {
    void loadDetail()
  },
)

async function loadDetail() {
  loading.value = true
  notFound.value = false
  detail.value = null
  comments.value = []
  commentTotal.value = 0
  commentPageNum.value = 1
  if (!Number.isFinite(articleId.value)) {
    notFound.value = true
    loading.value = false
    return
  }
  try {
    detail.value = await getArticleDetail(articleId.value)
    if (detail.value.status === 2) {
      await loadComments(1)
    }
  } catch (e) {
    if ((e as ApiError).status === 404) {
      notFound.value = true
    } else {
      showError(e)
    }
  } finally {
    loading.value = false
  }
}

function goLogin() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}

async function toggleLike() {
  if (!detail.value) return
  if (!auth.isLoggedIn) {
    goLogin()
    return
  }
  if (acting.value) return
  acting.value = true
  try {
    const state = detail.value.liked
      ? await cancelLikeArticle(detail.value.id)
      : await likeArticle(detail.value.id)
    detail.value.liked = state.liked
    detail.value.likeCount = state.likeCount
  } catch (e) {
    showError(e)
    await resyncCounts()
  } finally {
    acting.value = false
  }
}

async function toggleCollect() {
  if (!detail.value) return
  if (!auth.isLoggedIn) {
    goLogin()
    return
  }
  if (acting.value) return
  acting.value = true
  try {
    const state = detail.value.collected
      ? await cancelCollectArticle(detail.value.id)
      : await collectArticle(detail.value.id)
    detail.value.collected = state.collected
    detail.value.collectCount = state.collectCount
  } catch (e) {
    showError(e)
    await resyncCounts()
  } finally {
    acting.value = false
  }
}

/** 互动失败（如并发重复点赞）后回查一次状态与计数，保证界面与库内一致。 */
async function resyncCounts() {
  if (!detail.value) return
  try {
    const fresh = await getArticleDetail(detail.value.id)
    if (detail.value) {
      detail.value.liked = fresh.liked
      detail.value.collected = fresh.collected
      detail.value.likeCount = fresh.likeCount
      detail.value.collectCount = fresh.collectCount
      detail.value.commentCount = fresh.commentCount
    }
  } catch {
    // 回查失败不重复提示：原错误已由拦截器 toast
  }
}

async function loadComments(page: number) {
  commentLoading.value = true
  try {
    const data = await pageComments(articleId.value, { pageNum: page, pageSize: commentPageSize })
    comments.value = data.records
    commentTotal.value = data.total
    commentPageNum.value = page
  } catch (e) {
    showError(e)
  } finally {
    commentLoading.value = false
  }
}

async function submitComment() {
  if (!detail.value) return
  const content = commentText.value.trim()
  if (!content) {
    ElMessage.warning('评论内容不能为空')
    return
  }
  if (Array.from(content).length > 500) {
    ElMessage.warning('评论内容需为 1-500 个字符')
    return
  }
  posting.value = true
  try {
    await createComment(detail.value.id, content)
    commentText.value = ''
    detail.value.commentCount += 1
    ElMessage.success('评论发表成功')
    // 评论按 create_time 正序，新评论在最后一页
    const lastPage = Math.max(1, Math.ceil((commentTotal.value + 1) / commentPageSize))
    await loadComments(lastPage)
  } catch (e) {
    showError(e)
  } finally {
    posting.value = false
  }
}

async function removeComment(comment: CommentItem) {
  try {
    await ElMessageBox.confirm('确定删除这条评论吗？删除后不可恢复。', '删除评论', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteComment(comment.id)
    ElMessage.success('评论已删除')
    if (detail.value) {
      detail.value.commentCount = Math.max(0, detail.value.commentCount - 1)
    }
    const remain = commentTotal.value - 1
    const maxPage = Math.max(1, Math.ceil(remain / commentPageSize))
    await loadComments(Math.min(commentPageNum.value, maxPage))
  } catch (e) {
    showError(e)
  }
}
</script>

<template>
  <div class="page">
    <AppHeader />

    <main v-if="notFound" class="content">
      <el-result icon="warning" title="内容不存在或不可见" sub-title="该攻略可能尚未通过审核、已被下架或已删除">
        <template #extra>
          <el-button type="primary" @click="router.replace('/articles')">去攻略列表看看</el-button>
        </template>
      </el-result>
    </main>

    <main v-else v-loading="loading" class="content">
      <template v-if="detail">
        <el-alert
          v-if="previewBanner"
          class="preview-banner"
          type="warning"
          :closable="false"
          show-icon
          :title="previewBanner"
        >
          <div class="preview-extra">
            <span v-if="detail.rejectReason" class="reason">
              {{ detail.status === 3 ? '驳回理由' : '下架原因' }}：{{ detail.rejectReason }}
            </span>
            <span class="preview-actions">
              <el-button v-if="detail.status !== 1" size="small" type="primary" @click="router.push(`/article/${detail.id}/edit`)">
                编辑攻略
              </el-button>
              <el-button size="small" @click="router.push('/user/profile')">返回个人中心</el-button>
            </span>
          </div>
        </el-alert>

        <article class="article">
          <div class="cover">
            <SafeImage :src="detail.coverImg" :alt="detail.title" />
          </div>
          <div class="head">
            <h1>{{ detail.title }}</h1>
            <div class="meta">
              <span class="author">
                <span class="avatar">
                  <SafeImage :src="detail.authorAvatar" :alt="detail.authorNickname || '作者'" :fallback="avatarPlaceholder" round />
                </span>
                {{ detail.authorNickname || '匿名' }}
              </span>
              <span>发布于 {{ detail.createTime }}</span>
              <span>浏览 {{ detail.viewCount }}</span>
              <el-tag v-if="!approved" size="small" :type="statusMeta(detail.status).type">
                {{ statusMeta(detail.status).label }}
              </el-tag>
            </div>
            <div class="tags">
              <el-tag
                v-if="detail.destinationId"
                class="clickable"
                type="success"
                effect="plain"
                @click="router.push(`/destination/${detail.destinationId}`)"
              >
                {{ detail.destinationName || `目的地 #${detail.destinationId}` }}
              </el-tag>
              <el-tag
                v-for="tag in detail.tags"
                :key="tag.id"
                class="clickable"
                type="info"
                effect="plain"
                @click="router.push({ path: '/articles', query: { tagId: String(tag.id) } })"
              >
                {{ tag.name }}
              </el-tag>
              <span v-if="detail.days !== null" class="trip">{{ detail.days }} 天行程</span>
              <span v-if="detail.cost !== null" class="trip">人均 ¥{{ detail.cost }}</span>
            </div>
          </div>

          <!-- 正文由后端 HtmlSanitizer 白名单过滤后落库并原样返回（FR-ART-01 / FR-ART-04） -->
          <div class="content-html" v-html="detail.content" />

          <div v-if="approved" class="interact">
            <el-button
              :type="detail.liked ? 'primary' : 'default'"
              :disabled="acting"
              round
              @click="toggleLike"
            >
              {{ detail.liked ? '已点赞' : '点赞' }} {{ detail.likeCount }}
            </el-button>
            <el-button
              :type="detail.collected ? 'warning' : 'default'"
              :disabled="acting"
              round
              @click="toggleCollect"
            >
              {{ detail.collected ? '已收藏' : '收藏' }} {{ detail.collectCount }}
            </el-button>
            <span class="interact-hint">评论 {{ detail.commentCount }} 条</span>
          </div>
        </article>

        <section v-if="approved" class="comments">
          <h2>评论（{{ commentTotal }}）</h2>

          <div v-if="auth.isLoggedIn" class="comment-form">
            <el-input
              v-model="commentText"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="写下你的看法（1–500 字，不支持修改，写错可删除后重发）"
            />
            <div class="form-actions">
              <el-button type="primary" :loading="posting" @click="submitComment">发表评论</el-button>
            </div>
          </div>
          <el-alert v-else type="info" :closable="false" show-icon>
            <template #title>
              登录后即可点赞、收藏与评论。
              <el-button link type="primary" @click="goLogin">去登录</el-button>
            </template>
          </el-alert>

          <div v-loading="commentLoading" class="comment-list">
            <div v-for="comment in comments" :key="comment.id" class="comment-item">
              <span class="avatar">
                <SafeImage :src="comment.authorAvatar" :alt="comment.authorNickname || '用户'" :fallback="avatarPlaceholder" round />
              </span>
              <div class="comment-main">
                <div class="comment-head">
                  <strong>{{ comment.authorNickname || '匿名用户' }}</strong>
                  <span class="time">{{ comment.createTime }}</span>
                  <el-button
                    v-if="auth.user?.userId === comment.authorId"
                    link
                    type="danger"
                    size="small"
                    @click="removeComment(comment)"
                  >
                    删除
                  </el-button>
                </div>
                <p class="comment-text">{{ comment.content }}</p>
              </div>
            </div>
            <el-empty v-if="!commentLoading && !comments.length" description="还没有评论，来抢沙发吧" :image-size="70" />
          </div>

          <div v-if="commentTotal > 0" class="pager">
            <el-pagination
              background
              layout="prev, pager, next, total"
              :current-page="commentPageNum"
              :page-size="commentPageSize"
              :total="commentTotal"
              @current-change="loadComments"
            />
          </div>
        </section>
      </template>
    </main>
  </div>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f7fa;
}
.content {
  max-width: 900px;
  margin: 0 auto;
  padding: 24px 24px 56px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-height: 360px;
}
.preview-banner {
  align-items: flex-start;
}
.preview-extra {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: 6px;
}
.reason {
  font-weight: 600;
}
.preview-actions {
  display: inline-flex;
  gap: 4px;
}
.article {
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 12px;
  overflow: hidden;
}
.cover {
  height: 320px;
}
.head {
  padding: 20px 24px 12px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.head h1 {
  margin: 0;
  font-size: 26px;
  color: #303133;
}
.meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
  font-size: 13px;
  color: #909399;
}
.author {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: #606266;
}
.avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
}
.tags {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.clickable {
  cursor: pointer;
}
.trip {
  font-size: 13px;
  color: #606266;
}
.content-html {
  padding: 8px 24px 20px;
  line-height: 1.9;
  font-size: 15px;
  color: #303133;
  word-break: break-word;
}
.content-html :deep(img) {
  max-width: 100%;
  display: block;
  margin: 10px 0;
  border-radius: 6px;
}
.interact {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 24px 22px;
  border-top: 1px solid #f0f2f5;
}
.interact-hint {
  margin-left: auto;
  color: #909399;
  font-size: 13px;
}
.comments {
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 12px;
  padding: 20px 24px 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.comments h2 {
  margin: 0;
  font-size: 18px;
  color: #303133;
}
.form-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}
.comment-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 80px;
}
.comment-item {
  display: flex;
  gap: 12px;
}
.comment-main {
  flex: 1;
  min-width: 0;
}
.comment-head {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: #606266;
}
.comment-head .time {
  color: #909399;
  font-size: 12px;
}
.comment-text {
  margin: 6px 0 0;
  color: #303133;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}
.pager {
  display: flex;
  justify-content: center;
}
</style>