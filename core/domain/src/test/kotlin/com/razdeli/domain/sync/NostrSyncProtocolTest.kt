package com.razdeli.domain.sync

import com.razdeli.domain.crdt.EventPayload
import com.razdeli.domain.crdt.GroupEvent
import com.razdeli.domain.crdt.Hlc
import com.razdeli.domain.sync.Bip340Schnorr.hexToBytes
import com.razdeli.domain.sync.Bip340Schnorr.toHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NostrSyncProtocolTest {

    @Test
    fun `BIP-340 official test vector 0 matches exact pubkey and signature`() {
        val seckey = "0000000000000000000000000000000000000000000000000000000000000003".hexToBytes()
        val expectedPub = "F9308A019258C31049344F85F89D5229B531C845836F99B08601F113BCE036F9".lowercase()
        val auxRand = "0000000000000000000000000000000000000000000000000000000000000000".hexToBytes()
        val msg = "0000000000000000000000000000000000000000000000000000000000000000".hexToBytes()
        val expectedSig = (
            "E907831F80848D1069A5371B402410364BDF1C5F8307B0084C55F1CE2DCA8215" +
                "25F66A4A85EA8B71E482A74F382D2CE5EBEEE8FDB2172F477DF4900D310536C0"
            ).lowercase()

        val pub = Bip340Schnorr.publicKey(seckey)
        assertEquals(expectedPub, pub.toHex())

        val sig = Bip340Schnorr.sign(msg, seckey, auxRand)
        assertEquals(expectedSig, sig.toHex())
        assertTrue(Bip340Schnorr.verify(msg, pub, sig))
    }

    @Test
    fun `BIP-340 official test vector 1 matches exact pubkey and signature`() {
        val seckey = "B7E151628AED2A6ABF7158809CF4F3C762E7160F38B4DA56A784D9045190CFEF".hexToBytes()
        val expectedPub = "DFF1D77F2A671C5F36183726DB2341BE58FEAE1DA2DECED843240F7B502BA659".lowercase()
        val auxRand = "0000000000000000000000000000000000000000000000000000000000000001".hexToBytes()
        val msg = "243F6A8885A308D313198A2E03707344A4093822299F31D0082EFA98EC4E6C89".hexToBytes()
        val expectedSig = (
            "6896BD60EEAE296DB48A229FF71DFE071BDE413E6D43F917DC8DCF8C78DE3341" +
                "8906D11AC976ABCCB20B091292BFF4EA897EFCB639EA871CFA95F6DE339E4B0A"
            ).lowercase()

        val pub = Bip340Schnorr.publicKey(seckey)
        assertEquals(expectedPub, pub.toHex())

        val sig = Bip340Schnorr.sign(msg, seckey, auxRand)
        assertEquals(expectedSig, sig.toHex())
        assertTrue(Bip340Schnorr.verify(msg, pub, sig))
    }

    @Test
    fun `Nostr E2EE sync event round-trip preserves CRDT bundle and rejects tampering`() {
        val groupId = "group-sync-1"
        val groupKey = AesGcmGroupCipher.generateGroupKey()
        val otherKey = AesGcmGroupCipher.generateGroupKey()
        val event = GroupEvent.createUnsigned(
            groupId = groupId,
            authorId = "alice",
            hlc = Hlc(1_750_000_000_000L, 0, "alice"),
            payload = EventPayload.ItemShareSet("r1", "i1", "alice", 2),
        )
        val bundle = SyncBundleCodec.encode(groupId, listOf(event), groupKey)
        val nostrEvent = NostrSyncProtocol.createSignedSyncEvent(groupKey, bundle, createdAtSec = 1_750_000_000L)

        assertTrue(NostrSyncProtocol.verifyEvent(nostrEvent))
        assertEquals(NostrSyncProtocol.SYNC_EVENT_KIND, nostrEvent.kind)
        assertNotEquals(
            NostrSyncProtocol.deriveChannelTag(groupKey),
            NostrSyncProtocol.deriveChannelTag(otherKey),
        )

        val frame = NostrSyncProtocol.buildPublishFrame(nostrEvent)
        assertTrue(frame.startsWith("[\"EVENT\",{"))

        val relayJson = """["EVENT","sub-1",${frame.removePrefix("[\"EVENT\",").removeSuffix("]")}]"""
        val parsed = NostrSyncProtocol.parseRelayMessage(relayJson)
        assertTrue(parsed is NostrSyncProtocol.RelayMessage.Event)
        val received = (parsed as NostrSyncProtocol.RelayMessage.Event).event
        val extracted = NostrSyncProtocol.extractBundleBytes(received)
        assertNotNull(extracted)

        val decoded = SyncBundleCodec.decode(extracted!!, groupKey)
        assertEquals(groupId, decoded.groupId)
        assertEquals(1, decoded.events.size)
        assertEquals(event.eventId, decoded.events.first().eventId)

        // Tampered content must fail signature verification
        val tampered = received.copy(content = received.content + "A")
        assertFalse(NostrSyncProtocol.verifyEvent(tampered))
        assertNull(NostrSyncProtocol.extractBundleBytes(tampered))
    }
}
