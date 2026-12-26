package com.yoshi0311.mealplan.ui.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class NoRepeatDeckTest {
    @Test fun `방금 나온 다섯 개와 겹치지 않는다`() {
        for (size in listOf(11, 12, 61)) for (seed in 0 until 200) {
            val deck = NoRepeatDeck((0 until size).toList(), gap = 5, random = Random(seed))
            val seq = List(size * 6) { deck.next() }
            for (i in seq.indices) assertTrue("size=$size seed=$seed i=$i", seq[i] !in seq.subList(maxOf(0, i - 5), i))
        }
    }

    @Test fun `한 벌 안에서는 모두 한 번씩 나온다`() {
        val deck = NoRepeatDeck((0 until 61).toList(), gap = 5, random = Random(1))
        repeat(3) { assertEquals(61, List(61) { deck.next() }.toSet().size) }
    }

    @Test fun `그림이 적어도 멈추지 않는다`() {
        for (size in 1..10) {
            val deck = NoRepeatDeck((0 until size).toList(), gap = 5)
            repeat(50) { deck.next() }
        }
    }
}
