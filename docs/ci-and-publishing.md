# 持续集成与包发布

[构建与发布工作流](../.github/workflows/ci.yml) 在推送到 `master`、向 `master` 提交拉取请求、推送版本标签或从 GitHub Actions 页面手动运行时执行。

## 构建流程

| 作业 | 执行内容 |
| --- | --- |
| 检查与打包 | 使用 JDK 21 执行主工程和 Gradle 插件检查，将 Maven 产物写入临时仓库，再从该仓库生成 npm 归档和摘要 |
| 独立 KMP 与 kjs 双栈验收 | 下载同一次构建的 `kvue-maven` 和 `kvue-npm`，核对共用构件、类型检查、浏览器交互与热更新 |
| Kotlin 兼容性 | 从上述仓库下载同一批产物，在六个 Kotlin 版本上分别验证依赖、KSP、生产运行和错误诊断 |
| IDEA 插件 | 使用 2026.1 首发 SDK 编译，在四个 IDEA 环境运行测试，完成结构和二进制兼容性校验后上传同一个 ZIP |
| 发布 GitHub Packages 快照 | `master` 推送或手动运行 `master`，检查成功后发布同一快照版本的全部 Maven 产物 |
| 部署文档站到 EdgeOne Pages | 原仓库配置项目名后，`master` 推送或手动运行 `master`，检查成功后首次上线，后续仅部署到预览环境 |
| 发布 Maven Central | 原仓库推送版本标签，所有检查成功后签名、上传并等待自动发布完成 |
| 发布 npm | 原仓库推送正式标签 `vX.Y.Z` 且 Central 已报告 `PUBLISHED` 后，复用双栈验收通过的 npm 归档 |

