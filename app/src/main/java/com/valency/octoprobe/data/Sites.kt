package com.valency.octoprobe.data

enum class SiteCategory(val label: String) {
    WEB("网页"),
    API("API"),
    ASSET("静态资源"),
    FILE("文件"),
    MEDIA("图片"),
    PKG("制品"),
    SERVICE("服务"),
}

data class Site(
    val host: String,
    val path: String = "/",
    val title: String,
    val category: SiteCategory,
    val note: String,
)

object GitHubSites {

    val all: List<Site> = listOf(
        Site("github.com", "/", "GitHub 主站", SiteCategory.WEB, "网页、仓库页、README 渲染入口"),
        Site("api.github.com", "/", "GitHub API", SiteCategory.API, "App 与 CI 使用的 REST 接口"),
        Site("gist.github.com", "/", "Gist", SiteCategory.WEB, "代码片段托管"),
        Site("docs.github.com", "/", "官方文档", SiteCategory.WEB, "文档站"),
        Site("education.github.com", "/", "教育版", SiteCategory.WEB, "Student Pack 申请"),
        Site("support.github.com", "/", "支持中心", SiteCategory.WEB, "工单与帮助"),
        Site("githubstatus.com", "/", "状态页", SiteCategory.SERVICE, "官方故障公告"),
        Site(
            "octocat.github.io",
            "/",
            "GitHub Pages",
            SiteCategory.WEB,
            "用户站点：根域 github.io 只回 301，要看具体子域",
        ),

        Site("raw.githubusercontent.com", "/", "Raw 文件", SiteCategory.FILE, "仓库原始文件；README 内相对图片的最终落点"),
        Site("camo.githubusercontent.com", "/", "Camo 图片代理", SiteCategory.MEDIA, "README 中所有外链图片的实际出口"),
        Site("avatars.githubusercontent.com", "/", "头像服务", SiteCategory.MEDIA, "用户与组织头像"),
        Site("user-images.githubusercontent.com", "/", "用户图片（旧）", SiteCategory.MEDIA, "历史 issue / README 图片"),
        Site("private-user-images.githubusercontent.com", "/", "私有用户图片", SiteCategory.MEDIA, "新版附件的跳转目标"),
        Site("objects.githubusercontent.com", "/", "对象存储", SiteCategory.FILE, "Release 资源、归档文件"),
        Site("release-assets.githubusercontent.com", "/", "Release 资源", SiteCategory.FILE, "发行版附件"),
        Site("media.githubusercontent.com", "/", "LFS 媒体", SiteCategory.FILE, "Git LFS 内容分发"),
        Site("codeload.github.com", "/", "源码打包", SiteCategory.FILE, "zip / tar 归档下载"),
        Site("pkg-containers.githubusercontent.com", "/", "容器层", SiteCategory.PKG, "镜像层数据"),

        Site("github.githubassets.com", "/", "前端静态资源", SiteCategory.ASSET, "CSS / JS / 字体"),
        Site("collector.github.com", "/", "遥测收集", SiteCategory.SERVICE, "页面埋点上报"),
        Site("alive.github.com", "/", "在线保活", SiteCategory.SERVICE, "WebSocket 长连接"),
        Site("uploads.github.com", "/", "上传服务", SiteCategory.SERVICE, "Release / 附件上传"),

        Site("ghcr.io", "/v2/", "容器镜像", SiteCategory.PKG, "GitHub Container Registry"),
        Site("npm.pkg.github.com", "/", "npm 包", SiteCategory.PKG, "GitHub Packages · npm"),
        Site("maven.pkg.github.com", "/", "Maven 包", SiteCategory.PKG, "GitHub Packages · Maven"),
        Site("rubygems.pkg.github.com", "/", "RubyGems 包", SiteCategory.PKG, "GitHub Packages · RubyGems"),

        Site("api.githubcopilot.com", "/", "Copilot API", SiteCategory.API, "Copilot 模型接口"),
        Site("copilot-proxy.githubusercontent.com", "/", "Copilot 代理", SiteCategory.SERVICE, "Copilot 请求转发"),

        Site("img.shields.io", "/", "shields.io", SiteCategory.SERVICE, "README 徽章服务（外链）"),
        Site("cdn.jsdelivr.net", "/", "jsDelivr", SiteCategory.SERVICE, "常用 CDN 图源 / 加速"),
    )

    val categories: List<SiteCategory> = SiteCategory.entries.toList()
}
