import { createApp } from 'vue'
import App from './App.vue'
import { withAiGenericForm } from '@shared/utils/aiFormBoot'
import router from './router'
import './styles.css'
import { initTheme } from './theme'

initTheme()
createApp(withAiGenericForm(App)).use(router).mount('#app')
