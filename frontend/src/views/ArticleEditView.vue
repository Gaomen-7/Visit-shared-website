<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, shallowRef, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { Editor, Toolbar } from '@wangeditor/editor-for-vue'
import type { IDomEditor, IEditorConfig, IToolbarConfig } from '@wangeditor/editor'
import '@wangeditor/editor/dist/css/style.css'
import {
  createArticle,
  getArticle,
  updateArticle,
  type ArticleFormPayload,
} from '@/api/article'
import { listDestinations, type DestinationOption } from '@/api/destination'
import { listTags, type TagOption } from '@/api/tag'
import { uploadImage } from '@/api/file'
import coverPlaceholder from '@/assets/cover-placeholder.svg'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const articleId = computed(() => Number(route.params.id))
const isEdit = computed(() => Number.isInteger(articleId.value) && articleId.value > 0)

const form = reactive({
  title: '',
  destinationId: undefined as number | undefined,
  tagIds: [] as number[],
  coverImg: '',
  content: '',
  days: undefined as number | undefined,
  cost: undefined as number | undefined,
})

const errors = reactive<Record<string, string>>({})
const destinations = ref<DestinationOption[]>([])
const tags = ref<TagOption[]>([])
const loadedStatus = ref<number | null>(null)
const rejectReason = ref<string | null>(null)
const loading = ref(false)
const saving = ref<'' | 'saveDraft' | 'submit'>('')
const uploading = ref(false)
const coverInput = ref<HTMLInputElement | null>(null)

const editorRef = shallowRef<IDomEditor | null>(null)
const toolbarConfig: Partial<IToolbarConfig> = {
  excludeKeys: ['group-video', 'insertVideo', 'fullScreen'],
}
const editorConfig: Partial<IEditorConfig> = {
  placeholder: '写下这段旅程的路线、住宿与踩坑经验…',
  MENU_CONF: {
    uploadImage: {
      async customUpload(
        file: File,
        insertFn: (url: string, alt: string, href: string) => void,
      ) {
        const editor = editorRef.value as unknown as
          | { getElemsByType: (type: string) => unknown[] }
          | null
        const imageCount = editor?.getElemsByType('image')?.length ?? 0
        if (imageCount >= 20) {
          ElMessage.error('正文配图最多 20 张')
          return
        }
        try {
          const url = await uploadImage(file)
          insertFn(url, '', url)
        } catch (e) {
          ElMessage.error((e as Error).message)
        }
      },
    },
  },
}

onMounted(async () => {
  try {
    const [destinationList, tagList] = await Promise.all([listDestinations(), listTags()])
    destinations.value = destinationList
    tags.value = tagList
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  if (isEdit.value) {
    await loadArticle()
  }
})

onBeforeUnmount(() => {
  editorRef.value?.destroy()
})

async function loadArticle() {
  loading.value = true
  try {
    const detail = await getArticle(articleId.value)
    form.title = detail.title
    form.destinationId = detail.destinationId ?? undefined
    form.tagIds = detail.tags.map((tag) => tag.id)
    form.coverImg = detail.coverImg ?? ''
    form.content = detail.content
    form.days = detail.days ?? undefined
    form.cost = detail.cost ?? undefined
    loadedStatus.value = detail.status
    rejectReason.value = detail.rejectReason
  } catch (e) {
    ElMessage.error((e as Error).message)
    router.replace('/user/articles')
  } finally {
    loading.value = false
  }
}

function handleCreated(editor: IDomEditor) {
  editorRef.value = editor
}

function clearErrors() {
  Object.keys(errors).forEach((key) => delete errors[key])
}

function setError(field: string, message: string) {
  if (!errors[field]) {
    errors[field] = message
  }
}

/** 与服务端同一张规则表：草稿档只要求标题，提交档全字段校验。 */
function validate(submit: boolean): boolean {
  clearErrors()
  const title = form.title.trim()
  if (!title) {
    setError('title', '标题不能为空')
  } else if (title.length > 50) {
    setError('title', '标题长度不能超过 50 个字符')
  }
  if (form.tagIds.length > 3) {
    setError('tagIds', '标签最多选择 3 个')
  }
  if (form.days !== undefined && (form.days < 1 || form.days > 365)) {
    setError('days', '行程天数需在 1–365 之间')
  }
  if (form.cost !== undefined && (form.cost < 0 || form.cost > 999999)) {
    setError('cost', '人均花费需在 0–999999 元之间')
  }
  if (form.content.length > 50000) {
    setError('content', '正文长度不能超过 50000 个字符')
  }
  if (submit) {
    if (form.destinationId === undefined) {
      setError('destinationId', '请选择目的地')
    }
    if (form.tagIds.length < 1) {
      setError('tagIds', '请选择 1–3 个标签')
    }
    if (!form.coverImg) {
      setError('coverImg', '请上传封面图')
    }
    if (!form.content.replace(/<[^>]+>/g, '').trim()) {
      setError('content', '正文不能为空')
    }
  }
  const first = Object.keys(errors)[0]
  if (first) {
    ElMessage.error(errors[first])
    return false
  }
  return true
}

async function save(action: 'saveDraft' | 'submit') {
  if (saving.value) return
  if (!validate(action === 'submit')) return

  const payload: ArticleFormPayload = {
    title: form.title.trim(),
    destinationId: form.destinationId ?? null,
    tagIds: form.tagIds,
    coverImg: form.coverImg || null,
    content: form.content,
    days: form.days ?? null,
    cost: form.cost ?? null,
    action,
    expectedStatus: loadedStatus.value,
  }

  saving.value = action
  try {
    if (isEdit.value) {
      await updateArticle(articleId.value, payload)
    } else {
      await createArticle(payload)
    }
    ElMessage.success(action === 'submit' ? '已提交审核，通过后前台可见' : '草稿已保存')
    router.push('/user/articles')
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    saving.value = ''
  }
}

function beforeCoverUpload(file: File): boolean {
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    ElMessage.error('封面只支持 jpg / png / webp')
    return false
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('封面大小不能超过 5MB')
    return false
  }
  return true
}

