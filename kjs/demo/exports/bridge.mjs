import {mkdirSync,writeFileSync,readFileSync} from "node:fs"
import {execFileSync} from "node:child_process"
import {createRequire} from "node:module"
import {build} from "vite"
import vue from "@vitejs/plugin-vue"

const require=createRequire(import.meta.url)
const outDir="roundtrip"
mkdirSync(outDir,{recursive:true})
writeFileSync("tsconfig.bridge.json",JSON.stringify({
  compilerOptions:{module:"esnext",moduleResolution:"bundler",target:"es2022",skipLibCheck:true,strict:true,types:[],
    declaration:true,emitDeclarationOnly:true,outDir},vueCompilerOptions:{strictTemplates:true},files:["Bridge.vue"]
}))
execFileSync(process.execPath,["-e",'require(process.argv[1]).run(require.resolve("typescript/lib/tsc.js"))',
  process.env.VUE_TSC || require.resolve("vue-tsc"),"-p","tsconfig.bridge.json"],{stdio:"inherit"})
const types=readFileSync(outDir+"/Bridge.vue.d.ts","utf8")
if (types.includes("widgets.mjs") || types.includes(".kjs/")) throw Error("Wrapper leaked producer paths")
await build({configFile:false,plugins:[vue()],logLevel:"warn",build:{outDir,emptyOutDir:false,
  lib:{entry:"Bridge.vue",formats:["es"],fileName:()=>"bridge.mjs"},rollupOptions:{external:["vue"]}}})
writeFileSync(outDir+"/package.json",JSON.stringify({name:"roundtrip",version:"1.0.0",type:"module",
  types:"./Bridge.vue.d.ts",main:"./bridge.mjs",peerDependencies:{vue:"^3.5.0"}}))
