<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getArticle, type ArticleDetail } from '@/api/article'
import { collectArticle, likeArticle, uncollectArticle, unlikeArticle } from '@/api/interact'
import { useAuthStore } from '@/stores/auth'
import { articleStatusLabel } from '@/constants/article'
import coverPlaceholder from '@/assets/cover-placeholder.svg'
import avatarPlaceholder from '@/assets/avatar-placeholder.svg'
import { createComment, deleteComment, pageComments, type CommentItem } from '@/api/comment'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const detail = ref<ArticleDetail | null>(null)
const loading = ref(false)
const notFound = ref(false)
const errorMessage = ref('内容不存在或不可见')

const previewTitle = computed(() =>
  detail.value ? `预览视图 · ${articleStatusLabel(detail.value.status)}` : '',
)

onMounted(load)

async function load() {
  const id = Number(route.params.id)
  if (!Number.isInteger(id) || id <= 0) {
    notFound.value = true
    return
  }
  loading.value = true
  try {
    detail.value = await getArticle(id)
  } catch (e) {
    errorMessage.value = (e as Error).message || '内容不存在或不可见'
    notFound.value = true
  } finally {
    loading.value = false
  }
  // 详情到手后拉首屏评论（游客同样可读）。预览视图不请求：该攻略对前台不可见，
  // 评论列表本身也按可见性口径返回 404，请求只会制造一条无意义的错误提示（GDD §0.6）。
  if (detail.value && !detail.value.preview) {
    await loadComments()
  }
}

const liking = ref(false)
const collecting = ref(false)

