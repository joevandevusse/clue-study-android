package org.cluestudy

import org.cluestudy.data.MetaEntity
import org.cluestudy.model.ALL_TOPICS
import org.cluestudy.model.PLACEHOLDER_TOPIC
import org.cluestudy.model.PackInfo
import org.cluestudy.model.topicOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OptionsTest {

    @Test
    fun allTopicsComesFirstThenTopicsAToZ() {
        val options = topicOptions(listOf("Science", "Art", "History"))
        assertEquals(listOf("All Topics", "Art", "History", "Science"), options.map { it.label })
        assertEquals(ALL_TOPICS, options.first())
    }

    @Test
    fun temporaryPackPlaceholderIsHidden() {
        val options = topicOptions(listOf(PLACEHOLDER_TOPIC))
        assertEquals(listOf(ALL_TOPICS), options)
    }

    @Test
    fun packInfoReadsTemporaryPack() {
        val pack = PackInfo.from(
            listOf(
                MetaEntity("temporary", "true"),
                MetaEntity("row_count", "4615"),
                MetaEntity("from_date", "2013-09-09"),
            )
        )
        assertTrue(pack.temporary)
        assertEquals(4615, pack.rowCount)
        assertEquals("2013-09-09", pack.fromDate)
    }

    @Test
    fun packInfoDefaultsWhenMetaIsMissing() {
        val pack = PackInfo.from(emptyList())
        assertFalse(pack.temporary)
        assertEquals(0, pack.rowCount)
    }
}
