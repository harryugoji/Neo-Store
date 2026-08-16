package com.machiav3lli.fdroid.data.index

import android.util.Log
import com.machiav3lli.fdroid.data.CubeConfig
import com.machiav3lli.fdroid.data.database.DatabaseX
import com.machiav3lli.fdroid.data.database.entity.CategoryTemp
import com.machiav3lli.fdroid.data.database.entity.IndexProduct
import com.machiav3lli.fdroid.data.database.entity.Release
import com.machiav3lli.fdroid.data.database.entity.Repository
import com.machiav3lli.fdroid.data.database.entity.asProductTemp
import com.machiav3lli.fdroid.data.database.entity.asReleaseTemp
import com.machiav3lli.fdroid.data.entity.Author
import com.machiav3lli.fdroid.data.network.AppHubApi
import com.machiav3lli.fdroid.data.network.AppHubApp
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Cube AppHub sync — the drop-in replacement for the F-Droid index pipeline for
 * the single seeded store "repository". Instead of downloading + verifying a
 * signed jar index, it fetches the AppHub REST catalog, maps each app onto the
 * existing [IndexProduct]/[Release] Room entities, and commits them through the
 * same `finishTemporary` handoff the rest of the app already reads from.
 *
 * The whole UI (Explore/Latest/Installed/Search/detail), the download worker and
 * the installer therefore work unchanged — only the data source differs.
 */
object AppHubSync : KoinComponent {
    private const val TAG = "AppHubSync"
    private val db: DatabaseX by inject()

    suspend fun sync(
        repository: Repository,
        unstable: Boolean,
        callback: (RepositoryUpdater.Stage, Long, Long?) -> Unit,
    ): Boolean {
        callback(RepositoryUpdater.Stage.DOWNLOAD, 0L, null)
        // The product table is keyed by (repositoryId, packageName), but the store
        // can list several apps under one package (e.g. two builds of ng.cube.app).
        // Collapse duplicates to the highest versionCode so the key stays unique.
        val apps = AppHubApi.fetchApps()
            .groupBy { it.effectivePackageName }
            .map { (_, group) -> group.maxByOrNull { it.versionCode } ?: group.first() }
        Log.d(TAG, "fetched ${apps.size} unique-package apps from AppHub")

        val now = System.currentTimeMillis()
        val products = apps.map { app -> app.toIndexProduct(repository.id, now, unstable) }

        callback(RepositoryUpdater.Stage.PROCESS, apps.size.toLong(), apps.size.toLong())

        // Stage into the *_temp tables, then commit atomically (mirrors the
        // F-Droid pipeline's insertProductBatch + finishTemporary).
        db.getProductTempDao().emptyTable()
        db.getCategoryTempDao().emptyTable()
        db.getReleaseTempDao().emptyTable()

        db.getProductTempDao().insert(
            *products.map { it.toV2().asProductTemp() }.toTypedArray()
        )
        db.getCategoryTempDao().insert(
            *products.flatMap { p ->
                p.categories.distinct().map { c ->
                    CategoryTemp(repositoryId = p.repositoryId, packageName = p.packageName, name = c)
                }
            }.toTypedArray()
        )
        db.getReleaseTempDao().insert(
            *products.flatMap { it.releases }.map { it.asReleaseTemp() }.toTypedArray()
        )

        callback(RepositoryUpdater.Stage.COMMIT, 0L, null)
        db.finishTemporary(
            repository.copy(updated = now, timestamp = now, lastModified = now.toString()),
            true,
        )
        return true
    }

    private fun AppHubApp.toIndexProduct(
        repositoryId: Long,
        now: Long,
        unstable: Boolean,
    ): IndexProduct {
        val pkg = effectivePackageName
        val release = Release(
            packageName = pkg,
            repositoryId = repositoryId,
            selected = false,
            version = versionName.ifBlank { "1.0" },
            versionCode = versionCode,
            added = now,
            size = sizeBytes,
            minSdkVersion = 0,
            targetSdkVersion = 0,
            maxSdkVersion = 0,
            source = "",
            release = CubeConfig.downloadPath(slug), // getDownloadUrl resolves this for AppHub
            hash = "",                               // backend gives no hash → checks skipped
            hashType = "",
            signature = "",
            obbMain = "",
            obbMainHash = "",
            obbMainHashType = "",
            obbPatch = "",
            obbPatchHash = "",
            obbPatchHashType = "",
            permissions = emptyList(),
            features = emptyList(),
            platforms = emptyList(),
            incompatibilities = emptyList(),
            isCompatible = true,
            releaseChannels = emptyList(),
        )
        return IndexProduct(
            repositoryId = repositoryId,
            packageName = pkg,
            label = name,
            summary = tagline,
            description = description.ifBlank { tagline },
            added = now,
            updated = now,
            icon = if (hasIcon) CubeConfig.iconPath(slug) else "",
            metadataIcon = "",
            releases = if (available) listOf(release) else emptyList(),
            categories = listOf(category),
            antiFeatures = emptyList(),
            licenses = emptyList(),
            donates = emptyList(),
            screenshots = emptyList(),
            suggestedVersionCode = versionCode,
            author = Author(name = developer),
            source = "",
            web = "",
        ).apply { refreshReleases(emptySet(), unstable) }
    }
}
