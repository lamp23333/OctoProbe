<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.png">
    <img src="assets/logo-light.png" width="104" alt="OctoProbe logo">
  </picture>
</p>

<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/wordmark-dark.svg">
    <img src="assets/wordmark-light.svg" width="260" alt="OctoProbe">
  </picture>
</h1>

<p align="center">简体中文 ｜ <a href="README.en.md">English</a></p>

一个用来探测 GitHub 相关站点连通性的小工具：并发访问 30 个域名，按 DNS / TCP / TLS / HTTP 四段分别计时，看解析、握手、响应到底慢在哪一段。
同时，它也是我用来试验 **Material 3 Expressive** 组件与动效的试验场（弹簧按压、形状变形、形变开关、折叠顶栏、径向退场启动动画等）。

> 非 GitHub 官方产品，与 GitHub, Inc. 无任何关联。

## 功能

- **30 个站点、7 个分类**：网页 / API / 静态资源 / 文件 / 图片 / 制品 / 服务
- **分阶段计时**：DNS → TCP → TLS → HTTP 逐段读数，总耗时超过 1500 ms 记为「偏慢」
- **并发探测**：并发数（默认 8，可选 2/4/8/12）、单站超时（默认 6 s，可选 3/6/10）、检测间隔（默认 15 s，可选 5/15/30/60 s 或 5 min）均可调，自动检测可开关
- **总览**：顶部 Hero 卡片给出进度环与「可用 / 偏慢 / 异常 / 不可达」计数，可按状态筛选
- **每个站点**：状态徽章、四段耗时条、历史耗时迷你趋势线（Sparkline），点开可看分阶段数值、解析 IP 与错误信息
- **折叠顶栏**：随滚动收起；Android 12+ 用两级小半径 `BlurEffect` 在内容侧做高斯模糊（滚动内容从顶栏下方穿过时被糊掉），底边一条 0.5 dp 细线；低版本回退为半透明底
- **主题**：主色种子色可选，浅色 / 深色 / 跟随系统，Material You 动态取色开关
- **设置**：自动检测、显示阶段条、震动反馈、检测间隔、并发数、单站超时、主色、主题
- **字体**：正文使用 Google Sans Flex，标题使用 Google Sans Flex Rounded；中文与中文标点回退系统字体

## 构建

环境：JDK 17，Android SDK（compileSdk / targetSdk 37，minSdk 26）。

```bash
./gradlew assembleDebug     # 调试包
./gradlew assembleRelease   # 非 debuggable 包（体积更小，安装时 AOT，冷启动更快）
```

- `release` 没有保留 `debuggable`，也没有开混淆；签名用的是本机 debug keystore，仅供自用安装，**不能**直接用于应用商店。
- `gradle.properties` 里的 `android.enableResourceOptimizations=false` 是必须的：AGP 9.5.1 在非 debuggable 变体上跑资源优化会产出缺少 `AndroidManifest.xml` 的空包（AGP 会对此选项报 deprecation warning，可忽略）。
- debug 包与 release 包资源一致（字体、图形、资源表相同），差别只在 `android:debuggable` 与 `ui-tooling` 调试依赖。

## 许可

- 代码：[Apache License 2.0](LICENSE)
- 字体：Google Sans Flex / Google Sans Flex Rounded，SIL Open Font License 1.1（原样使用，文件未改）
  - `licenses/OFL-GoogleSansFlex.txt`，Copyright 2022 The Google Sans Flex Project Authors
  - 来源：<https://github.com/googlefonts/googlesans-flex>（Google Fonts 官方仓库）
- 依赖：Jetpack Compose、AndroidX、Kotlin、kotlinx.coroutines（Apache-2.0）
- 越界回弹：`ui/BounceOverscroll.kt` 参考 [Mochi Compose](https://github.com/feice11/mochi-compose) 的越界实现（Apache-2.0）重写，其设计源自 [Cresto](https://github.com/Nevodev/Cresto)（Apache-2.0）

## 隐私

本应用只在本地发起网络探测（DNS 解析、TCP/TLS 连接、HTTP 请求），**不收集、不上报任何数据**，无账号、无统计、无广告。
