// Run against two explicit archives. Do not install a development branch or
// silently substitute an older published CLI when testing the new hook.
import {execFileSync} from "node:child_process"
import {cpSync,mkdtempSync,rmSync} from "node:fs"
import {tmpdir} from "node:os"
import {join} from "node:path"
const [kjs,kvue]=process.argv.slice(2)
if (!kvue || !kjs) throw Error("Pass the kjs and KVUE npm archives")
const cwd=mkdtempSync(join(tmpdir(),"kvue-components-"))
try {
  for (const name of ["controls","src","package.json","index.html","kotlin.json","vite.config.mjs","reject.mjs","browser.mjs"])
    cpSync(join(import.meta.dirname,name),join(cwd,name),{recursive:true})
  cpSync(kjs,join(cwd,"kjs.tgz"))
  cpSync(kvue,join(cwd,"kvue.tgz"))
  const npm=(...args)=>execFileSync("npm",args,{cwd,stdio:"inherit"})
  npm("install","--ignore-scripts","--no-audit","--no-fund")
  for (const task of ["check","build","test"]) npm("run",task)
} finally { rmSync(cwd,{recursive:true,force:true}) }
