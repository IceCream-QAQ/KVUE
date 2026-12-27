import { defineConfig } from "vite"
import vue from "@vitejs/plugin-vue"
import { kotlinJs } from "@evil-kt/kjs/vite"

export default defineConfig({
  plugins: [kotlinJs(), vue()],
  optimizeDeps: { include: ["vue", "element-plus"] }
})
