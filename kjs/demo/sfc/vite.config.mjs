import vue from "@vitejs/plugin-vue"
import { kotlinJs } from "@evil-kt/kjs/vite"
import { kvueSfc } from "@icecreamqaq/kvue/vite"

export default { plugins: [kvueSfc(), kotlinJs(), vue()] }
