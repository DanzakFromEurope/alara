package com.alara.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncIsolationTest {

    @Test
    fun primaryPushExcludesAllLinkedSourceVins() {
        val excluded = SyncIsolation.excludedFromPrimaryPush(
            linkedVins = setOf("VIN_DAD_DRIVE", "VIN_MOM_ONEDRIVE"),
            cloudOnlyVins = setOf("VIN_DAD_DRIVE", "VIN_MOM_ONEDRIVE"),
            primaryRemoteVins = setOf("VIN_OWN_1", "VIN_OWN_2"),
        )
        assertEquals(setOf("VIN_DAD_DRIVE", "VIN_MOM_ONEDRIVE"), excluded)
    }

    @Test
    fun primaryPushPreservesPrimaryFamilyViewerCarsThatOriginatedFromPrimaryRemote() {
        val excluded = SyncIsolation.excludedFromPrimaryPush(
            linkedVins = setOf("VIN_FRIEND_SHARED"),
            cloudOnlyVins = setOf("VIN_PRIMARY_FAMILY", "VIN_FRIEND_SHARED"),
            primaryRemoteVins = setOf("VIN_PRIMARY_FAMILY"),
        )
        assertEquals(setOf("VIN_FRIEND_SHARED"), excluded)
    }

    @Test
    fun primaryPushExcludesFullControlLinkedCarsEvenWithoutCloudOnlyFlag() {
        val excluded = SyncIsolation.excludedFromPrimaryPush(
            linkedVins = setOf("VIN_FULL_CONTROL_SHARED"),
            cloudOnlyVins = emptySet(),
            primaryRemoteVins = setOf("VIN_OWN_1"),
        )
        assertEquals(setOf("VIN_FULL_CONTROL_SHARED"), excluded)
    }

    @Test
    fun ownerEnforcedReadOnlyRule() {
        assertTrue(SyncIsolation.isShareReadOnly(payloadShareReadOnly = true, hasImportedApiKeys = true))
        assertTrue(SyncIsolation.isShareReadOnly(payloadShareReadOnly = false, hasImportedApiKeys = false))
        assertTrue(SyncIsolation.isShareReadOnly(payloadShareReadOnly = null, hasImportedApiKeys = false))
        assertFalse(SyncIsolation.isShareReadOnly(payloadShareReadOnly = false, hasImportedApiKeys = true))
        assertFalse(SyncIsolation.isShareReadOnly(payloadShareReadOnly = null, hasImportedApiKeys = true))
    }
}