GitHub Actions 在运行 Gradle 前为当前运行器和 TestKit 的独立环境安装[初始化脚本](../.github/gradle/central-mirror.init.gradle)。为避免新版本同步延迟，`com.evil-kt.kjs` 下的 `kjs-annotations` 和 `kjs-annotations-js` 直接从 Maven Central 获取。其他 Central 依赖仍通过 [Google Cloud 镜像](https://docs.cloud.google.com/docs/buildpacks/java) 获取。兼容性测试只从本次构建的临时仓库读取 KVUE 组件。

Kotlin 兼容性矩阵最多同时运行两个版本。Gradle 从 Maven Central 或上述镜像下载依赖或查询元数据时若收到 HTTP 429，兼容性脚本会等待 20 秒后重试当前 Gradle 命令，再次限流时等待 60 秒后做最后一次尝试。编译错误和负例诊断仍按原有条件检查。

拉取请求只检查和生成构建产物。手动运行标签会检查正式版产物，但不会发布到 Central。CNB 发布流程保持独立。

检查阶段显式使用 `kvue.exposeGeneratedSources=false`，覆盖 IDEA 插件使用的构建模式；生成 Maven 源码包时显式设为 `true`。
发布作业失败会使本次工作流失败，已经生成的 IDEA 插件产物仍可下载。GitHub Packages 按模块上传，失败时可能已有部分包上传。

## 测试包版本

非标签构建通过 [快照版本脚本](../tools/snapshot-version.sh) 为 [仓库版本](../gradle/kvue.version) 添加一次 `-SNAPSHOT` 后缀。例如，`0.0.3` 和 `0.0.3-SNAPSHOT` 均生成 `0.0.3-SNAPSHOT`。GitHub Actions 将同一版本传给检查、Maven 和 npm 打包、消费工程、IDEA 插件和 GitHub Packages 发布作业。Gradle 插件标记也指向这个快照版本。

本地默认版本保持不变。要在本地复现测试包构建，可在仓库根目录运行 `export ORG_GRADLE_PROJECT_kvueVersion="$(bash tools/snapshot-version.sh)"`，然后执行下方的本地打包和消费工程验证。完成后运行 `unset ORG_GRADLE_PROJECT_kvueVersion`。

## 部署文档站到 EdgeOne Pages

在目标工作空间的 [EdgeOne 控制台创建 API Token](https://pages.edgeone.ai/zh/document/api-token)，然后在原仓库的 **Settings → Secrets and variables → Actions** 中配置以下仓库级参数。建议先保存密钥，再设置项目名。

| 类型 | 名称 | 取值 |
| --- | --- | --- |
| Secret | `EDGEONE_API_TOKEN` | 必填。使用目标工作空间的 API Token，只有最后一步部署会读取它。 |
| Variable | `EDGEONE_PROJECT_NAME` | 必填。例如 `kvue-docs`。未设置时跳过整个部署作业。项目不存在时自动创建，同名项目需要使用直接上传模式。 |
| Variable | `EDGEONE_PROJECT_AREA` | 可选。仅在新建项目时生效，留空使用平台默认值。`mainland` 为中国大陆，`overseas` 为全球（不含中国大陆），`global` 为全球。 |

在 **Actions → 构建与发布 → Run workflow** 选择 `master` 可以手动触发。PR、标签和派生仓库都不会部署文档站。作业使用 JDK 21、Node.js 22 和 Bun 1.3.6 执行 `bun run build`，校验完成后直接上传 `docs/.vitepress/dist/`，包含中英文文档、Dokka、中文 Playground 和可选的 K2 编译器资源。站点部署在域名根路径。

[部署脚本](../tools/edgeone/deploy.mjs) 通过 [EdgeOne SDK](https://pages.edgeone.ai/zh/document/sdk-deployment) 查询项目记录。\
仓库使用中国站工作空间签发的令牌，[SDK 客户端](../tools/edgeone/run.mjs) 固定使用 `region: 'china'`，不会回退到国际站。\
`EDGEONE_PROJECT_AREA` 仅控制新项目的加速范围，不影响 API 区域。

- 新项目、空项目或首次上线明确失败时，部署到 `Production`。成功后本轮结束。
- 项目已有成功的生产部署或预览记录时，后续只部署到 `Preview`。预览失败不会覆盖线上版本。
- 遇到 HTTP 408、429、5xx（含 522）或临时网络错误时，各阶段最多重试 4 次，依次等待 10、30、60、120 秒。鉴权失败、参数错误和部署明确失败时直接停止。
- 创建项目失败后先按名称查询。上传完成但未收到部署 ID 时，重试前核对最新部署记录，记录发生变化或无法确认时停止。取得部署 ID 后仅重试同一部署的状态查询，等待上限为 15 分钟。
- 重试耗尽、首次上线仍在进行或状态无法判断时，停止部署并检查 EdgeOne 控制台。工作流按分支串行执行，避免两次首次部署同时运行。

部署结果和部署 ID 可在 Actions 摘要中查看。带临时访问签名的链接请从 EdgeOne 控制台打开。更换项目名或令牌所属工作空间会改变部署目标，请先核对新目标是否需要首次上线。

## 发布 Maven Central

### 首次配置

1. 在 [Central Portal](https://central.sonatype.com/publishing/namespaces) 确认账号有 `com.icecreamqaq` 或 `com.icecreamqaq.kvue` 的发布权限。在 [User Tokens](https://central.sonatype.com/usertoken) 创建令牌，保存它生成的用户名和密码。
2. 准备可签名的 GPG 主密钥。如果旧私钥遗失，可以新建一把。下面的命令在 macOS 或 Linux 上执行，请先换成你愿意公开的名字和邮箱，按提示设置独立的密钥口令。

   ```bash
   gpg --quick-generate-key "Your Name <you@example.com>" rsa4096 sign 2y
   gpg --list-secret-keys --fingerprint
   ```

3. 将下面的 `FPR` 替换为新主密钥的完整指纹，仅向 [Central 支持的公钥服务器](https://central.sonatype.org/publish/requirements/gpg/) 发送公钥。确认公钥已可查询后再发布。请离线加密备份私钥、口令和吊销证书，并在密钥到期前更新。

   ```bash
   FPR='新主密钥的完整指纹'
   gpg --keyserver hkps://keyserver.ubuntu.com --send-keys "$FPR"
   gpg --keyserver hkps://keyserver.ubuntu.com --search-keys "$FPR"
   ```

4. 在仓库 **Settings → Environments** 创建 `maven-central` [环境](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments)。建议只允许 `v*.*.*` 标签部署，并通过仓库规则限制谁可以创建或更改这些标签。如需全自动发布，请勿在该环境启用人工审批。

| Environment secret | 值 |
| --- | --- |
| `MAVEN_CENTRAL_USERNAME` | Portal Token 生成的用户名 |
| `MAVEN_CENTRAL_PASSWORD` | 同一个 Token 生成的密码 |
| `SIGNING_KEY` | ASCII 装甲格式的完整私钥，包含首尾行和换行 |
| `SIGNING_PASSWORD` | 生成密钥时设置的口令 |

已登录 [GitHub CLI](https://cli.github.com/manual/gh_secret_set) 时，可以在仓库中用管道直接保存私钥，避免把密钥写进工程或打印到终端。其余三项按提示输入。

```bash
gpg --armor --export-secret-keys "$FPR" | gh secret set SIGNING_KEY --env maven-central
gh secret set SIGNING_PASSWORD --env maven-central
gh secret set MAVEN_CENTRAL_USERNAME --env maven-central
gh secret set MAVEN_CENTRAL_PASSWORD --env maven-central
```

### 版本和触发方式

[gradle/kvue.version](../gradle/kvue.version) 集中管理仓库默认版本。推送版本标签时，CI 去掉开头的 `v`，通过 `ORG_GRADLE_PROJECT_kvueVersion` 覆盖本次构建版本。标签不能包含 `SNAPSHOT`。发布正式版本后，可以把仓库版本更新为下一个开发版本，测试流水线会自动补齐后缀。

`0.0.3` 已发布到 [Maven Central](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvue-runtime/0.0.3) 和 [npm](https://www.npmjs.com/package/@icecreamqaq/kvue/v/0.0.3)。请勿移动或重推已发布标签。下一次正式发布时，把 `KVUE_RELEASE_VERSION` 设为尚未发布的新版本号（不含 `v`），在已通过检查的提交上执行。

```bash
git tag -a "v${KVUE_RELEASE_VERSION:?}" -m "KVUE ${KVUE_RELEASE_VERSION}"
git push origin "refs/tags/v${KVUE_RELEASE_VERSION:?}"
```

签名作业下载兼容性测试使用的同一个 `kvue-maven` 构建产物。[发布脚本](../tools/central.py) 校验 14 个坐标、POM、源码、Dokka API 文档和校验和，在临时密钥环中签名，然后一次上传一个 ZIP。只有签名步骤接触私钥，只有上传步骤接触 Portal Token。

工作流调用 [Central Publisher API](https://central.sonatype.org/publish/publish-portal-api/) 并设置 `publishingType=AUTOMATIC`。Central 校验通过后会自动上线，工作流等到 `PUBLISHED` 才成功。若校验失败，请看日志中的错误。若上传中断或等待超时，先到 [Deployments](https://central.sonatype.com/publishing/deployments) 核对部署 ID 和状态，再决定是否重跑。[已经发布的版本无法覆盖](https://central.sonatype.org/publish/requirements/immutability/)。

### npm 可信发布

推送正式版标签后，`ci.yml` 等待 Central 发布成功，核对标签提交和同一次构建的 `kvue-npm` 归档，再通过 GitHub 的 `npm` 环境以 OIDC 身份发布 [@icecreamqaq/kvue](https://www.npmjs.com/package/@icecreamqaq/kvue) 并附带来源证明。只有上传作业能请求身份令牌。预发布标签不会更新 npm 的 `latest`。

如需核验或补发，在 **构建与发布** 中填写原标签和运行编号。默认仅核验，补发必须从同一标签运行，跳过 Maven Central 和构建。详见[双渠道发布与失败恢复](../kjs/RELEASE.md)。

### 本地预检

使用 JDK 21 和 Python 3，在根目录运行。下面的命令只生成并检查本地文件，无需密钥。`-PkvueCentral=true` 会为 Kotlin/JVM 和 Kotlin/JS 生成 Dokka HTML 文档并打成 `-javadoc.jar`。纯 POM 的 Gradle 插件标记没有源码或文档包。

```bash
./gradlew --init-script tools/publish-demo.gradle --max-workers=2 \
  -PkvueCentral=true -Pkvue.exposeGeneratedSources=true \
  publishAllPublicationsToKvueDemoRepository \
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
python3 tools/central.py check "v$(cat gradle/kvue.version)"
node tools/kotlin-compatibility/verify.cjs
```

## 下载 IDEA 插件

打开仓库的 **Actions → 构建与发布 → 对应运行记录**，在构建摘要的插件下载链接或 **Artifacts** 中下载 `kvue-idea-<提交号>`。

解压下载的构建产物后，将里面的 `kvue-idea-<版本>.zip` 通过 IDEA 插件设置的「从磁盘安装插件」安装。插件安装包保留 30 天，测试报告保留 14 天。Marketplace 首次上架需要单独提交，详见 [KVUE 上架资料与审核说明](jetbrains-marketplace.md)。

## Maven 发布范围与认证

GitHub Packages 和 Maven Central 使用同一组发布坐标。

- `com.icecreamqaq.kvue:kvue-runtime` 及其 Kotlin/JS 目标包。
- `com.icecreamqaq.kvue:kvui` 及其 Kotlin/JS 目标包。
- `com.icecreamqaq.kvue:kvue-codegen-core`。
- `com.icecreamqaq.kvue:kvue-diagnostics-core` 及其 `kvue-diagnostics-core-jvm`、`kvue-diagnostics-core-js` 目标包。
- `com.icecreamqaq.kvue:kvue-ksp`。
- `com.icecreamqaq.kvue:kvue-compiler-plugin`。
- `com.icecreamqaq.kvue:kvue-compiler-plugin-kotlin-2.3.21` 和 `com.icecreamqaq.kvue:kvue-compiler-plugin-kotlin-2.4.0`。
- `com.icecreamqaq.kvue:kvue-gradle-plugin` 以及插件 ID `com.icecreamqaq.kvue` 对应的 Gradle 插件标记。

GitHub Packages 作业通过 `GITHUB_REPOSITORY` 确定发布地址，例如 `https://maven.pkg.github.com/icecream-qaq/kvue`。派生仓库运行时会使用派生仓库自身的地址。

只有 GitHub Packages 作业申请 `packages: write`，凭据使用 GitHub 自动提供的 `GITHUB_TOKEN`，无需另建发布密钥。普通构建不需要任何发布凭据。

如果仓库或组织策略限制令牌写入包，需要在 GitHub 侧允许该仓库工作流发布包。认证方式与快照支持见 [GitHub 官方 Gradle 包仓库说明](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-gradle-registry)。

## 在其他工程使用已发布的包

### Maven Central 正式版

使用 [KVUE 0.0.3 正式版](guide/start.md#在已有工程里使用)时，在 `settings.gradle.kts` 中为插件和项目依赖配置 `mavenCentral()`。将 KVUE 插件与 KVUI 依赖设为相同版本，无需 GitHub 凭据。

```kotlin
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement { repositories { mavenCentral() } }
```

### npm 正式版

在独立的 Vite 应用中按 [KJS 接入指南](guide/kjs.md)安装 `@icecreamqaq/kvue@0.0.3` 和 `@evil-kt/kjs@0.0.7`。验收公开依赖时，确认应用从 npm 解析两个包，避免示例的本地 `.tgz` 路径影响结果。

### GitHub Packages 开发版

GitHub 的 Maven 仓库读取包也需要认证。本地开发可设置 `GITHUB_ACTOR` 为 GitHub 用户名，`GITHUB_TOKEN` 为有 `read:packages` 权限的传统类型个人访问令牌（classic）；不要将令牌写入工程文件。其他仓库的工作流使用 `GITHUB_TOKEN` 时，需要有相应的包读取权限。

在消费工程的 `settings.gradle.kts` 中，同时为插件解析和普通依赖解析添加仓库：

```kotlin
pluginManagement {
    repositories {
        maven {
            url = uri("https://maven.pkg.github.com/icecream-qaq/kvue")
            credentials {
                username = providers.environmentVariable("GITHUB_ACTOR").orNull
                password = providers.environmentVariable("GITHUB_TOKEN").orNull
            }
            content { includeGroup("com.icecreamqaq.kvue") }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven {
            url = uri("https://maven.pkg.github.com/icecream-qaq/kvue")
            credentials {
                username = providers.environmentVariable("GITHUB_ACTOR").orNull
                password = providers.environmentVariable("GITHUB_TOKEN").orNull
            }
            content { includeGroup("com.icecreamqaq.kvue") }
        }
    }
}
```

使用测试包时，插件和 KVUI 都要指定已发布的快照版本，例如 `0.0.3-SNAPSHOT`。完整插件接入配置见 [IDE 与构建集成](ide-and-build.md#gradle-插件做了什么)。若设置了其他仓库管理策略，请将上面的 Maven 仓库合并到实际生效的配置中。

## 本地验证发布任务

无需上传包即可检查远端发布任务是否覆盖全部模块：

```powershell
./gradlew.bat --init-script tools/publish-github.gradle '-Pkvue.exposeGeneratedSources=true' `
    publishAllPublicationsToGitHubPackagesRepository `
    :kvue-gradle-plugin:publishAllPublicationsToGitHubPackagesRepository `
    --dry-run
```

工作区内的实际 Maven 打包验证可以使用：

```powershell
./gradlew.bat --init-script tools/publish-demo.gradle '-Pkvue.exposeGeneratedSources=true' `
    publishAllPublicationsToKvueDemoRepository `
    :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
```

该命令将发布产物写入 `.gradle/kvue-demo-repository`，与演示工程使用同一套本地仓库。

设置 `JAVA_HOME` 为 JDK 21，确保 `node` 在 PATH 中。执行 `node tools/kotlin-compatibility/verify.cjs` 验证全部版本，或执行 `node tools/kotlin-compatibility/verify.cjs 2.3.21 2.5.0` 只验证指定版本。测试工程位于 `build/kotlin-compatibility/<版本>`，只解析本地发布的 KVUE 包。每组先编译并运行 Kotlin/JS 生产产物，再编译包含四处错误的源文件。脚本要求四条预期诊断都包含源码位置，编译器崩溃会使检查失败。
