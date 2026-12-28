package kr.dot.catchpet.ai

/** Worker error code (or "net") + HTTP status -> what the user reads (plan R8, R18). */
/** [back]: the Worker handed the count back (null = it did not say, or a purchase). */
fun aiMessage(code: String?, status: Int, back: Boolean? = null): String = when {
    code == "device" -> "무료 미리보기를 다 썼어요"
    code == "free" -> "무료 펫 그림을 다 썼어요"
    code == "refused" -> if (back == true) "이 사진은 못 그려요. 횟수는 그대로예요 · 다른 녀석으로 해 보세요" else "이 사진은 못 그려요. 다른 녀석으로 해 보세요"
    code == "later" -> "오늘은 여기까지예요. 내일 이어서 만들어요"
    code == "month" -> "이번 달 무료 그림이 다 찼어요. 다음 달 1일에 다시 열려요"
    code == "model" && back == true -> "지금은 그림을 못 그려요. 횟수는 그대로예요"
    code == "integrity" || status == 403 -> "이 기기에서는 그림을 만들 수 없어요. Play 스토어에서 받은 앱인지 확인해 주세요"
    code == "noproof" -> "Play 스토어 확인이 안 됐어요. 잠시 뒤 다시 눌러 주세요"
    code == "all" -> "오늘 그림 요청이 너무 많았어요. 내일 다시 눌러 주세요"
    code == "net" -> "인터넷에 연결되지 않았어요. 와이파이나 데이터를 켜고 다시 눌러 주세요"
    code == "purchase" || status == 402 -> "구매가 확인되지 않았어요. 돈은 나가지 않았어요"
    code == "limit" -> "지금 그리는 사람이 많아요. 몇 분 뒤 다시 눌러 주세요"
    code?.startsWith("bad") == true || status == 400 -> "이 사진은 그릴 수 없어요. 앱을 업데이트하거나 다른 녀석으로 해 보세요"
    else -> "지금은 그림을 못 그려요. 잠시 뒤 다시 눌러 주세요"
}
