package kr.dot.catchpet.game

/**
 * The catch card's line made on the phone (r60 mockup 1): from how it was caught, never from the picture. It is there
 * from the first moment, and stays when no line comes from the server (a person, no network, the month's lines used up).
 */
object Quip {
    /** [misses]: drops that came up empty since the last catch; [hour] 0-23. */
    fun line(kind: String, misses: Int, hour: Int, rnd: kotlin.random.Random = kotlin.random.Random.Default): String {
        val how = when (misses) {
            0 -> listOf("한 번에 뽑힘. 체념이 빠름", "한 번에 뽑힘. 기다린 눈치")
            1 -> listOf("한 번 놓치고 두 번째에 뽑힘")
            2 -> listOf("두 번 놓치고 세 번째에 뽑힘")
            3 -> listOf("세 번 놓치고 네 번째에 뽑힘")
            else -> listOf("${misses}번 놓치고 겨우 뽑힘. 끈기의 승리")
        }
        val when_ = when (hour) {
            in 5..8 -> listOf("아침부터 뽑힘. 아직 덜 깸")
            in 12..13 -> listOf("점심시간에 뽑힘. 밥은 먹었는지")
            in 22..23 -> listOf("밤 ${hour - 12}시에 뽑힘. 안 자고 뭐 했대")
            in 0..4 -> listOf("새벽에 뽑힘. 둘 다 안 자고 있었음")
            else -> emptyList()
        }
        val who = when {
            kind == "critter" -> listOf("마당에서 굴러다니다 뽑힘", "구경 나왔다가 뽑힘")
            "person" in kind.split('+') -> listOf("허락받고 뽑힘. 흔쾌했음", "집게에 뽑힌 사람. 흔치 않음")
            '+' in kind -> listOf("같이 있다가 같이 뽑힘. 의리 있음")
            else -> listOf("가만히 있다가 뽑힘. 순한 편")
        }
        // a hard-won catch always says so; else any of what is true
        return (if (misses >= 3) how else how + when_ + who).random(rnd)
    }
}
