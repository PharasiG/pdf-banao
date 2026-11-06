package io.github.zav.pdfbanao.feature.create.arrange

import io.github.zav.pdfbanao.core.model.PageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PagesTest {
    private val pages = List(5) { PageItem(key = it.toLong(), PageSource("content://photo/$it")) }

    private fun List<PageItem>.keys() = map { it.key }

    @Test
    fun movingForwardShiftsThePagesInBetweenBack() {
        assertEquals(listOf(1L, 2L, 3L, 0L, 4L), pages.moved(fromKey = 0, toKey = 3).keys())
    }

    @Test
    fun movingBackShiftsThePagesInBetweenForward() {
        assertEquals(listOf(0L, 4L, 1L, 2L, 3L), pages.moved(fromKey = 4, toKey = 1).keys())
    }

    @Test
    fun movingToTheNextPageSwapsThem() {
        assertEquals(listOf(0L, 2L, 1L, 3L, 4L), pages.moved(fromKey = 1, toKey = 2).keys())
    }

    @Test
    fun movingOntoItselfOrAnUnknownPageChangesNothing() {
        assertEquals(pages, pages.moved(fromKey = 2, toKey = 2))
        assertEquals(pages, pages.moved(fromKey = 2, toKey = 99))
        assertEquals(pages, pages.moved(fromKey = 99, toKey = 2))
    }

    @Test
    fun deletingKeepsThePageAndWhereItWas() {
        val (rest, deleted) = pages.withoutPage(key = 2)!!

        assertEquals(listOf(0L, 1L, 3L, 4L), rest.keys())
        assertEquals(pages[2], deleted.item)
        assertEquals(2, deleted.index)
        assertEquals(3, deleted.number)
    }

    @Test
    fun deletingAnUnknownPageGivesNothing() {
        assertNull(pages.withoutPage(key = 99))
    }

    @Test
    fun undoPutsThePageBackWhereItWas() {
        val (rest, deleted) = pages.withoutPage(key = 2)!!

        assertEquals(pages, rest.withPageBack(deleted))
    }

    @Test
    fun undoAfterTheListGotShorterPutsThePageAtTheEnd() {
        val deleted = DeletedPage(PageItem(9, PageSource("content://photo/9")), index = 4)
        val short = pages.take(2)

        assertEquals(listOf(0L, 1L, 9L), short.withPageBack(deleted).keys())
    }
}
