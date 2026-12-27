import assert from "node:assert/strict"
import {spawnSync} from "node:child_process"
import {copyFileSync,cpSync,mkdtempSync,rmSync} from "node:fs"
import {tmpdir} from "node:os"
import {join} from "node:path"

const root=mkdtempSync(join(tmpdir(),"kvue-kmp-negative-"))
const base=import.meta.dirname
try {
  for(const name of ["settings.gradle.kts","build.gradle.kts","gradle.properties","vendor","src"])
    cpSync(join(base,name),join(root,name),{recursive:true})
  copyFileSync(join(base,"RejectPicker.kt.txt"),join(root,"src/jsMain/kotlin/RejectPicker.kt"))
  const wrapper=process.platform==="win32"?"gradlew.bat":"gradlew"
  const result=spawnSync(join(base,wrapper),["--offline","--no-daemon","--max-workers=2","--console=plain","compileKotlinJs"],
      {cwd:root,encoding:"utf8"})
  if(result.error)throw result.error
  const out=result.stdout+result.stderr
  assert.notEqual(result.status,0)
  assert.match(out,/RejectPicker\.kt:4:\d+.*(?:parameter|argument).*rows/i)
  assert.match(out,/RejectPicker\.kt:6:\d+.*(?:mismatch|expected)/i)
  assert.match(out,/RejectPicker\.kt:8:\d+.*(?:reassigned|read-only|immutable)/i)
  console.log("KMP rejected missing required prop and incompatible event callback")
} finally { rmSync(root,{recursive:true,force:true}) }
