package com.yoshi0311.mealplan.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** 위시리스트의 열: ord 에 열 번호와 열 안 순서를 같이 담는다 */
class WishOrdTest {
    /** 이름 -> ord 로 놓고, 끼운 뒤 열마다 위에서 아래로 읽는다 */
    private fun board(m: Map<String, Int>) = m.entries.sortedBy { it.value }.groupBy({ wishCol(it.value) }, { it.key })
    private fun insert(m: Map<String, Int>, item: String, at: Int): Map<String, Int> =
        wishInsert((m - item).keys.toList(), item, at) { m.getValue(it) }.toMap()

    private val start = mapOf("a" to 0, "b" to 1, "c" to 2, "d" to 1000, "e" to 3000)

    @Test fun `예전 카드는 모두 첫 열이다`() {
        assertEquals(mapOf(0 to listOf("a", "b", "c")), board(mapOf("a" to 0, "b" to 1, "c" to 2)))
    }

    @Test fun `같은 열 안에서 위아래로 옮긴다`() {
        assertEquals(listOf("b", "c", "a"), board(insert(start, "a", wishOrd(0, 2)))[0])
        assertEquals(listOf("c", "a", "b"), board(insert(start, "c", wishOrd(0, 0)))[0])
    }

    @Test fun `다른 열로 옮기면 떠난 열은 당겨지고 열 번호는 그대로다`() {
        val r = insert(start, "b", wishOrd(1, 0))
        assertEquals(mapOf(0 to listOf("a", "c"), 1 to listOf("b", "d"), 3 to listOf("e")), board(r))
        assertEquals(mapOf("a" to 0, "c" to 1, "b" to 1000, "d" to 1001, "e" to 3000), r)
    }

    @Test fun `카드가 다 빠진 열은 사라진다`() {
        assertEquals(mapOf(0 to listOf("a", "b", "c", "d"), 3 to listOf("e")), board(insert(start, "d", wishOrd(0, 3))))
    }

    @Test fun `맨 오른쪽에 새 열을 만든다`() {
        val at = wishNewColumnOrd(start.values.toList())
        assertEquals(wishOrd(4, 0), at)
        assertEquals(listOf("a"), board(insert(start, "a", at))[4])
        assertEquals(0, wishNewColumnOrd(emptyList()))
    }

    @Test fun `되돌리면 사라졌던 열이 제자리에 다시 생긴다`() {
        val moved = insert(start, "d", wishOrd(0, 0))
        assertEquals(start, insert(moved, "d", start.getValue("d")))
    }

    @Test fun `새 카드는 첫 열 맨 끝에 들어간다`() {
        assertEquals(3, wishAppendOrd(start.values.toList()))
        assertEquals(0, wishAppendOrd(emptyList()))
        assertEquals(2001, wishAppendOrd(listOf(2000, 5000)))
    }

    @Test fun `열 안 순서가 넘쳐도 열을 벗어나지 않는다`() {
        assertEquals(listOf("d", "a"), board(insert(start, "a", wishOrd(1, 999)))[1])
    }
}
