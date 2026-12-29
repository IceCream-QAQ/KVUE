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
node kjs/dual.mjs --verify-only --browser
```

PR、master 和正式标签使用相同的公开上游依赖。应用从 npm 安装 `@evil-kt/kjs@0.0.7`，Gradle 从 Maven Central 直接解析 `com.evil-kt.kjs:kjs-annotations:0.0.7` 和 JS 变体。这两个模块不经过 CI 的 Google 镜像，以免新版本尚未同步。KVUE 自身始终使用同一次构建的两份归档。PR 只验收，不发布或部署。发版前核对独立 KMP、npm、浏览器、插件和版本矩阵，保留运行编号与归档。

## 正式标签自动发布

将 `vX.Y.Z` 正式标签推送到 `IceCream-QAQ/KVUE` 后，[构建与发布](../.github/workflows/ci.yml) 按以下顺序运行。

1. CI 从同一次构建生成 Maven 和 npm 归档，通过独立 KMP、kjs 消费端、浏览器、IDEA 插件和 Kotlin 版本矩阵验收。
2. 签名并发布 Maven 构件，等待 Central 报告 `PUBLISHED`。上传完成或校验通过时仍需继续等待。
3. 核对标签提交和本次运行的 `kvue-npm` 归档，检查包名、仓库、版本、公开范围、对等依赖和 SHA-256，查询 npm 状态并离线预演。
4. 仅在版本尚未发布时，上传作业重新下载同一归档，复核 SHA-256，再用 `npm publish --provenance` 发布到 `latest`。全程跳过包脚本。

PR、`master` 和预发布标签（如 `v0.0.3-RC1`）均不会自动发布 npm。只有上传作业有 `id-token: write`。在 [npm 可信发布](https://docs.npmjs.com/trusted-publishers/) 中将 `@icecreamqaq/kvue` 绑定到 `IceCream-QAQ/KVUE`、工作流文件 `ci.yml`、环境 `npm`，允许直接发布。GitHub 的 `npm` 环境只允许 `v*.*.*` 标签部署。使用 GitHub 托管的运行器和 Node 24，无需配置 `NPM_TOKEN`。

## 预演与失败恢复

Central 尚未成功时，先检查 [Portal 部署](https://central.sonatype.com/publishing/deployments) 和工作流记录。若已成功且仅 npm 失败，保留原始标签和运行编号。进入 **Actions → 构建与发布 → Run workflow**，填写 `run_id` 和 `tag`，保持 `publish=false`，在 `master` 预演。下面以 0.0.3 的原始运行说明参数，归档保留 30 天。

```sh
gh workflow run ci.yml --ref master -f run_id=52428309662 -f tag=v0.0.3 -f publish=false
```

工作流会检查原仓库、工作流路径、标签推送事件、提交，以及双栈验收与 Central 的成功记录。同版本 SHA-512 一致时报告 `published` 并跳过，尚无该版本时报告 `ready`。内容不一致、无法确认 registry 状态、归档损坏或过期时停止。不要重编替换归档。

仅当预演为 `ready` 且需要补发时，选择包含本工作流的**原版本标签**运行，使用相同输入并启用 `publish`。将 `TAG` 和 `RUN_ID` 设置为相应的标签与原始运行编号。

```sh
gh workflow run ci.yml --ref "${TAG:?}" -f run_id="${RUN_ID:?}" -f tag="$TAG" -f publish=true
```

指定 npm 参数后只处理已有归档，跳过构建、Central、快照与文档部署。留空时保留原有手动构建流程。发布后在新工程从公开仓库安装相同版本验证。
