# KVUE 双渠道发布

## 生成与验证

[主工作流](../.github/workflows/ci.yml)用同一次 Gradle 构建的 Maven 文件仓库生成 `kvue-maven` 和 `kvue-npm`。`KVUE_INPUT_MAVEN` 指向现有仓库时，`packKjs` 只读取已编译文件及处理器需要的 KotlinPoet 依赖，跳过再次生成框架模块。快照的时间戳和构建号取自各模块的 `maven-metadata.xml`。归档保留原始二进制和 SHA-256。

在 KVUE 根目录可重放相同路径。需要 JDK 21、Node 24、Chrome 和可解析的 `playwright-core`，测试入口见 [双栈说明](README.md)。

```sh
export ORG_GRADLE_PROJECT_kvueVersion="$(bash tools/snapshot-version.sh)"
export KVUE_INPUT_MAVEN="$PWD/.gradle/kvue-demo-repository"
./gradlew --init-script tools/publish-demo.gradle -Pkvue.exposeGeneratedSources=true publishAllPublicationsToKvueDemoRepository :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
./gradlew packKjs
node --test kjs/distribution.test.mjs kjs/release.test.mjs
node kjs/dual.mjs --verify-only --browser --kjs-release /path/to/kjs/release
```

PR 只使用固定提交的候选工具链，不上传到 Maven 或 npm，也不部署站点。正式标签和 master 快照从公开仓库解析依赖。正式发布前请在干净环境确认 `@evil-kt/kjs@0.0.6`、`com.evil-kt.kjs:kjs-annotations:0.0.6` 及其 JS 变体均可解析。移除本地覆盖，使用不带 `--kjs-release` 的双端验收。核对独立 KMP、npm、浏览器、插件和版本矩阵，保留运行编号与两份归档。

## 正式投递

1. 确认有权向 `@icecreamqaq` 发布公开包。首包如需人工引导，只使用已验证的标签归档，按 npm 授权要求操作。后续可信发布在 npm 指向 `IceCream-QAQ/KVUE` 的 `npm-publish.yml` 和 GitHub `npm` 环境。配置环境审核者和可用分支，保护发布权限。
2. 使用既有正式标签流程。标签构建通过双端验收和版本矩阵后，由 Central 作业签名和上传。不要从开发分支重新打包。记录成功的标签 CI 运行编号。
3. 从 master 手动运行[归档投递工作流](../.github/workflows/npm-publish.yml)，输入 `tag` 和 `run_id`。首次保留 `publish=false`。工作流检查仓库、工作流、标签、提交、关键任务、包名、版本、公开范围、对等依赖和摘要。使用 npm 的 dry-run 核对内容。
4. 预演正确且已授权发布后，使用同一编号和标签启用 `publish`。只有此步骤的发布作业能申请 OIDC 身份。它重新下载原始归档并核对验证作业记录的 SHA-256，跳过生命周期脚本。发布后在新工程安装相同版本，禁止使用本地替代仓库做公开交付证明。

## 失败恢复

- Central 尚未成功时先按原工作流定位部署，避免重复上传。未通过 Central 检查的运行不能进入 npm 发布。
- npm 失败或响应不确定时，保留同一份归档，先用原编号重新运行验证。已存在且 SHA-512 相同的版本直接跳过。版本相同但内容不同、registry 状态不明确或归档损坏均停止。不要覆盖已发布版本。
- 归档保留 30 天。提前保留发布记录和原始文件，若已过期且来源无法验证，不要用重编文件冒充已验收版本。
