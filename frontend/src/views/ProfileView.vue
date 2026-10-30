<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { changePassword, getProfile, updateProfile, type Profile } from '@/api/account'
import {
  pageMyCollects,
  pageMyComments,
  pageMyLikes,
  type CollectRecord,
  type CommentRecord,
  type LikeRecord,
  type RecordPageQuery,
} from '@/api/records'
import { uploadImage } from '@/api/file'
import { useAuthStore } from '@/stores/auth'
import avatarPlaceholder from '@/assets/avatar-placeholder.svg'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

const router = useRouter()
const auth = useAuthStore()

const activeTab = ref('profile')

// ---------------------------------------------------------------- 个人资料

const profile = ref<Profile | null>(null)
const profileForm = reactive({ nickname: '', avatar: '', intro: '' })
const passwordForm = reactive({ oldPassword: '', newPassword: '' })
const saving = ref(false)
const uploading = ref(false)
const changing = ref(false)

onMounted(loadProfile)

async function loadProfile() {
  try {
    const data = await getProfile()
    profile.value = data
    profileForm.nickname = data.nickname
    profileForm.avatar = data.avatar ?? ''
    profileForm.intro = data.intro ?? ''
    auth.updateUser({ nickname: data.nickname, avatar: data.avatar })
  } catch (e) {
    ElMessage.error((e as Error).message)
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
    ElMessage.error((e as Error).message)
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
    ElMessage.error((e as Error).message)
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
    ElMessage.error((e as Error).message)
  } finally {
    changing.value = false
  }
}

// -------------------------------------------------- 三列表：各自独立分页

type RecordTab = 'collect' | 'like' | 'comment'

interface RecordTabState {
  records: unknown[]
  total: number
  pageNum: number
  pageSize: number
  loading: boolean
  loaded: boolean
}

function createTabState(): RecordTabState {
  return { records: [], total: 0, pageNum: 1, pageSize: 10, loading: false, loaded: false }
}

/** 收藏 / 点赞 / 评论记录三个 Tab 的分页状态互不干扰（各自 pageNum、pageSize、total）。 */
const tabs = reactive<Record<RecordTab, RecordTabState>>({
  collect: createTabState(),
  like: createTabState(),
  comment: createTabState(),
})

const loaders: Record<RecordTab, (query: RecordPageQuery) => Promise<{ records: unknown[]; total: number }>> = {
  collect: pageMyCollects,
  like: pageMyLikes,
  comment: pageMyComments,
}

const emptyText: Record<RecordTab, string> = {
  collect: '还没有收藏过攻略',
  like: '还没有点赞过攻略',
  comment: '还没有发表过评论',
}

async function loadRecords(tab: RecordTab) {
  const state = tabs[tab]
  state.loading = true
  try {
    const data = await loaders[tab]({ pageNum: state.pageNum, pageSize: state.pageSize })
    state.records = data.records
    state.total = data.total
    state.loaded = true
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    state.loading = false
  }
}

function changeRecordPage(tab: RecordTab, next: number) {
  tabs[tab].pageNum = next
  loadRecords(tab)
}

// 切到某个列表 Tab 才取数，避免一进个人中心就打三个接口。
watch(activeTab, (tab) => {
  if (tab !== 'profile') {
    loadRecords(tab as RecordTab)
  }
})

