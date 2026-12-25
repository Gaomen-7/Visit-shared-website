<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { changePassword, getProfile, updateProfile, type Profile } from '@/api/account'
import { uploadImage } from '@/api/file'
import { showError } from '@/api/http'
import { deleteArticle, quickSubmitArticle } from '@/api/article'
import {
  pageMyArticles,
  pageMyCollects,
  pageMyComments,
  pageMyLikes,
  type UserArticleItem,
  type UserCommentItem,
  type UserRecordItem,
} from '@/api/user'
import { ARTICLE_STATUS_OPTIONS, statusMeta } from '@/constants/articleStatus'
import { actionsForStatus } from '@/utils/articleForm'
import { useAuthStore } from '@/stores/auth'
import avatarPlaceholder from '@/assets/avatar-placeholder.svg'
import AppHeader from '@/components/AppHeader.vue'
import SafeImage from '@/components/SafeImage.vue'

type TabName = 'articles' | 'likes' | 'collects' | 'comments' | 'profile'
const TABS: TabName[] = ['articles', 'likes', 'collects', 'comments', 'profile']

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const activeTab = ref<TabName>('articles')

function readTabFromRoute() {
  const tab = route.query.tab
  activeTab.value = typeof tab === 'string' && (TABS as string[]).includes(tab) ? (tab as TabName) : 'articles'
}

onMounted(() => {
  readTabFromRoute()
  void loadProfile()
  void loadActiveTab()
})

watch(
  () => route.query.tab,
  () => {
    readTabFromRoute()
    void loadActiveTab()
  },
)

function onTabChange(name: string | number) {
  const tab = String(name) as TabName
  void router.replace({ path: '/user/profile', query: { tab } })
}

function loadActiveTab() {
  if (activeTab.value === 'articles') return loadMyArticles()
  if (activeTab.value === 'likes') return loadRecords('likes')
  if (activeTab.value === 'collects') return loadRecords('collects')
  if (activeTab.value === 'comments') return loadMyComments()
  return Promise.resolve()
}

// ---------------- 我的发布 ----------------

const statusFilter = ref<number | 'all'>('all')
const articleState = reactive({
  records: [] as UserArticleItem[],
  total: 0,
  pageNum: 1,
  pageSize: 10,
  loading: false,
})

async function loadMyArticles() {
  articleState.loading = true
  try {
    const data = await pageMyArticles({
      pageNum: articleState.pageNum,
      pageSize: articleState.pageSize,
      status: statusFilter.value === 'all' ? undefined : statusFilter.value,
    })
    articleState.records = data.records
    articleState.total = data.total
  } catch (e) {
    showError(e)
  } finally {
    articleState.loading = false
  }
}

function onStatusChange() {
  articleState.pageNum = 1
  void loadMyArticles()
}

function changeArticlePage(page: number) {
  articleState.pageNum = page
  void loadMyArticles()
}

