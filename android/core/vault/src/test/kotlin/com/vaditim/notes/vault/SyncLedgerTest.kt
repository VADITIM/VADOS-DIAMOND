package com.vaditim.notes.vault

import org.junit.Test
import org.junit.Assert.assertEquals

class SyncLedgerTest {
    @Test
    fun missingFileNeverSeenIsPulled() {
        val ledger = SyncLedger()
        assertEquals(SyncLedger.Decision.PULL, ledger.decide("Ideas/one.md", "a1", isPresent = false))
    }

    @Test
    fun presentFileIsKeptAndRemembered() {
        val ledger = SyncLedger()
        assertEquals(SyncLedger.Decision.KEEP, ledger.decide("Ideas/one.md", "a1", isPresent = true))
        val next = SyncLedger.decode(ledger.encode())
        assertEquals(SyncLedger.Decision.LEFT_DELETED, next.decide("Ideas/one.md", "a1", isPresent = false))
    }

    @Test
    fun deletedFileStaysDeletedAcrossSyncs() {
        val first = SyncLedger()
        first.decide("Vault/note.md", "b2", isPresent = false)
        first.pulled("Vault/note.md", "b2")
        val second = SyncLedger.decode(first.encode())
        assertEquals(SyncLedger.Decision.LEFT_DELETED, second.decide("Vault/note.md", "b2", isPresent = false))
        val third = SyncLedger.decode(second.encode())
        assertEquals(SyncLedger.Decision.LEFT_DELETED, third.decide("Vault/note.md", "b2", isPresent = false))
    }

    @Test
    fun deletedFileChangedOnTheRemoteComesBack() {
        val ledger = SyncLedger.decode("b2 Vault/note.md")
        assertEquals(SyncLedger.Decision.PULL, ledger.decide("Vault/note.md", "c3", isPresent = false))
    }

    @Test
    fun pathsGoneFromTheRemoteAreForgotten() {
        val ledger = SyncLedger.decode("a1 Old/gone.md\nb2 Kept/here.md")
        ledger.decide("Kept/here.md", "b2", isPresent = true)
        assertEquals("b2 Kept/here.md", ledger.encode())
    }

    @Test
    fun pathsWithSpacesSurviveTheRoundTrip() {
        val ledger = SyncLedger()
        ledger.decide("My Vault/a note.md", "d4", isPresent = true)
        assertEquals(SyncLedger.Decision.LEFT_DELETED, SyncLedger.decode(ledger.encode()).decide("My Vault/a note.md", "d4", isPresent = false))
    }
}