// 条目点击一律跳攻略详情（被下架 / 删除的条目已在服务端过滤，前端不做灰显）。
function openArticle(articleId: number) {
  router.push('/article/' + articleId)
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
        <router-link to="/article/new">写攻略</router-link>
        <router-link to="/user/articles">我的发布</router-link>
        <el-button link type="primary" @click="logout">退出登录</el-button>
      </nav>
    </header>

    <main class="content">
      <el-tabs v-model="activeTab" class="tabs">
        <el-tab-pane label="个人资料" name="profile">
          <el-card class="card">
            <template #header>
              <div class="card-title">个人资料</div>
            </template>

            <div class="avatar-row">
              <el-avatar :size="96" :src="profileForm.avatar || avatarPlaceholder" />
              <div class="avatar-actions">
                <el-upload
                  :show-file-list="false"
                  accept="image/jpeg,image/png,image/webp"
                  :http-request="uploadAvatar"
                >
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

          <el-card class="card">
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
        </el-tab-pane>

        <el-tab-pane label="我的收藏" name="collect">
          <div v-loading="tabs.collect.loading" class="list-area">
            <ul v-if="tabs.collect.records.length" class="record-list">
              <li
                v-for="item in (tabs.collect.records as CollectRecord[])"
                :key="item.articleId"
                class="record"
                @click="openArticle(item.articleId)"
              >
                <img class="thumb" :src="item.coverImg || coverPlaceholder" alt="攻略封面" />
                <div class="record-body">
                  <p class="record-title">{{ item.title }}</p>
                  <p class="record-meta">作者：{{ item.authorNickname }}</p>
                  <p class="record-meta">收藏于 {{ item.recordTime }}</p>
                </div>
              </li>
            </ul>
            <el-empty
              v-else-if="tabs.collect.loaded && !tabs.collect.loading"
              :description="emptyText.collect"
            />
          </div>
          <el-pagination
            v-if="tabs.collect.total > 0"
            class="pager"
            layout="total, prev, pager, next"
            :total="tabs.collect.total"
            :current-page="tabs.collect.pageNum"
            :page-size="tabs.collect.pageSize"
            @current-change="(next: number) => changeRecordPage('collect', next)"
          />
        </el-tab-pane>

        <el-tab-pane label="我的点赞" name="like">
          <div v-loading="tabs.like.loading" class="list-area">
            <ul v-if="tabs.like.records.length" class="record-list">
              <li
                v-for="item in (tabs.like.records as LikeRecord[])"
                :key="item.articleId"
                class="record"
                @click="openArticle(item.articleId)"
              >
                <img class="thumb" :src="item.coverImg || coverPlaceholder" alt="攻略封面" />
                <div class="record-body">
                  <p class="record-title">{{ item.title }}</p>
                  <p class="record-meta">作者：{{ item.authorNickname }}</p>
                  <p class="record-meta">点赞于 {{ item.recordTime }}</p>
                </div>
              </li>
            </ul>
            <el-empty v-else-if="tabs.like.loaded && !tabs.like.loading" :description="emptyText.like" />
          </div>
          <el-pagination
            v-if="tabs.like.total > 0"
            class="pager"
            layout="total, prev, pager, next"
            :total="tabs.like.total"
            :current-page="tabs.like.pageNum"
            :page-size="tabs.like.pageSize"
            @current-change="(next: number) => changeRecordPage('like', next)"
          />
        </el-tab-pane>

        <el-tab-pane label="评论记录" name="comment">
          <div v-loading="tabs.comment.loading" class="list-area">
            <ul v-if="tabs.comment.records.length" class="record-list">
              <li
                v-for="item in (tabs.comment.records as CommentRecord[])"
                :key="item.commentId"
                class="record"
                @click="openArticle(item.articleId)"
              >
                <img class="thumb" :src="item.articleCoverImg || coverPlaceholder" alt="攻略封面" />
                <div class="record-body">
                  <p class="record-title">{{ item.articleTitle }}</p>
                  <p class="record-content">{{ item.content }}</p>
                  <p class="record-meta">评论于 {{ item.commentTime }}</p>
                </div>
              </li>
            </ul>
            <el-empty
              v-else-if="tabs.comment.loaded && !tabs.comment.loading"
              :description="emptyText.comment"
            />
          </div>
          <el-pagination
            v-if="tabs.comment.total > 0"
            class="pager"
            layout="total, prev, pager, next"
            :total="tabs.comment.total"
            :current-page="tabs.comment.pageNum"
            :page-size="tabs.comment.pageSize"
            @current-change="(next: number) => changeRecordPage('comment', next)"
          />
        </el-tab-pane>
      </el-tabs>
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
  max-width: 720px;
  margin: 32px auto;
}
.tabs {
  background: #fff;
  padding: 8px 24px 24px;
  border-radius: 8px;
}
.card {
  margin-bottom: 24px;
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
.list-area {
  min-height: 280px;
}
.record-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.record {
  display: flex;
  gap: 16px;
  padding: 12px;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  cursor: pointer;
  transition: border-color 0.2s;
}
.record:hover {
  border-color: #409eff;
}
.thumb {
  width: 120px;
  height: 84px;
  object-fit: cover;
  border-radius: 6px;
  background: #eff6ff;
  flex-shrink: 0;
}
.record-body {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}
.record-title {
  margin: 0;
  font-weight: 600;
  color: #303133;
}
.record-content {
  margin: 0;
  color: #606266;
  font-size: 13px;
  word-break: break-all;
}
.record-meta {
  margin: 0;
  color: #909399;
  font-size: 12px;
}
.pager {
  margin-top: 20px;
  justify-content: center;
}
</style>
