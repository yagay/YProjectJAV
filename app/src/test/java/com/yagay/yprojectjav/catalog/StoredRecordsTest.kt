package com.yagay.yprojectjav.catalog

import org.junit.Assert.*
import org.junit.Test

class StoredRecordsTest {
    @Test fun storedRecordsRoundTripWithoutChangingExistingFormat() {
        val entry = Entry("https://projectjav.com/sample", "Example", summary = "Summary", facts = listOf("Note"), related = listOf(NavLink("Related", "https://projectjav.com/other")))
        assertEquals(listOf(entry), StoredRecords.entries(StoredRecords.encodeEntries(listOf(entry, entry))))
    }

    @Test fun storageWriterRejectsInvalidRecordsAndBlankSearches() {
        val valid = Entry("https://projectjav.com/sample", "Example")
        val invalid = Entry("https://example.org/", "External")
        assertEquals(listOf(valid), StoredRecords.entries(StoredRecords.encodeEntries(listOf(valid, invalid, valid.copy(title = "")))))
        assertEquals(listOf("one", "two"), StoredRecords.strings(StoredRecords.encodeStrings(listOf("", "one", "two", "one"), 30), 30))
    }

    @Test fun addressPolicyRejectsCredentialsAndNonstandardPorts() {
        assertFalse(ProjectSource.isAllowed("https://user:password@projectjav.com/"))
        assertFalse(ProjectSource.isAllowed("https://projectjav.com:8443/"))
        assertFalse(ProjectSource.isAllowed("https://projectjav.com.example.org/"))
        assertTrue(ProjectSource.isAllowed("https://www.projectjav.com/"))
    }

    @Test fun malformedRecordDoesNotEraseValidRecords() {
        val records = StoredRecords.entries("""[{"url":"https://projectjav.com/sample","title":"Example"},null,{"title":"Missing URL"},{"url":"https://projectjav.com/second","title":"Second","facts":[null,"Note"],"related":[null,{"url":"https://projectjav.com/other","label":"Related"}]}]""")
        assertEquals(listOf("Example", "Second"), records.map { it.title })
        assertEquals(listOf("Note"), records.last().facts)
        assertEquals(listOf("Related"), records.last().related.map { it.label })
    }

    @Test fun malformedSearchHistoryDoesNotEraseValidStrings() {
        assertEquals(listOf("one", "two"), StoredRecords.strings("""["one",null,23,{}, "two","one",""]""", 30))
    }

    @Test fun incompatibleStorageFormatReturnsEmptyRecords() {
        assertTrue(StoredRecords.entries("{}").isEmpty())
        assertTrue(StoredRecords.entries("broken").isEmpty())
    }
}
