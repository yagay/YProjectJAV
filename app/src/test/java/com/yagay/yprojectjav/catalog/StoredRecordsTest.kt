package com.yagay.yprojectjav.catalog

import org.junit.Assert.*
import org.junit.Test

class StoredRecordsTest {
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
