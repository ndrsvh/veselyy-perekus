package com.razdeli.domain.sync

import com.razdeli.domain.crdt.EventPayload
import com.razdeli.domain.crdt.GroupEvent
import com.razdeli.domain.crdt.HlcClock
import com.razdeli.domain.crdt.ReceiptItemData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import javax.crypto.AEADBadTagException

class SyncBundleTest {

    @Test
    fun `ecdsa p256 signs and verifies event bytes`() {
        val (priv, pub) = EcdsaP256Signer.generateKeyPair()
        val (_, otherPub) = EcdsaP256Signer.generateKeyPair()

        val payload = "razdeli-event-canonical".toByteArray()
        val sig = EcdsaP256Signer.sign(payload, priv)

        assertTrue(EcdsaP256Signer.verify(payload, sig, pub))
        assertFalse(EcdsaP256Signer.verify(payload, sig, otherPub))
        assertFalse(EcdsaP256Signer.verify("tampered".toByteArray(), sig, pub))
    }

    @Test
    fun `15-item signed receipt compresses compactly and round-trips with encryption`() {
        val groupId = "grp-friday-01"
        val groupKey = AesGcmGroupCipher.generateGroupKey()
        val (priv, pub) = EcdsaP256Signer.generateKeyPair()
        val clock = HlcClock("andrey")

        val items = (1..15).map { idx ->
            ReceiptItemData("i$idx", "Блюдо номер $idx", 1000, 35_000L + idx * 5_000L)
        }
        val unsigned = GroupEvent.createUnsigned(
            groupId = groupId,
            authorId = "andrey",
            hlc = clock.tick(1_700_000_000_000L),
            payload = EventPayload.ReceiptUpserted(
                receiptId = "r1",
                paidByMemberId = "andrey",
                merchantName = "Пицца и Бар",
                purchasedAtMs = 1_700_000_000_000L,
                items = items,
            ),
        )
        val signed = unsigned.copy(
            signature = EcdsaP256Signer.sign(unsigned.toUnsigned().canonicalBytes(), priv)
        )

        val bundleBytes = SyncBundleCodec.encode(groupId, listOf(signed), groupKey)
        assertEquals(groupId, SyncBundleCodec.peekGroupId(bundleBytes))
        assertTrue("Compressed bundle should be under 1 KB, was ${bundleBytes.size}B", bundleBytes.size < 1024)

        val decoded = SyncBundleCodec.decode(bundleBytes, groupKey)
        assertEquals(groupId, decoded.groupId)
        assertEquals(1, decoded.events.size)
        assertEquals(signed, decoded.events.first())
        assertTrue(decoded.events.first().hasValidEventId())
        assertTrue(
            EcdsaP256Signer.verify(
                decoded.events.first().toUnsigned().canonicalBytes(),
                decoded.events.first().signature,
                pub,
            )
        )

        val wrongKey = AesGcmGroupCipher.generateGroupKey()
        try {
            SyncBundleCodec.decode(bundleBytes, wrongKey)
            fail("Expected AEADBadTagException for wrong group key")
        } catch (_: AEADBadTagException) {
            // expected
        }
    }

    @Test
    fun `diffMissingEvents filters out already known 8-byte prefixes`() {
        val clock = HlcClock("andrey")
        val e1 = GroupEvent.createUnsigned("g1", "a", clock.tick(1), EventPayload.GroupCreated("G"))
        val e2 = GroupEvent.createUnsigned("g1", "a", clock.tick(2), EventPayload.ItemShareSet("r1", "i1", "a", 1))
        val e3 = GroupEvent.createUnsigned("g1", "a", clock.tick(3), EventPayload.ItemShareSet("r1", "i2", "a", 1))

        val remotePrefixes = setOf(e1.eventId.take(16), e3.eventId.take(16))
        val missing = SyncBundleCodec.diffMissingEvents(listOf(e1, e2, e3), remotePrefixes)
        assertEquals(listOf(e2), missing)
    }
}
