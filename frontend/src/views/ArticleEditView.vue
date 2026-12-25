<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { createArticle, getMyArticleDetail, updateArticle } from '@/api/article'
import { listDestinationOptions, type DestinationOption } from '@/api/destination'
import { listTagOptions, type TagOption } from '@/api/tag'
import { uploadImage } from '@/api/file'
import { showError, type ApiError } from '@/api/http'
import type { ArticleSavePayload } from '@/api/types'
import {
  LIMITS,
  emptyForm,
  needsWithdrawConfirm,
  validateDraft,
  validateSubmit,
  type ArticleFormState,
  type FormIssue,
} from '@/utils/articleForm'
import { statusMeta } from '@/constants/articleStatus'
import { useAuthStore } from '@/stores/auth'
import AppHeader from '@/components/AppHeader.vue'
import RichTextEditor from '@/components/RichTextEditor.vue'
import SafeImage from '@/components/SafeImage.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const isEdit = computed(() => route.name === 'article-edit')
const editId = computed(() => Number(route.params.id))

const destinationOptions = ref<DestinationOption[]>([])
const tagOptions = ref<TagOption[]>([])

const form = reactive<ArticleFormState>(emptyForm())
const fieldErrors = reactive<Record<string, string>>({})
const loading = ref(false)
const notFound = ref(false)
const forbidden = ref(false)
const locked = ref(false)
const uploadingCover = ref(false)
const savingAction = ref<'DRAFT' | 'SUBMIT' | null>(null)

const currentStatus = ref<number>(0)
const currentRejectReason = ref<string | null>(null)
const isApprovedEditing = computed(() => isEdit.value && needsWithdrawConfirm(currentStatus.value))

onMounted(() => {
  void loadOptions()
  if (isEdit.value) {
    void loadExisting()
  }
})

async function loadOptions() {
  try {
    const [destinations, tags] = await Promise.all([listDestinationOptions(), listTagOptions()])
    destinationOptions.value = destinations
    tagOptions.value = tags
  } catch (e) {
    showError(e)
  }
}

async function loadExisting() {
  loading.value = true
  notFound.value = false
  forbidden.value = false
  locked.value = false
  try {
    // P1-1：编辑态回显走作者专属只读接口，不自增浏览量（公开详情接口会 +1）
    const detail = await getMyArticleDetail(editId.value)
    if (auth.user && detail.authorId !== auth.user.userId) {
      forbidden.value = true
      return
    }
    if (detail.status === 1) {
      locked.value = true
      return
    }
    form.title = detail.title
    form.destinationId = detail.destinationId
    // 仅保留仍可选的未删标签，避免已逻辑删标签回传导致提交校验失败
    const selectable = new Set(tagOptions.value.map((t) => t.id))
    form.tagIds = detail.tags.map((t) => t.id).filter((id) => selectable.size === 0 || selectable.has(id))
    form.coverImg = detail.coverImg ?? ''
    form.content = detail.content ?? ''
    form.days = detail.days
    form.cost = detail.cost
    currentStatus.value = detail.status
    currentRejectReason.value = detail.rejectReason
  } catch (e) {
    if ((e as ApiError).status === 404) {
      notFound.value = true
    } else if ((e as ApiError).status === 403) {
      forbidden.value = true
    } else {
      showError(e)
    }
  } finally {
    loading.value = false
  }
}

function clearErrors() {
  Object.keys(fieldErrors).forEach((key) => delete fieldErrors[key])
}

function showIssue(issue: FormIssue) {
  fieldErrors[issue.field] = issue.message
  ElMessage.error(issue.message)
}

function normalizeOptionalNumber(value: number | null | undefined): number | null {
  return value === null || value === undefined || Number.isNaN(value) ? null : value
}

function onTagsChange(value: number[]) {
  if (value.length > LIMITS.tagMax) {
    form.tagIds = value.slice(0, LIMITS.tagMax)
    ElMessage.warning('标签最多选择 3 个')
  }
}

async function uploadCover(options: UploadRequestOptions) {
  uploadingCover.value = true
  try {
    const url = await uploadImage(options.file as File)
    form.coverImg = url
    delete fieldErrors.coverImg
  } catch (e) {
    showError(e)
  } finally {
    uploadingCover.value = false
  }
}

function buildPayload(action: 'DRAFT' | 'SUBMIT'): ArticleSavePayload {
  return {
    action,
    title: form.title.trim(),
    destinationId: form.destinationId,
    tagIds: [...form.tagIds],
    coverImg: form.coverImg.trim() || null,
    content: form.content,
    days: form.days,
    cost: form.cost,
  }
}

