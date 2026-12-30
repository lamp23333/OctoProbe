package com.valency.octoprobe.data

import androidx.annotation.StringRes
import com.valency.octoprobe.R

enum class SiteCategory(@StringRes val labelRes: Int) {
    WEB(R.string.cat_web),
    API(R.string.cat_api),
    ASSET(R.string.cat_asset),
    FILE(R.string.cat_file),
    MEDIA(R.string.cat_media),
    PKG(R.string.cat_pkg),
    SERVICE(R.string.cat_service),
}

data class Site(
    val host: String,
    val path: String = "/",
    @StringRes val titleRes: Int,
    val category: SiteCategory,
    @StringRes val noteRes: Int,
)

object GitHubSites {
    val all: List<Site> = listOf(
        Site("github.com", "/", R.string.site_github_title, SiteCategory.WEB, R.string.site_github_note),
        Site("api.github.com", "/", R.string.site_api_title, SiteCategory.API, R.string.site_api_note),
        Site("gist.github.com", "/", R.string.site_gist_title, SiteCategory.WEB, R.string.site_gist_note),
        Site("docs.github.com", "/", R.string.site_docs_title, SiteCategory.WEB, R.string.site_docs_note),
        Site("education.github.com", "/", R.string.site_education_title, SiteCategory.WEB, R.string.site_education_note),
        Site("support.github.com", "/", R.string.site_support_title, SiteCategory.WEB, R.string.site_support_note),
        Site("githubstatus.com", "/", R.string.site_status_title, SiteCategory.SERVICE, R.string.site_status_note),
        Site(
            "octocat.github.io",
            "/",
            R.string.site_pages_title,
            SiteCategory.WEB,
            R.string.site_pages_note,
        ),
        Site("raw.githubusercontent.com", "/", R.string.site_raw_title, SiteCategory.FILE, R.string.site_raw_note),
        Site("camo.githubusercontent.com", "/", R.string.site_camo_title, SiteCategory.MEDIA, R.string.site_camo_note),
        Site("avatars.githubusercontent.com", "/", R.string.site_avatars_title, SiteCategory.MEDIA, R.string.site_avatars_note),
        Site("user-images.githubusercontent.com", "/", R.string.site_userimages_title, SiteCategory.MEDIA, R.string.site_userimages_note),
        Site("private-user-images.githubusercontent.com", "/", R.string.site_privuserimages_title, SiteCategory.MEDIA, R.string.site_privuserimages_note),
        Site("objects.githubusercontent.com", "/", R.string.site_objects_title, SiteCategory.FILE, R.string.site_objects_note),
        Site("release-assets.githubusercontent.com", "/", R.string.site_releaseassets_title, SiteCategory.FILE, R.string.site_releaseassets_note),
        Site("media.githubusercontent.com", "/", R.string.site_lfs_title, SiteCategory.FILE, R.string.site_lfs_note),
        Site("codeload.github.com", "/", R.string.site_codeload_title, SiteCategory.FILE, R.string.site_codeload_note),
        Site("pkg-containers.githubusercontent.com", "/", R.string.site_containers_title, SiteCategory.PKG, R.string.site_containers_note),
        Site("github.githubassets.com", "/", R.string.site_assets_title, SiteCategory.ASSET, R.string.site_assets_note),
        Site("collector.github.com", "/", R.string.site_telemetry_title, SiteCategory.SERVICE, R.string.site_telemetry_note),
        Site("alive.github.com", "/", R.string.site_alive_title, SiteCategory.SERVICE, R.string.site_alive_note),
        Site("uploads.github.com", "/", R.string.site_uploads_title, SiteCategory.SERVICE, R.string.site_uploads_note),
        Site("ghcr.io", "/v2/", R.string.site_ghcr_title, SiteCategory.PKG, R.string.site_ghcr_note),
        Site("npm.pkg.github.com", "/", R.string.site_npmpkg_title, SiteCategory.PKG, R.string.site_npmpkg_note),
        Site("maven.pkg.github.com", "/", R.string.site_mavenpkg_title, SiteCategory.PKG, R.string.site_mavenpkg_note),
        Site("rubygems.pkg.github.com", "/", R.string.site_rubygemspkg_title, SiteCategory.PKG, R.string.site_rubygemspkg_note),
        Site("api.githubcopilot.com", "/", R.string.site_copilotapi_title, SiteCategory.API, R.string.site_copilotapi_note),
        Site("copilot-proxy.githubusercontent.com", "/", R.string.site_copilotproxy_title, SiteCategory.SERVICE, R.string.site_copilotproxy_note),
        Site("img.shields.io", "/", R.string.site_shields_title, SiteCategory.SERVICE, R.string.site_shields_note),
        Site("cdn.jsdelivr.net", "/", R.string.site_jsdelivr_title, SiteCategory.SERVICE, R.string.site_jsdelivr_note),
    )
    val categories: List<SiteCategory> = SiteCategory.entries.toList()
}