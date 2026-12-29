import { createApp } from 'vue'
import { createPinia } from 'pinia'
import Antd from 'ant-design-vue'
import 'ant-design-vue/dist/reset.css'
import App from './App.vue'
import { withAiGenericForm } from '@shared/utils/aiFormBoot'
import router from './router'
import './styles/global.css'
import '@shared/styles/responsive.css'

const app = createApp(withAiGenericForm(App))

app.use(createPinia())
app.use(router)
app.use(Antd)

app.mount('#app')
