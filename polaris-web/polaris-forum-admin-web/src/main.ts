import { createApp } from 'vue'
import { createPinia } from 'pinia'
import Antd from 'ant-design-vue'
import App from './App.vue'
import { withAiGenericForm } from '@shared/utils/aiFormBoot'
import router from './router'
import 'ant-design-vue/dist/reset.css'
import './styles/global.css'
import '@shared/styles/responsive.css'

createApp(withAiGenericForm(App)).use(createPinia()).use(router).use(Antd).mount('#app')
