/// <reference types="vite/client" />

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<{}, {}, any>
  export default component
}

/** WangEditor 的 Vue 适配包没有在 package.json exports 中暴露类型声明，这里补一份最小声明。 */
declare module '@wangeditor/editor-for-vue' {
  export const Editor: any
  export const Toolbar: any
}
