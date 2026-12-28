package kr.dot.catchpet.billing

/** What the detail screen's one button does now. */
enum class MakeStep { MAKING, BOUGHT, DRAWING, PREVIEW, FREE, PAY }

/**
 * The making button's step (r61 A2). A preview comes first only while one can be had: with none left, or the day's or
 * the month's free pictures gone ([previewShut] / [freeShut]), the pet can still be made, without a preview. One look
 * drawn is enough to go on. A refused picture or an outage does not skip the preview: the purchase would fail as well.
 * [held] = a payment for this one is open. [asked] = its free pet was asked for and has no answer yet: the server holds
 * the free one for it, so the count may say 0. Counts are -1 until the Worker has answered.
 */
fun makeStep(
    making: Boolean, bought: Boolean, drawing: Boolean, held: Boolean, asked: Boolean, previews: Int,
    previewLeft: Int, previewShut: Boolean, freeLeft: Int, freeShut: Boolean,
): MakeStep = when {
    making -> MakeStep.MAKING
    bought -> MakeStep.BOUGHT
    drawing -> MakeStep.DRAWING
    held -> MakeStep.PAY
    asked -> MakeStep.FREE
    previews == 0 && previewLeft != 0 && !previewShut -> MakeStep.PREVIEW
    freeLeft != 0 && !freeShut -> MakeStep.FREE
    else -> MakeStep.PAY
}
