package com.machiav3lli.fdroid.data

/**
 * Cube AppHub — configuration for the forked, single-source store.
 *
 * This fork of Neo Store replaces the F-Droid repo-index data source with the
 * Cube AppHub REST backend and gates installs behind a Cubemail account. All the
 * Cube-specific endpoints live here so the rest of the (upstream) code only sees
 * one seeded "repository" whose address is [APPHUB_BASE].
 */
object CubeConfig {
    /** AppHub store API base. Catalog + icons are public; downloads are gated. */
    const val APPHUB_BASE = "https://api.gocube.org/apphub"

    /** Cubemail auth base — issues the HS256 JWT the AppHub backend verifies. */
    const val CUBEMAIL_BASE = "https://cubemail.gocube.org"

    /** The seeded store repository's address (== [APPHUB_BASE]). A repo is
     *  recognised as the Cube AppHub source when its address matches this. */
    val storeAddress: String get() = APPHUB_BASE

    fun isAppHubAddress(address: String?): Boolean =
        address != null && address.trimEnd('/').endsWith("/apphub")

    // Endpoint builders (all relative to APPHUB_BASE) ------------------------
    fun appsUrl() = "$APPHUB_BASE/apps"
    fun appUrl(slug: String) = "$APPHUB_BASE/apps/$slug"
    fun downloadPath(slug: String) = "apps/$slug/download"   // Release.release
    fun iconPath(slug: String) = "/apps/$slug/icon"          // Product.icon (address + icon)
}
