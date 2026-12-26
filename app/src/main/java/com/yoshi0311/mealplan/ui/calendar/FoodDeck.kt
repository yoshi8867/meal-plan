package com.yoshi0311.mealplan.ui.calendar

import kotlin.random.Random

/**
 * 무작위 순서를 미리 한 벌 만들어 두고 하나씩 꺼낸다. 방금 나온 [gap]개와는 겹치지 않는다.
 * 한 벌을 다 쓰면 새로 섞는데, 벌이 바뀌는 자리에서도 겹치지 않게 직전 [gap]개는 새 벌의 앞 [gap]자리에 두지 않는다.
 */
class NoRepeatDeck<T>(private val items: List<T>, gap: Int, private val random: Random = Random) {
    private val gap = gap.coerceIn(0, (items.size - 1).coerceAtLeast(0) / 2) // 앞자리를 채울 것이 모자라지 않게
    private val queue = ArrayDeque<T>()
    private val recent = ArrayDeque<T>()

    fun next(): T {
        if (queue.isEmpty()) queue.addAll(deal())
        val v = queue.removeFirst()
        recent.addLast(v)
        if (recent.size > gap) recent.removeFirst()
        return v
    }

    private fun deal(): List<T> {
        val (late, free) = items.shuffled(random).partition { it in recent }
        return free.take(gap) + (free.drop(gap) + late).shuffled(random)
    }
}

/** 뭐먹 단추의 그림 순서. 앱이 떠 있는 동안 이어진다(화면이 다시 그려져도 처음부터 다시 세지 않는다) */
val foodDeck = NoRepeatDeck(FOOD_ICONS, gap = 5)
