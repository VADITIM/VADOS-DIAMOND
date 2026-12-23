package com.vaditim.notes.vault

import org.junit.Test
import org.junit.Assert.assertEquals

class SyncLedgerTest {
    @Test
    fun missingFileNeverSeenIsPulled() {
        val ledger = SyncLedger()
        assertEquals(SyncLedger.Decision.PULL, ledger.decide("Ideas/one.md", "a1", local = null))
    }

    @Test
    fun presentFileIsKeptAndRemembered() {
        val ledger = SyncLedger()
        assertEquals(SyncLedger.Decision.KEEP, ledger.decide("Ideas/one.md", "a1", local = "a1"))
        val next = SyncLedger.decode(ledger.encode())
        assertEquals(SyncLedger.Decision.LEFT_DELETED, next.decide("Ideas/one.md", "a1", local = null))
    }

    @Test
    fun deletedFileStaysDeletedAcrossSyncs() {
        val first = SyncLedger()
        first.decide("Vault/note.md", "b2", local = null)
        first.pulled("Vault/note.md", "b2")
        val second = SyncLedger.decode(first.encode())
        assertEquals(SyncLedger.Decision.LEFT_DELETED, second.decide("Vault/note.md", "b2", local = null))
        val third = SyncLedger.decode(second.encode())
        assertEquals(SyncLedger.Decision.LEFT_DELETED, third.decide("Vault/note.md", "b2", local = null))
    }

    @Test
    fun deletedFileChangedOnTheRemoteComesBack() {
        val ledger = SyncLedger.decode("b2 Vault/note.md")
        assertEquals(SyncLedger.Decision.PULL, ledger.decide("Vault/note.md", "c3", local = null))
    }

    @Test
    fun pathsGoneFromTheRemoteAreForgotten() {
        val ledger = SyncLedger.decode("a1 Old/gone.md\nb2 Kept/here.md")
        ledger.decide("Kept/here.md", "b2", local = "b2")
        assertEquals("b2 Kept/here.md", ledger.encode())
    }

    @Test
    fun pathsWithSpacesSurviveTheRoundTrip() {
        val ledger = SyncLedger()
        ledger.decide("My Vault/a note.md", "d4", local = "d4")
        assertEquals(SyncLedger.Decision.LEFT_DELETED, SyncLedger.decode(ledger.encode()).decide("My Vault/a note.md", "d4", local = null))
    }

    @Test
    fun untouchedFileChangedOnTheRemoteIsUpdated() {
        val ledger = SyncLedger.decode("b2 Vault/note.md")
        assertEquals(SyncLedger.Decision.UPDATE, ledger.decide("Vault/note.md", "c3", local = "b2"))
    }

    @Test
    fun locallyEditedFileIsNeverUpdated() {
        val first = SyncLedger.decode("b2 Vault/note.md")
        assertEquals(SyncLedger.Decision.DIFFERS, first.decide("Vault/note.md", "c3", local = "mine"))
        val second = SyncLedger.decode(first.encode())
        assertEquals(SyncLedger.Decision.DIFFERS, second.decide("Vault/note.md", "d4", local = "mine"))
    }

    @Test
    fun interruptedUpdateIsTriedAgain() {
        val first = SyncLedger.decode("b2 Vault/note.md")
        first.decide("Vault/note.md", "c3", local = "b2")
        assertEquals(SyncLedger.Decision.UPDATE, SyncLedger.decode(first.encode()).decide("Vault/note.md", "c3", local = "b2"))
    }

    @Test
    fun blobShaMatchesGit() {
        assertEquals("ce013625030ba8dba906f756967f9e9ca394464a", SyncLedger.blobSha("hello\n".toByteArray()))
    }

    @Test
    fun summaryNamesOnlyWhatChanged() {
        val changes = SyncChanges()
        assertEquals(null, changes.summary())
        changes.added += ".vados/assets/abc"
        assertEquals(null, changes.summary())
        changes.updated += "Physics/Lecture 2.md"
        assertEquals("Lecture 2 updated", changes.summary())
        changes.added += "Physics/Lecture 3.md"
        assertEquals("1 new · 1 updated", changes.summary())
    }
}