async function uploadCover(options: UploadRequestOptions) {
  uploading.value = true
  try {
    form.coverImg = await uploadImage(options.file as File)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    uploading.value = false
  }
}

function logout() {
  auth.clear()
  router.replace('/')
}

const pageTitle = computed(() => (isEdit.value ? '编辑攻略' : '发布攻略'))
</script>

<template>
  <div class="page">
    <header class="header">
      <router-link to="/" class="brand">旅游攻略分享网站</router-link>
      <nav class="nav">
        <router-link to="/articles">攻略广场</router-link>
        <router-link to="/user/articles">我的发布</router-link>
        <el-button link type="primary" @click="logout">退出登录</el-button>
      </nav>
    </header>

    <main v-loading="loading" class="content">
      <h2 class="title">{{ pageTitle }}</h2>

      <el-alert
        v-if="isEdit && rejectReason && (loadedStatus === 3 || loadedStatus === 4)"
        class="reason-banner"
        type="warning"
        :closable="false"
        :title="loadedStatus === 3 ? '这篇攻略被驳回' : '这篇攻略已下架'"
        :description="`理由：${rejectReason}。修改后重新提交审核，通过后前台可见。`"
      />

      <el-form label-position="top" class="form">
        <el-form-item label="标题" :error="errors.title" required>
          <el-input v-model="form.title" maxlength="50" show-word-limit placeholder="一句话概括这段旅程" />
        </el-form-item>

        <div class="row">
          <el-form-item class="row-item" label="目的地" :error="errors.destinationId" required>
            <el-select v-model="form.destinationId" placeholder="选择目的地" clearable>
              <el-option v-for="item in destinations" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>

          <el-form-item class="row-item" label="标签（1–3 个）" :error="errors.tagIds" required>
            <el-select v-model="form.tagIds" multiple collapse-tags placeholder="选择标签">
              <el-option v-for="item in tags" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
        </div>

        <div class="row">
          <el-form-item class="row-item" label="行程天数" :error="errors.days">
            <el-input-number v-model="form.days" :min="1" :max="365" :controls="false" placeholder="1–365" />
          </el-form-item>
          <el-form-item class="row-item" label="人均花费（元）" :error="errors.cost">
            <el-input-number
              v-model="form.cost"
              :min="0"
              :max="999999"
              :controls="false"
              placeholder="0–999999"
            />
          </el-form-item>
        </div>

        <el-form-item label="封面图" :error="errors.coverImg" required>
          <div class="cover-area">
            <img class="cover-preview" :src="form.coverImg || coverPlaceholder" alt="封面预览" />
            <div class="cover-actions">
              <input
                ref="coverInput"
                class="hidden-input"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                @change="
                  (event) => {
                    const file = (event.target as HTMLInputElement).files?.[0]
                    if (file && beforeCoverUpload(file)) uploadCover({ file } as UploadRequestOptions)
                    ;(event.target as HTMLInputElement).value = ''
                  }
                "
              />
              <el-button :loading="uploading" @click="coverInput?.click()">上传封面</el-button>
              <span class="hint">jpg / png / webp，≤ 5MB</span>
            </div>
          </div>
        </el-form-item>

        <el-form-item label="正文" :error="errors.content" required>
          <div class="editor-shell">
            <Toolbar :editor="editorRef" :default-config="toolbarConfig" mode="default" />
            <Editor
              v-model="form.content"
              class="editor-body"
              :default-config="editorConfig"
              mode="default"
              @onCreated="handleCreated"
            />
          </div>
          <div class="hint">正文配图最多 20 张；脚本与危险属性会在入库前被过滤。</div>
        </el-form-item>
      </el-form>
    </main>

    <footer class="footer-bar">
      <div class="footer-inner">
        <span class="footer-hint">存草稿只要求标题；提交审核会校验全部必填项。</span>
        <div class="footer-actions">
          <el-button type="primary" plain :loading="saving === 'saveDraft'" @click="save('saveDraft')">
            存草稿
          </el-button>
          <el-button type="primary" :loading="saving === 'submit'" @click="save('submit')">
            提交审核
          </el-button>
        </div>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f7fa;
  padding-bottom: 96px;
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
  margin: 28px auto 0;
  background: #fff;
  border-radius: 12px;
  padding: 24px 32px 32px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
}
.title {
  margin: 0 0 20px;
  color: #303133;
}
.reason-banner {
  margin-bottom: 20px;
}
.row {
  display: flex;
  gap: 20px;
}
.row-item {
  flex: 1;
}
.cover-area {
  display: flex;
  align-items: center;
  gap: 20px;
}
.cover-preview {
  width: 180px;
  height: 120px;
  object-fit: cover;
  border-radius: 8px;
  background: #eff6ff;
}
.cover-actions {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
}
.hidden-input {
  display: none;
}
.hint {
  color: #909399;
  font-size: 12px;
}
.editor-shell {
  width: 100%;
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  overflow: hidden;
}
.editor-body {
  height: 420px;
  overflow-y: auto;
}
.footer-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  background: #fff;
  border-top: 1px solid #ebeef5;
  box-shadow: 0 -2px 12px rgba(0, 0, 0, 0.05);
}
.footer-inner {
  max-width: 860px;
  margin: 0 auto;
  padding: 14px 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.footer-hint {
  color: #909399;
  font-size: 12px;
}
.footer-actions {
  display: flex;
  gap: 12px;
}
</style>