/** 未登录点互动入口 → 提示并带来源路由去登录页（GDD §0.3 回跳机制）。 */
function requireLogin(): boolean {
  if (auth.isLoggedIn) {
    return true
  }
  ElMessage.info('登录后即可参与互动')
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

/**
 * 点赞 / 收藏真动作：按 liked / collected 高亮，点击后就地更新计数与高亮。
 * 400（并发重复点击、目标已不可见）→ 报错后重拉详情对齐服务端状态。
 */
async function toggleLike() {
  const current = detail.value
  if (!current || liking.value || !requireLogin()) {
    return
  }
  const wasLiked = current.liked
  liking.value = true
  try {
    const result = wasLiked ? await unlikeArticle(current.id) : await likeArticle(current.id)
    current.likeCount = result.likeCount
    current.liked = !wasLiked
  } catch (e) {
    ElMessage.error((e as Error).message || '操作失败')
    await load()
  } finally {
    liking.value = false
  }
}

async function toggleCollect() {
  const current = detail.value
  if (!current || collecting.value || !requireLogin()) {
    return
  }
  const wasCollected = current.collected
  collecting.value = true
  try {
    const result = wasCollected
      ? await uncollectArticle(current.id)
      : await collectArticle(current.id)
    current.collectCount = result.collectCount
    current.collected = !wasCollected
  } catch (e) {
    ElMessage.error((e as Error).message || '操作失败')
    await load()
  } finally {
    collecting.value = false
  }
}

// ------------------------------------------------------------------ 评论区

const COMMENT_PAGE_SIZE = 10

const comments = ref<CommentItem[]>([])
const commentTotal = ref(0)
const commentPageNum = ref(1)
const commentLoading = ref(false)
const commentSubmitting = ref(false)
const commentDraft = ref('')

/** 评论列表：读公开档，游客也能看到；已删评论服务端不返回。 */
async function loadComments() {
  const articleId = detail.value?.id
  if (!articleId) {
    return
  }
  commentLoading.value = true
  try {
    const data = await pageComments({
      articleId,
      pageNum: commentPageNum.value,
      pageSize: COMMENT_PAGE_SIZE,
    })
    comments.value = data.records
    commentTotal.value = data.total
    // 计数以服务端 article.comment_count 为准，不拿列表聚合覆盖：当前列表未做额外过滤、
    // 两者恒等，但一旦列表将来加过滤（屏蔽词等）就会分叉。发表 / 删除后就地 ±1 同此口径。
  } catch (e) {
    ElMessage.error((e as Error).message || '评论加载失败')
  } finally {
    commentLoading.value = false
  }
}

/**
 * 发表评论（登录档）：成功后跳回正序最后一页——新评论按 create_time 正序落在末位，刷新即可见。
 */
async function submitComment() {
  const current = detail.value
  if (!current || commentSubmitting.value || !requireLogin()) {
    return
  }
  const content = commentDraft.value.trim()
  if (!content) {
    ElMessage.warning('评论内容不能为空')
    return
  }
  if (content.length > 500) {
    ElMessage.warning('评论内容不能超过 500 个字符')
    return
  }
  commentSubmitting.value = true
  try {
    await createComment({ articleId: current.id, content })
    commentDraft.value = ''
    commentPageNum.value = Math.max(1, Math.ceil((commentTotal.value + 1) / COMMENT_PAGE_SIZE))
    await loadComments()
    ElMessage.success('评论已发表')
  } catch (e) {
    // 400（内容不合法 / 攻略已不可见）与 401（登录失效）都由这里统一提示。
    ElMessage.error((e as Error).message || '评论发表失败')
  } finally {
    commentSubmitting.value = false
  }
}

/** 本人评论就地删除：确认后从列表移除并把评论计数 −1（服务端同事务已减）。 */
async function removeComment(item: CommentItem) {
  if (!requireLogin()) {
    return
  }
  try {
    await ElMessageBox.confirm('确认删除这条评论？删除后不可恢复。', '删除评论', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteComment(item.id)
    if (detail.value) {
      detail.value.commentCount = Math.max(0, detail.value.commentCount - 1)
    }
    ElMessage.success('评论已删除')
    // 删完后当前页可能已空，回退一页再取，保持列表不空窗。
    if (comments.value.length === 1 && commentPageNum.value > 1) {
      commentPageNum.value -= 1
    }
    await loadComments()
  } catch (e) {
    ElMessage.error((e as Error).message || '删除评论失败')
  }
}

function handleCommentPage(page: number) {
  commentPageNum.value = page
  loadComments()
}

/** 点「评论」按钮：登录后把焦点带到评论区输入框，评论的真动作由下方评论区承担。 */
function focusCommentEditor() {
  const editor = document.querySelector<HTMLTextAreaElement>('.comment-editor textarea')
  if (editor) {
    editor.focus()
    editor.scrollIntoView({ behavior: 'smooth', block: 'center' })
    return
  }
  // 未登录时没有输入框，按约定引导登录并带来源路由回跳。
  requireLogin()
}

function logout() {
  auth.clear()
  router.replace('/')
}
</script>

<template>
  <div class="page">
    <header class="header">
      <router-link to="/" class="brand">旅游攻略分享网站</router-link>
      <nav class="nav">
        <router-link to="/">首页</router-link>
        <router-link to="/articles">攻略广场</router-link>
        <template v-if="auth.isLoggedIn">
          <router-link to="/article/new">写攻略</router-link>
          <router-link to="/user/articles">我的发布</router-link>
          <router-link to="/user/profile">个人中心</router-link>
          <el-button link type="primary" @click="logout">退出登录</el-button>
        </template>
        <template v-else>
          <router-link to="/login">登录</router-link>
          <router-link to="/register">注册</router-link>
        </template>
      </nav>
    </header>

    <main v-loading="loading" class="content">
      <el-result
        v-if="notFound"
        icon="warning"
        title="内容不存在或不可见"
        :sub-title="errorMessage"
      >
        <template #extra>
          <el-button type="primary" @click="router.push('/articles')">返回攻略广场</el-button>
        </template>
      </el-result>

      <article v-else-if="detail" class="detail">
        <el-alert
          v-if="detail.preview"
          class="preview-banner"
          type="warning"
          :closable="false"
          :title="previewTitle"
          :description="
            detail.rejectReason
              ? `理由：${detail.rejectReason}`
              : '这是你的私有预览路径，不计入浏览量，也不会出现在公共列表里。'
          "
        />

        <div class="hero">
          <img :src="detail.coverImg || coverPlaceholder" :alt="detail.title" />
        </div>

        <h1 class="title">{{ detail.title }}</h1>

        <div class="meta">
          <div class="author">
            <el-avatar :size="40" :src="detail.authorAvatar || avatarPlaceholder" />
            <div>
              <div class="author-name">{{ detail.authorNickname ?? '未知作者' }}</div>
              <div class="publish-time">发布于 {{ detail.createTime }}</div>
            </div>
          </div>
          <div class="stats">
            <span>浏览 {{ detail.viewCount }}</span>
            <span v-if="detail.destinationName">目的地：{{ detail.destinationName }}</span>
            <span v-if="detail.days !== null">行程 {{ detail.days }} 天</span>
            <span v-if="detail.cost !== null">人均 ¥{{ detail.cost }}</span>
          </div>
        </div>

        <div v-if="detail.tags.length" class="tags">
          <el-tag v-for="tag in detail.tags" :key="tag.id" type="info" effect="plain">
            {{ tag.name }}
          </el-tag>
        </div>

        <!-- 正文写入时已由服务端做 XSS 白名单过滤（article-authoring 模块），此处只负责渲染。 -->
        <div class="article-content" v-html="detail.content"></div>

        <!-- 预览视图（作者查看自己未通过的攻略）没有可互动对象：三按钮整组不出现。 -->
        <div v-if="!detail.preview" class="actions">
          <el-button
            round
            :type="detail.liked ? 'primary' : ''"
            :loading="liking"
            @click="toggleLike"
          >
            点赞 {{ detail.likeCount }}
          </el-button>
          <el-button
            round
            :type="detail.collected ? 'warning' : ''"
            :loading="collecting"
            @click="toggleCollect"
          >
            收藏 {{ detail.collectCount }}
          </el-button>
          <el-button round @click="focusCommentEditor">评论 {{ detail.commentCount }}</el-button>
          <el-button
            v-if="auth.user?.userId === detail.authorId"
            round
            type="primary"
            plain
            @click="router.push(`/article/${detail.id}/edit`)"
          >
            编辑攻略
          </el-button>
        </div>

        <!-- --------------------------------------------------------- 评论区 -->
        <!-- 预览视图不渲染评论区：未通过攻略不能评论，评论区数据同样受可见性口径约束。 -->
        <section v-if="!detail.preview" class="comment-section">
          <h2 class="comment-title">评论 {{ detail.commentCount }}</h2>

          <div v-if="!auth.isLoggedIn" class="comment-login-tip">
            <el-button link type="primary" @click="requireLogin()">登录后发表评论</el-button>
          </div>
          <div v-else class="comment-editor">
            <el-input
              v-model="commentDraft"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="说说你的旅行经验（1–500 字）"
            />
            <div class="comment-editor-footer">
              <el-button
                type="primary"
                :loading="commentSubmitting"
                @click="submitComment"
              >
                发表评论
              </el-button>
            </div>
          </div>

          <el-empty
            v-if="!commentLoading && !comments.length"
            description="还没有评论，来说第一句吧"
          />

          <ul v-else v-loading="commentLoading" class="comment-list">
            <li v-for="item in comments" :key="item.id" class="comment-item">
              <el-avatar :size="36" :src="item.authorAvatar || avatarPlaceholder" />
              <div class="comment-body">
                <div class="comment-meta">
                  <span class="comment-author">{{ item.authorNickname ?? '旅行者' }}</span>
                  <el-tag v-if="item.mine" size="small" type="success" effect="plain">我的</el-tag>
                  <span class="comment-time">{{ item.createTime }}</span>
                  <el-button
                    v-if="item.mine"
                    link
                    type="danger"
                    class="comment-delete"
                    @click="removeComment(item)"
                  >
                    删除
                  </el-button>
                </div>
                <p class="comment-content">{{ item.content }}</p>
              </div>
            </li>
          </ul>

          <el-pagination
            v-if="commentTotal > COMMENT_PAGE_SIZE"
            class="comment-pager"
            background
            layout="prev, pager, next"
            :current-page="commentPageNum"
            :page-size="COMMENT_PAGE_SIZE"
            :total="commentTotal"
            @current-change="handleCommentPage"
          />
        </section>
      </article>
    </main>
  </div>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f7fa;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 32px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
}
.brand {
  font-weight: 700;
  font-size: 18px;
  color: #303133;
  text-decoration: none;
}
.nav {
  display: flex;
  align-items: center;
  gap: 16px;
  font-size: 14px;
}
.nav a {
  color: #409eff;
  text-decoration: none;
}
.content {
  max-width: 860px;
  margin: 28px auto 56px;
  padding: 0 24px;
}
.detail {
  background: #fff;
  border-radius: 12px;
  padding: 24px 32px 40px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
}
.preview-banner {
  margin-bottom: 20px;
}
.hero {
  height: 300px;
  margin: -24px -32px 24px;
  overflow: hidden;
  border-radius: 12px 12px 0 0;
  background: #eff6ff;
}
.hero img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.title {
  margin: 0 0 18px;
  color: #303133;
  font-size: 26px;
  line-height: 1.4;
}
.meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
  padding-bottom: 18px;
  border-bottom: 1px solid #ebeef5;
}
.author {
  display: flex;
  align-items: center;
  gap: 12px;
}
.author-name {
  color: #303133;
  font-size: 14px;
}
.publish-time {
  color: #909399;
  font-size: 12px;
  margin-top: 4px;
}
.stats {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  color: #606266;
  font-size: 13px;
}
.tags {
  display: flex;
  gap: 8px;
  margin: 18px 0 0;
}
.article-content {
  margin-top: 24px;
  color: #303133;
  line-height: 1.9;
  font-size: 15px;
  word-break: break-word;
}
.article-content :deep(img) {
  max-width: 100%;
  height: auto;
  display: block;
  margin: 16px auto;
  border-radius: 8px;
}
.article-content :deep(h2),
.article-content :deep(h3) {
  color: #303133;
  margin: 24px 0 10px;
}
.article-content :deep(p) {
  margin: 12px 0;
}
.actions {
  display: flex;
  gap: 12px;
  margin-top: 36px;
  padding-top: 20px;
  border-top: 1px solid #ebeef5;
}
.comment-section {
  margin-top: 32px;
  padding-top: 24px;
  border-top: 1px solid #ebeef5;
}
.comment-title {
  margin: 0 0 16px;
  color: #303133;
  font-size: 18px;
}
.comment-login-tip {
  padding: 18px 0;
  color: #909399;
  font-size: 14px;
}
.comment-editor-footer {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
.comment-list {
  margin: 20px 0 0;
  padding: 0;
  list-style: none;
}
.comment-item {
  display: flex;
  gap: 12px;
  padding: 16px 0;
  border-bottom: 1px solid #f2f6fc;
}
.comment-body {
  flex: 1;
  min-width: 0;
}
.comment-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.comment-author {
  color: #303133;
  font-size: 14px;
  font-weight: 600;
}
.comment-time {
  color: #909399;
  font-size: 12px;
}
.comment-delete {
  margin-left: auto;
}
.comment-content {
  margin: 8px 0 0;
  color: #606266;
  font-size: 14px;
  line-height: 1.7;
  word-break: break-word;
  white-space: pre-wrap;
}
.comment-pager {
  margin-top: 20px;
  justify-content: flex-end;
}
</style>
