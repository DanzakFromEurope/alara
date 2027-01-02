package com.alara.app.sync

/**
 * Pure sync-isolation rules shared by [CloudSyncManager] and unit tests.
 */
internal object SyncIsolation {

    /**
     * Returns the set of VINs that must be excluded when pushing the user's primary
     * `alara-sync.json` backup:
     * - Every VIN coming from a separate [LinkedSyncSource] (both view-only and full-control)
     * - Any `(Cloud)` / `cloud_*` view-only VIN that did not originate from the primary remote file
     * - Any offline demo-mode VIN (`TMBDEMO*`) so demo cars never leak into real backups
     */
    fun excludedFromPrimaryPush(
        linkedVins: Set<String>,
        cloudOnlyVins: Set<String>,
        primaryRemoteVins: Set<String>,
        demoVins: Set<String> = emptySet(),
    ): Set<String> = linkedVins + (cloudOnlyVins - primaryRemoteVins) + demoVins

    /**
     * Owner-enforced read-only rule for linked share files:
     * a share is read-only whenever the owner marked `shareReadOnly == true` OR no API keys
     * were imported from it.
     */
    fun isShareReadOnly(
        payloadShareReadOnly: Boolean?,
        hasImportedApiKeys: Boolean,
    ): Boolean = payloadShareReadOnly == true || !hasImportedApiKeys
}
