import { createApp } from 'vue'
import { createPinia } from 'pinia'
import Antd from 'ant-design-vue'
import 'ant-design-vue/dist/reset.css'
import './styles/theme.css'
import '@shared/styles/responsive.css'
import App from './App.vue'
import { withAiGenericForm } from '@shared/utils/aiFormBoot'
import router from './router'

const app = createApp(withAiGenericForm(App))
app.use(createPinia())
app.use(router)
app.use(Antd)
app.mount('#app')