async function submitArticle(item: UserArticleItem) {
  try {
    await ElMessageBox.confirm('提交审核后攻略进入待审核状态，待审期间不可编辑或删除。确定提交吗？', '提交审核', {
      type: 'info',
      confirmButtonText: '提交审核',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await quickSubmitArticle(item.id)
    ElMessage.success('已提交审核')
    await loadMyArticles()
  } catch (e) {
    showError(e)
  }
}

async function removeArticle(item: UserArticleItem) {
  try {
    await ElMessageBox.confirm(`确定删除攻略《${item.title}》吗？删除后不可恢复。`, '删除攻略', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteArticle(item.id)
    ElMessage.success('攻略已删除')
    if (articleState.records.length === 1 && articleState.pageNum > 1) {
      articleState.pageNum -= 1
    }
    await loadMyArticles()
  } catch (e) {
    showError(e)
  }
}

// ---------------- 我的点赞 / 我的收藏 ----------------

const likeState = reactive({ records: [] as UserRecordItem[], total: 0, pageNum: 1, pageSize: 10, loading: false })
const collectState = reactive({ records: [] as UserRecordItem[], total: 0, pageNum: 1, pageSize: 10, loading: false })

async function loadRecords(kind: 'likes' | 'collects') {
  const state = kind === 'likes' ? likeState : collectState
  state.loading = true
  try {
    const fetcher = kind === 'likes' ? pageMyLikes : pageMyCollects
    const data = await fetcher({ pageNum: state.pageNum, pageSize: state.pageSize })
    state.records = data.records
    state.total = data.total
  } catch (e) {
    showError(e)
  } finally {
    state.loading = false
  }
}

function changeRecordPage(kind: 'likes' | 'collects', page: number) {
  const state = kind === 'likes' ? likeState : collectState
  state.pageNum = page
  void loadRecords(kind)
}

// ---------------- 我的评论 ----------------

const commentState = reactive({ records: [] as UserCommentItem[], total: 0, pageNum: 1, pageSize: 10, loading: false })

async function loadMyComments() {
  commentState.loading = true
  try {
    const data = await pageMyComments({ pageNum: commentState.pageNum, pageSize: commentState.pageSize })
    commentState.records = data.records
    commentState.total = data.total
  } catch (e) {
    showError(e)
  } finally {
    commentState.loading = false
  }
}

function changeCommentPage(page: number) {
  commentState.pageNum = page
  void loadMyComments()
}

// ---------------- 个人资料与密码（M1 既有接口） ----------------

const profile = ref<Profile | null>(null)
const profileForm = reactive({ nickname: '', avatar: '', intro: '' })
const passwordForm = reactive({ oldPassword: '', newPassword: '' })
const saving = ref(false)
const uploading = ref(false)
const changing = ref(false)

async function loadProfile() {
  try {
    const data = await getProfile()
    profile.value = data
    profileForm.nickname = data.nickname
    profileForm.avatar = data.avatar ?? ''
    profileForm.intro = data.intro ?? ''
    auth.updateUser({ nickname: data.nickname, avatar: data.avatar })
  } catch (e) {
    showError(e)
  }
}

async function saveProfile() {
  if (!profileForm.nickname.trim()) {
    ElMessage.error('昵称不能为空')
    return
  }
  saving.value = true
  try {
    const updated = await updateProfile({
      nickname: profileForm.nickname.trim(),
      avatar: profileForm.avatar || null,
      intro: profileForm.intro.trim() || null,
    })
    profile.value = updated
    auth.updateUser({ nickname: updated.nickname, avatar: updated.avatar })
    ElMessage.success('资料已保存')
  } catch (e) {
    showError(e)
  } finally {
    saving.value = false
  }
}

async function uploadAvatar(options: UploadRequestOptions) {
  uploading.value = true
  try {
    const url = await uploadImage(options.file as File)
    profileForm.avatar = url
    await saveProfile()
  } catch (e) {
    showError(e)
  } finally {
    uploading.value = false
  }
}

async function submitPassword() {
  if (!passwordForm.oldPassword || !passwordForm.newPassword) {
    ElMessage.error('请填写旧密码与新密码')
    return
  }
  changing.value = true
  try {
    await changePassword(passwordForm.oldPassword, passwordForm.newPassword)
    passwordForm.oldPassword = ''
    passwordForm.newPassword = ''
    ElMessage.success('密码已修改，当前登录状态仍然有效')
  } catch (e) {
    showError(e)
  } finally {
    changing.value = false
  }
}
</script>

<template>
  <div class="page">
    <AppHeader />

    <main class="content">
      <el-card shadow="never" class="tabs-card">
        <el-tabs :model-value="activeTab" @tab-change="onTabChange">
          <el-tab-pane label="我的发布" name="articles" />
          <el-tab-pane label="我的点赞" name="likes" />
          <el-tab-pane label="我的收藏" name="collects" />
          <el-tab-pane label="我的评论" name="comments" />
          <el-tab-pane label="资料与密码" name="profile" />
        </el-tabs>
      </el-card>

      <!-- 我的发布：卡片流 + 页顶状态筛选 chip（GDD FR-USER-04） -->
      <section v-if="activeTab === 'articles'" class="panel">
        <div class="panel-head">
          <el-radio-group v-model="statusFilter" @change="onStatusChange">
            <el-radio-button value="all">全部</el-radio-button>
            <el-radio-button v-for="opt in ARTICLE_STATUS_OPTIONS" :key="opt.value" :value="opt.value">
              {{ opt.label }}
            </el-radio-button>
          </el-radio-group>
          <el-button type="primary" @click="router.push('/article/new')">发布新攻略</el-button>
        </div>

        <div v-loading="articleState.loading" class="card-list">
          <div v-for="item in articleState.records" :key="item.id" class="article-card">
            <div class="cover" @click="router.push(`/article/${item.id}`)">
              <SafeImage :src="item.coverImg" :alt="item.title" />
            </div>
            <div class="card-body">
              <div class="card-title-row">
                <h3 class="title" @click="router.push(`/article/${item.id}`)">{{ item.title }}</h3>
                <el-tag :type="statusMeta(item.status).type" size="small">{{ statusMeta(item.status).label }}</el-tag>
              </div>
              <p v-if="item.rejectReason && (item.status === 3 || item.status === 4)" class="reason">
                {{ item.status === 3 ? '驳回理由' : '下架原因' }}：{{ item.rejectReason }}
              </p>
              <p class="meta">
                <template v-if="item.destinationName">目的地：{{ item.destinationName }} · </template>
                <template v-if="item.tags.length">标签：{{ item.tags.map((t) => t.name).join(' / ') }} · </template>
                更新于 {{ item.updateTime }}
              </p>
              <p class="stats">
                浏览 {{ item.viewCount }} · 点赞 {{ item.likeCount }} · 收藏 {{ item.collectCount }} · 评论
                {{ item.commentCount }}
              </p>
              <div class="actions">
                <el-button size="small" @click="router.push(`/article/${item.id}`)">预览</el-button>

                <el-tooltip
                  v-if="!actionsForStatus(item.status).edit"
                  :content="actionsForStatus(item.status).lockHint"
                  placement="top"
                >
                  <span>
                    <el-button size="small" type="primary" disabled>编辑</el-button>
                  </span>
                </el-tooltip>
                <el-button
                  v-else
                  size="small"
                  type="primary"
                  @click="router.push(`/article/${item.id}/edit`)"
                >
                  编辑
                </el-button>

                <el-button
                  v-if="actionsForStatus(item.status).submit"
                  size="small"
                  type="success"
                  @click="submitArticle(item)"
                >
                  提交审核
                </el-button>

                <el-tooltip
                  v-if="!actionsForStatus(item.status).remove"
                  :content="actionsForStatus(item.status).lockHint"
                  placement="top"
                >
                  <span>
                    <el-button size="small" type="danger" disabled>删除</el-button>
                  </span>
                </el-tooltip>
                <el-button v-else size="small" type="danger" @click="removeArticle(item)">删除</el-button>
              </div>
            </div>
          </div>
          <el-empty
            v-if="!articleState.loading && !articleState.records.length"
            description="还没有发布的攻略，去写下第一篇吧"
          />
        </div>
        <div v-if="articleState.total > 0" class="pager">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :current-page="articleState.pageNum"
            :page-size="articleState.pageSize"
            :total="articleState.total"
            @current-change="changeArticlePage"
          />
        </div>
      </section>

      <!-- 我的点赞 / 我的收藏 -->
      <section v-if="activeTab === 'likes' || activeTab === 'collects'" class="panel">
        <div v-loading="(activeTab === 'likes' ? likeState : collectState).loading" class="record-list">
          <div
            v-for="item in (activeTab === 'likes' ? likeState : collectState).records"
            :key="item.articleId"
            class="record-item"
            @click="router.push(`/article/${item.articleId}`)"
          >
            <div class="record-cover">
              <SafeImage :src="item.coverImg" :alt="item.title" />
            </div>
            <div class="record-info">
              <h4>{{ item.title }}</h4>
              <p>作者：{{ item.authorNickname || '匿名' }}</p>
              <p class="time">{{ activeTab === 'likes' ? '点赞' : '收藏' }}于 {{ item.recordTime }}</p>
            </div>
          </div>
          <el-empty
            v-if="!(activeTab === 'likes' ? likeState : collectState).loading && !(activeTab === 'likes' ? likeState : collectState).records.length"
            :description="activeTab === 'likes' ? '还没有点赞过攻略' : '还没有收藏过攻略'"
          />
        </div>
        <div v-if="(activeTab === 'likes' ? likeState : collectState).total > 0" class="pager">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :current-page="(activeTab === 'likes' ? likeState : collectState).pageNum"
            :page-size="(activeTab === 'likes' ? likeState : collectState).pageSize"
            :total="(activeTab === 'likes' ? likeState : collectState).total"
            @current-change="(page: number) => changeRecordPage(activeTab === 'likes' ? 'likes' : 'collects', page)"
          />
        </div>
      </section>

      <!-- 我的评论 -->
      <section v-if="activeTab === 'comments'" class="panel">
        <div v-loading="commentState.loading" class="record-list">
          <div
            v-for="item in commentState.records"
            :key="item.commentId"
            class="record-item"
            @click="router.push(`/article/${item.articleId}`)"
          >
            <div class="record-cover">
              <SafeImage :src="item.articleCoverImg" :alt="item.articleTitle || '攻略封面'" />
            </div>
            <div class="record-info">
              <h4>{{ item.articleTitle }}</h4>
              <p class="comment-text">{{ item.content }}</p>
              <p class="time">评论于 {{ item.commentTime }}</p>
            </div>
          </div>
          <el-empty
            v-if="!commentState.loading && !commentState.records.length"
            description="还没有发表过评论"
          />
        </div>
        <div v-if="commentState.total > 0" class="pager">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :current-page="commentState.pageNum"
            :page-size="commentState.pageSize"
            :total="commentState.total"
            @current-change="changeCommentPage"
          />
        </div>
      </section>

      <!-- 个人资料与密码（M1 既有接口回归） -->
      <section v-if="activeTab === 'profile'" class="profile-grid">
        <el-card shadow="never">
          <template #header>
            <div class="card-title">个人资料</div>
          </template>
          <div class="avatar-row">
            <el-avatar :size="96" :src="profileForm.avatar || avatarPlaceholder" />
            <div class="avatar-actions">
              <el-upload :show-file-list="false" accept="image/jpeg,image/png,image/webp" :http-request="uploadAvatar">
                <el-button :loading="uploading">上传头像</el-button>
              </el-upload>
              <span class="hint">jpg / png / webp，≤ 5MB</span>
            </div>
          </div>
          <el-form label-position="top">
            <el-form-item label="用户名（终身不可修改）">
              <el-input :model-value="profile?.username ?? ''" disabled />
            </el-form-item>
            <el-form-item label="昵称">
              <el-input v-model="profileForm.nickname" maxlength="20" show-word-limit />
            </el-form-item>
            <el-form-item label="个人简介">
              <el-input
                v-model="profileForm.intro"
                type="textarea"
                :rows="3"
                maxlength="200"
                show-word-limit
                placeholder="简单介绍一下自己"
              />
            </el-form-item>
            <el-form-item label="注册时间">
              <span class="readonly">{{ profile?.createTime ?? '' }}</span>
            </el-form-item>
            <el-button type="primary" :loading="saving" @click="saveProfile">保存资料</el-button>
          </el-form>
        </el-card>

        <el-card shadow="never">
          <template #header>
            <div class="card-title">修改密码</div>
          </template>
          <el-form label-position="top">
            <el-form-item label="旧密码">
              <el-input v-model="passwordForm.oldPassword" type="password" show-password />
            </el-form-item>
            <el-form-item label="新密码">
              <el-input
                v-model="passwordForm.newPassword"
                type="password"
                show-password
                placeholder="6–20 个字符"
              />
            </el-form-item>
            <el-button type="primary" :loading="changing" @click="submitPassword">修改密码</el-button>
          </el-form>
        </el-card>
      </section>
    </main>
  </div>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f7fa;
}
.content {
  max-width: 1080px;
  margin: 0 auto;
  padding: 24px 24px 56px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.tabs-card :deep(.el-card__body) {
  padding: 4px 18px 0;
}
.panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
.card-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 120px;
}
.article-card {
  display: flex;
  gap: 18px;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 10px;
  padding: 14px;
}
.cover {
  width: 220px;
  height: 140px;
  flex-shrink: 0;
  border-radius: 8px;
  overflow: hidden;
  cursor: pointer;
}
.card-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.card-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.title {
  margin: 0;
  font-size: 17px;
  color: #303133;
  cursor: pointer;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.reason {
  margin: 0;
  font-size: 13px;
  color: #f56c6c;
  background: #fef0f0;
  border-radius: 4px;
  padding: 4px 8px;
  display: inline-block;
  width: fit-content;
  max-width: 100%;
}
.meta,
.stats {
  margin: 0;
  font-size: 13px;
  color: #909399;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: auto;
  padding-top: 6px;
}
.pager {
  display: flex;
  justify-content: center;
}
.record-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 100px;
}
.record-item {
  display: flex;
  gap: 16px;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 10px;
  padding: 12px;
  cursor: pointer;
  transition: box-shadow 0.2s;
}
.record-item:hover {
  box-shadow: 0 6px 18px rgba(64, 158, 255, 0.14);
}
.record-cover {
  width: 150px;
  height: 96px;
  flex-shrink: 0;
  border-radius: 8px;
  overflow: hidden;
}
.record-info {
  flex: 1;
  min-width: 0;
}
.record-info h4 {
  margin: 2px 0 6px;
  font-size: 16px;
  color: #303133;
}
.record-info p {
  margin: 0 0 4px;
  font-size: 13px;
  color: #606266;
}
.record-info .time {
  color: #909399;
  font-size: 12px;
}
.comment-text {
  white-space: pre-wrap;
  word-break: break-word;
}
.profile-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 18px;
  align-items: start;
}
.card-title {
  font-weight: 600;
  color: #303133;
}
.avatar-row {
  display: flex;
  align-items: center;
  gap: 24px;
  margin-bottom: 24px;
}
.avatar-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.hint {
  color: #909399;
  font-size: 12px;
}
.readonly {
  color: #606266;
}
@media (max-width: 900px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }
}
</style>