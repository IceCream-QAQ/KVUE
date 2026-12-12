# KVUE 0.0.1 上架资料

首次发布在 [JetBrains Marketplace](https://plugins.jetbrains.com/) 的个人账号菜单中选择 **Upload plugin**。请核对发布者资料、开发者协议及交易者身份声明，再提交审核。后续版本可以用 Marketplace 专用 Token 自动上传，各版本都需要通过审核。[首次上传流程](https://plugins.jetbrains.com/docs/marketplace/uploading-a-new-plugin.html)和[审核要求](https://plugins.jetbrains.com/docs/marketplace/jetbrains-marketplace-approval-guidelines.html)。

## 提交内容

| 字段 | 值 |
| --- | --- |
| 插件名 | KVUE |
| 插件 ID | `com.IceCreamQAQ.KVUE.idea` |
| 上传文件 | `kvue-idea/build/distributions/kvue-idea-0.0.1.zip` |
| 发布者 | IceCream · www@withdata.net |
| 兼容范围 | IntelliJ IDEA 2026.1 至 2026.3 · Kotlin K2 |
| 许可证 | [Apache License 2.0](https://github.com/IceCream-QAQ/KVUE/blob/master/LICENSE) |
| 源码 | [IceCream-QAQ/KVUE](https://github.com/IceCream-QAQ/KVUE) |
| 帮助 | [创建和运行项目](https://github.com/IceCream-QAQ/KVUE/blob/master/docs/new-project.md) |
| 支持 | [GitHub Issues](https://github.com/IceCream-QAQ/KVUE/issues) |
| 建议分类 | 按平台可选项选择 Kotlin、Web Development 或 Code Tools |
| 发布通道 | 公开稳定版使用默认通道 |

英文介绍和更新说明来自 [plugin.xml](../kvue-idea/src/main/resources/META-INF/plugin.xml)，[图标](../kvue-idea/src/main/resources/META-INF/pluginIcon.svg)和许可证随主 JAR 分发。提交前核实图标的使用授权。可附上项目向导、组件属性补全和绑定诊断的实际 IDE 截图，隐藏本机路径和账号信息。

## 给审核人员的操作说明

> Use IntelliJ IDEA 2026.1–2026.3 with Kotlin K2, the bundled Gradle plugin, and JDK 21 or later. In **New Project → KVUE**, choose the KVUI starter, version 0.0.1 and Maven Central. Wait for Gradle sync. The wizard and starter use Chinese labels.
>
> Open `Main.kt` and navigate from `AppVue` to the `App` declaration in `App.kt`. In `App.kt`, replace `vModel = name` with `vModel = "constant"` to check the binding diagnostic. Undo the edit. Run **KVUE 开发服务器** and visit `http://127.0.0.1:5173`. Edit the name to update the greeting, then click the counter and reset buttons.
>
> To test JavaScript component imports, create an Element Plus project. Install Node.js on the IDE's PATH, run the generated Gradle build to install npm dependencies, then choose **Tools → KVUE → Refresh Component Declarations**. Navigate from `ElInput` to the library declaration.

## 构建与核对

使用 JDK 25 运行 Gradle，同时安装 JDK 21。在仓库根目录执行以下命令。

```bash
./gradlew -p kvue-idea --max-workers=2 test buildPlugin verifyIdeaCompatibility
```

1. 核对四个 IDEA 环境的测试结果与 `kvue-idea/build/reports/pluginVerifier/` 下的报告。
2. 从 [Actions](https://github.com/IceCream-QAQ/KVUE/actions/workflows/ci.yml) 选择最终 `v0.0.1` 对应的成功构建。若使用构建附件，只解开最外层的 GitHub ZIP，保留里面的 `kvue-idea-0.0.1.zip` 完整。
3. 在干净的 IDE 实例中使用 **Install Plugin from Disk** 安装同一份 ZIP。确认生成的应用使用 `id("com.icecreamqaq.kvue")` 和 `com.icecreamqaq.kvue:kvui:0.0.1`，并按照上面的说明试用。公开前确认 Maven Central 已能解析该版本。
4. 上传已经验证的插件 ZIP。现有 Maven 签名和发布流程不向 JetBrains 提交文件。首次上架后如需自动上传，请参考 [JetBrains 的 Gradle 发布说明](https://plugins.jetbrains.com/docs/intellij/publishing-plugin.html)。