async function confirmWithdraw(action: 'DRAFT' | 'SUBMIT'): Promise<boolean> {
  if (!isApprovedEditing.value) return true
  const text =
    action === 'DRAFT'
      ? '该攻略当前为「已通过」状态。保存即撤回为草稿，并立即从前台下线（浏览量、点赞、收藏、评论计数保留，不归零）。确定撤回并保存吗？'
      : '该攻略当前为「已通过」状态。提交审核会先撤回为草稿再进入待审核，审核通过前前台不可见（四项计数保留）。确定继续吗？'
  try {
    await ElMessageBox.confirm(text, '编辑即撤回确认', {
      type: 'warning',
      confirmButtonText: '确认撤回',
      cancelButtonText: '取消',
    })
    return true
  } catch {
    return false
  }
}

async function submit(action: 'DRAFT' | 'SUBMIT') {
  if (savingAction.value) return
  clearErrors()
  const issue = action === 'DRAFT' ? validateDraft(form) : validateSubmit(form)
  if (issue) {
    showIssue(issue)
    return
  }
  if (!(await confirmWithdraw(action))) return

  savingAction.value = action
  try {
    const payload = buildPayload(action)
    const result = isEdit.value
      ? await updateArticle(editId.value, payload)
      : await createArticle(payload)
    if (action === 'SUBMIT') {
      ElMessage.success(result.status === 1 ? '已提交审核，等待管理员审核' : '保存成功')
    } else {
      ElMessage.success('草稿已保存')
    }
    await router.push({ path: '/user/profile', query: { tab: 'articles' } })
  } catch (e) {
    showError(e)
  } finally {
    savingAction.value = null
  }
}
</script>

