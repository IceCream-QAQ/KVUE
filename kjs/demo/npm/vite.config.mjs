import {kotlinJs} from "@evil-kt/kjs/vite"
import vue from "@vitejs/plugin-vue"
export default {plugins:[vue(),kotlinJs()], optimizeDeps:{include:["vue"]}}
