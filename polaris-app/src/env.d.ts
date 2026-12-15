/// <reference types="vite/client" />

declare module '*.vue' {
  import { DefineComponent } from 'vue'
  // eslint-disable-next-line @typescript-eslint/no-explicit-any, @typescript-eslint/ban-types
  const component: DefineComponent<{}, {}, any>
  export default component
}

interface ImportMetaEnv {
  readonly VITE_API_BASE?: string
  readonly VITE_SSO_WEB?: string
  readonly VITE_CLIENT_ID?: string
  readonly VITE_REDIRECT_URI?: string
  readonly VITE_CALLBACK_SCHEME?: string
  readonly VITE_CERT_PINS?: string
  readonly VITE_BIOMETRIC_ENABLED?: string
  readonly VITE_APP_ACCESS_ENABLED?: string
  readonly VITE_MAX_RETRIES?: string
  readonly VITE_OFFLINE_TTL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

/** 条件编译下 plus 全局对象（App-PLUS） */
declare const plus: any
