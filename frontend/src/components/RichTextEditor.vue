<script setup lang="ts">
/**
 * 轻量富文本编辑器（P0 不引入第三方编辑器依赖）：contenteditable + 浏览器基本排版命令，
 * 图片经 /api/file/upload 上传后插入，正文配图前端拦截 ≤20 张（GDD §0.4）。
 * 入库与展示的 XSS 过滤由后端 HtmlSanitizer 白名单兜底（FR-ART-01）。
 */
import { onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { uploadImage } from '@/api/file'
import { showError } from '@/api/http'
import { LIMITS, countBodyImages } from '@/utils/articleForm'

const props = defineProps<{ modelValue: string }>()
const emit = defineEmits<{ (e: 'update:modelValue', value: string): void }>()

const editorRef = ref<HTMLDivElement | null>(null)
const fileInputRef = ref<HTMLInputElement | null>(null)
const uploading = ref(false)
const imageCount = ref(0)

function syncFromDom() {
  const inner = editorRef.value?.innerHTML ?? ''
  imageCount.value = countBodyImages(inner)
  emit('update:modelValue', inner)
}

watch(
  () => props.modelValue,
  (value) => {
    if (editorRef.value && value !== editorRef.value.innerHTML) {
      editorRef.value.innerHTML = value || ''
      imageCount.value = countBodyImages(value || '')
    }
  },
)

onMounted(() => {
  if (editorRef.value) {
    editorRef.value.innerHTML = props.modelValue || ''
    imageCount.value = countBodyImages(props.modelValue || '')
  }
})

function exec(command: string, value?: string) {
  editorRef.value?.focus()
  document.execCommand(command, false, value)
  syncFromDom()
}

function insertImage(url: string) {
  editorRef.value?.focus()
  document.execCommand('insertImage', false, url)
  editorRef.value?.querySelectorAll('img').forEach((img) => {
    img.setAttribute('alt', '正文图片')
    img.style.maxWidth = '100%'
  })
  syncFromDom()
}

async function onPickImage(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (imageCount.value >= LIMITS.bodyImageMax) {
    ElMessage.warning('正文配图最多 20 张')
    return
  }
  uploading.value = true
  try {
    const url = await uploadImage(file)
    insertImage(url)
  } catch (e) {
    showError(e)
  } finally {
    uploading.value = false
  }
}

/** 粘贴统一转纯文本，避免带入外部样式与不可控标签；图片走工具栏上传。 */
function onPaste(event: ClipboardEvent) {
  event.preventDefault()
  const text = event.clipboardData?.getData('text/plain') ?? ''
  document.execCommand('insertText', false, text)
  syncFromDom()
}
</script>

<template>
  <div class="rte">
    <div class="rte-toolbar">
      <button type="button" title="加粗" @click="exec('bold')"><b>B</b></button>
      <button type="button" title="斜体" @click="exec('italic')"><i>I</i></button>
      <button type="button" title="小标题" @click="exec('formatBlock', 'H2')">H2</button>
      <button type="button" title="正文段落" @click="exec('formatBlock', 'P')">正文</button>
      <button type="button" title="无序列表" @click="exec('insertUnorderedList')">• 列表</button>
      <button type="button" title="有序列表" @click="exec('insertOrderedList')">1. 列表</button>
      <button type="button" :disabled="uploading" @click="fileInputRef?.click()">
        {{ uploading ? '上传中…' : '插入图片' }}
      </button>
      <span class="rte-count">配图 {{ imageCount }}/{{ LIMITS.bodyImageMax }}</span>
    </div>
    <div
      ref="editorRef"
      class="rte-body"
      contenteditable="true"
      data-placeholder="请输入攻略正文（支持加粗、小标题、列表与插入图片）"
      @input="syncFromDom"
      @paste="onPaste"
    />
    <input
      ref="fileInputRef"
      type="file"
      accept="image/jpeg,image/png,image/webp"
      hidden
      @change="onPickImage"
    />
  </div>
</template>

<style scoped>
.rte {
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  overflow: hidden;
  background: #fff;
}
.rte-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  border-bottom: 1px solid #ebeef5;
  background: #f8fafc;
}
.rte-toolbar button {
  border: 1px solid #dcdfe6;
  background: #fff;
  border-radius: 4px;
  padding: 3px 10px;
  font-size: 13px;
  color: #303133;
  cursor: pointer;
}
.rte-toolbar button:hover {
  border-color: #409eff;
  color: #409eff;
}
.rte-toolbar button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}
.rte-count {
  margin-left: auto;
  font-size: 12px;
  color: #909399;
}
.rte-body {
  min-height: 280px;
  max-height: 620px;
  overflow-y: auto;
  padding: 14px 16px;
  outline: none;
  line-height: 1.8;
  font-size: 14px;
  color: #303133;
}
.rte-body:empty::before {
  content: attr(data-placeholder);
  color: #a8abb2;
  pointer-events: none;
}
.rte-body :deep(img) {
  max-width: 100%;
  display: block;
  margin: 8px 0;
}
</style>