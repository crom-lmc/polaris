import { createSSRApp } from "vue";
import App from "./App.vue";
import { applyPageChrome } from "@/services/theme";

export function createApp() {
  const app = createSSRApp(App);
  // 每个页面「显示时」第一时间同步原生 chrome。
  // setNavigationBarColor 只作用于当前页且需等页面创建后调用；onShow 早于路由
  // 拦截器的 complete（动画结束后才触发），配合 duration:0 关掉渐变，
  // 让深色模式首帧即为深色，消除「白→黑」的过渡过程。
  app.mixin({
    onShow() {
      applyPageChrome();
    },
  } as Record<string, unknown>);
  return {
    app,
  };
}
