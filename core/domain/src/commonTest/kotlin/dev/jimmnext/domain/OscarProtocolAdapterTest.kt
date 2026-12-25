package dev.jimmnext.domain

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OscarProtocolAdapterTest {
    @Test
    fun capabilitiesMergeEnablesJopOverlayWithoutLosingOscarFeatures() {
        val merged = ProtocolCapabilities.OSCAR_BASE.mergeWith(ProtocolCapabilities.JOP_V1_OVERLAY)
        assertTrue(merged.supportsXStatus)
        assertTrue(merged.supportsPacketLab)
        assertTrue(merged.supportsEdit)
        assertTrue(merged.supportsNativeE2E)
        assertTrue(merged.supportsOfflineMedia)
        assertEquals(4000, merged.maxPlaintextBytes)
    }

    @Test
    fun baseOscarCapabilitiesDisableUnsupportedCloudFeatures() {
        val base = ProtocolCapabilities.OSCAR_BASE
        assertFalse(base.supportsEdit)
        assertFalse(base.supportsNativeE2E)
        assertTrue(base.supportsClientFingerprint)
    }

    @Test
    fun identifiesClassicOscarClientsFromCapabilityHex() {
        assertEquals("QIP 2005", OscarClientFingerprint.identify(listOf("563fc8090b6f41bd9f79422609dfa2f3")))
        assertEquals("Jimm", OscarClientFingerprint.identify(listOf("4a696d6d20302e352e31000000000000")))
        assertEquals("ICQ / UTF-8", OscarClientFingerprint.identify(listOf("0946134e4c7f11d18222444553540000")))
    }

    @Test
    fun passThroughPipelinePreservesMessageEnvelopeVerbatim() = runTest {
        val env = DomainMessageEnvelope(
            accountId = AccountId("acc-900900"),
            peerId = PeerId(ProtocolId.OSCAR, "31337"),
            clientMessageId = ClientMessageId("0102030405060708"),
            body = "Привет из JimmNext!",
        )
        assertEquals(env, PassThroughMessageTransformPipeline.transformOutgoing(env))
        assertEquals(env, PassThroughMessageTransformPipeline.transformIncoming(env))
    }
}