<template>
  <div class="page">
    <AppHeader />

    <main class="content">
      <el-result v-if="notFound" icon="warning" title="攻略不存在" sub-title="该攻略可能已被删除">
        <template #extra>
          <el-button type="primary" @click="router.replace({ path: '/user/profile', query: { tab: 'articles' } })">
            返回我的发布
          </el-button>
        </template>
      </el-result>

      <el-result v-else-if="forbidden" icon="error" title="无权限操作该攻略" sub-title="只能编辑本人发布的攻略">
        <template #extra>
          <el-button type="primary" @click="router.replace('/')">回到首页</el-button>
        </template>
      </el-result>

      <el-result
        v-else-if="locked"
        icon="info"
        title="攻略待审核中，暂不可编辑"
        sub-title="待审核期间编辑、提交与删除均被锁定，请等待管理员审核完成"
      >
        <template #extra>
          <el-button type="primary" @click="router.replace({ path: '/user/profile', query: { tab: 'articles' } })">
            返回我的发布
          </el-button>
        </template>
      </el-result>

      <template v-else>
        <div class="page-head">
          <el-button link type="primary" @click="router.back()">← 返回</el-button>
          <h1>{{ isEdit ? '编辑攻略' : '发布攻略' }}</h1>
          <el-tag v-if="isEdit" :type="statusMeta(currentStatus).type">当前状态：{{ statusMeta(currentStatus).label }}</el-tag>
        </div>

        <el-alert
          v-if="isEdit && (currentStatus === 3 || currentStatus === 4)"
          type="error"
          :closable="false"
          show-icon
          :title="`${currentStatus === 3 ? '驳回理由' : '下架原因'}：${currentRejectReason || '（无）'}`"
          description="修改后可点击「提交审核」重新进入待审；也可先存为草稿。"
        />
        <el-alert
          v-if="isApprovedEditing"
          type="warning"
          :closable="false"
          show-icon
          title="该攻略当前已通过审核：编辑保存即「编辑即撤回」"
          description="保存草稿会立即撤回为草稿并从前台下线；提交审核则组合提交进入待审。浏览量、点赞、收藏、评论计数保留不归零。"
        />
        <el-alert
          v-if="!isEdit || currentStatus === 0"
          type="info"
          :closable="false"
          show-icon
          title="草稿只需填写标题；提交审核前需补全目的地、1–3 个标签、封面图与正文"
        />

        <el-card v-loading="loading" shadow="never" class="form-card">
          <el-form label-position="top" @submit.prevent>
            <el-form-item label="标题" required>
              <el-input
                v-model="form.title"
                :maxlength="LIMITS.titleMax"
                show-word-limit
                placeholder="1–50 个字符，例如：三亚五日自由行"
              />
              <div v-if="fieldErrors.title" class="field-error">{{ fieldErrors.title }}</div>
            </el-form-item>

            <el-form-item label="目的地">
              <el-select v-model="form.destinationId" clearable placeholder="请选择目的地（提交审核必选）">
                <el-option v-for="d in destinationOptions" :key="d.id" :label="d.name" :value="d.id" />
              </el-select>
              <div v-if="fieldErrors.destinationId" class="field-error">{{ fieldErrors.destinationId }}</div>
            </el-form-item>

            <el-form-item label="标签（1–3 个）">
              <el-select
                :model-value="form.tagIds"
                multiple
                placeholder="请选择标签（提交审核必选 1–3 个）"
                class="full"
                @update:model-value="(value: number[]) => { form.tagIds = value; onTagsChange(value) }"
              >
                <el-option v-for="t in tagOptions" :key="t.id" :label="t.name" :value="t.id" />
              </el-select>
              <div v-if="fieldErrors.tagIds" class="field-error">{{ fieldErrors.tagIds }}</div>
            </el-form-item>

            <el-form-item label="封面图">
              <div class="cover-row">
                <div class="cover-preview">
                  <SafeImage :src="form.coverImg" alt="封面图" />
                </div>
                <div class="cover-actions">
                  <el-upload
                    :show-file-list="false"
                    accept="image/jpeg,image/png,image/webp"
                    :http-request="uploadCover"
                  >
                    <el-button :loading="uploadingCover">{{ form.coverImg ? '更换封面' : '上传封面' }}</el-button>
                  </el-upload>
                  <el-button v-if="form.coverImg" link type="danger" @click="form.coverImg = ''">移除封面</el-button>
                  <span class="hint">jpg / png / webp，≤ 5MB；未上传时列表显示占位图</span>
                </div>
              </div>
              <div v-if="fieldErrors.coverImg" class="field-error">{{ fieldErrors.coverImg }}</div>
            </el-form-item>

            <el-form-item label="正文（支持富文本与正文配图）">
              <RichTextEditor v-model="form.content" />
              <div v-if="fieldErrors.content" class="field-error">{{ fieldErrors.content }}</div>
            </el-form-item>

            <div class="two-col">
              <el-form-item label="行程天数（可选 1–365 天）">
                <el-input-number
                  :model-value="form.days ?? undefined"
                  :min="LIMITS.daysMin"
                  :max="LIMITS.daysMax"
                  :step="1"
                  :controls="false"
                  placeholder="如 5"
                  class="full"
                  @update:model-value="(v: number | undefined) => (form.days = normalizeOptionalNumber(v))"
                />
                <div v-if="fieldErrors.days" class="field-error">{{ fieldErrors.days }}</div>
              </el-form-item>
              <el-form-item label="人均花费（可选 0–999999 元）">
                <el-input-number
                  :model-value="form.cost ?? undefined"
                  :min="LIMITS.costMin"
                  :max="LIMITS.costMax"
                  :step="100"
                  :controls="false"
                  placeholder="如 2000"
                  class="full"
                  @update:model-value="(v: number | undefined) => (form.cost = normalizeOptionalNumber(v))"
                />
                <div v-if="fieldErrors.cost" class="field-error">{{ fieldErrors.cost }}</div>
              </el-form-item>
            </div>
          </el-form>
        </el-card>

        <!-- 纵向单页 + 吸底双动作条（GDD §6.3 / FR-ART-01） -->
        <div class="action-bar">
          <el-button @click="router.back()">取消</el-button>
          <el-button :loading="savingAction === 'DRAFT'" :disabled="!!savingAction" @click="submit('DRAFT')">
            {{ isApprovedEditing ? '撤回为草稿' : '存草稿' }}
          </el-button>
          <el-button
            type="primary"
            :loading="savingAction === 'SUBMIT'"
            :disabled="!!savingAction"
            @click="submit('SUBMIT')"
          >
            提交审核
          </el-button>
        </div>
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
  max-width: 920px;
  margin: 0 auto;
  padding: 24px 24px 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 360px;
}
.page-head {
  display: flex;
  align-items: center;
  gap: 14px;
}
.page-head h1 {
  margin: 0;
  font-size: 22px;
  color: #303133;
}
.form-card :deep(.el-card__body) {
  padding: 20px 24px 8px;
}
.full {
  width: 100%;
}
.cover-row {
  display: flex;
  align-items: center;
  gap: 18px;
}
.cover-preview {
  width: 200px;
  height: 124px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #ebeef5;
  flex-shrink: 0;
}
.cover-actions {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
}
.hint {
  font-size: 12px;
  color: #909399;
}
.two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 18px;
}
.field-error {
  width: 100%;
  margin-top: 4px;
  color: #f56c6c;
  font-size: 12px;
  line-height: 1.4;
}
.action-bar {
  position: sticky;
  bottom: 0;
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 14px 20px;
  background: #fff;
  border-top: 1px solid #ebeef5;
  border-radius: 10px 10px 0 0;
  box-shadow: 0 -4px 14px rgba(0, 0, 0, 0.05);
  z-index: 5;
}
</style>