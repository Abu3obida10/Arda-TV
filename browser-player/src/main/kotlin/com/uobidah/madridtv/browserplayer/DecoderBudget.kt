package com.uobidah.madridtv.browserplayer

import android.media.MediaCodecList

/**
 * How many streams this box can decode at once, asked of the device instead of assumed.
 *
 * The answer comes from the H.264 decoders the device reports and how many instances each one says it can hold. One is
 * the default: a 1 GB TV that says nothing, or says one, gets one live pane, and the second pane is never promised a
 * picture. Nothing in the player puts a number on screen that this query did not produce.
 */
class DecoderBudget(val maxInstances: Int) {

    /** Live video panes this box can hold. The player never opens more than this. */
    val liveSlots: Int get() = if (maxInstances >= 2) 2 else 1

    val canSplitLive: Boolean get() = liveSlots >= 2

    companion object {
        /** Clamped to the two the player knows how to lay out. */
        fun fromReported(reported: Int): DecoderBudget = DecoderBudget(reported.coerceIn(1, 2))

        /** One live pane until the device says otherwise. */
        fun single(): DecoderBudget = DecoderBudget(1)

        /** Asks the device. A box that cannot answer is treated as one decoder, which is the safe answer. */
        fun query(): DecoderBudget {
            val reported = runCatching {
                var best = 0
                val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
                for (info in list.codecInfos) {
                    if (info.supportedTypes.none { it.equals("video/avc", ignoreCase = true) }) continue
                    if (android.os.Build.VERSION.SDK_INT >= 29 && !info.isHardwareAccelerated) continue
                    val cap = info.getCapabilitiesForType("video/avc")
                    best = maxOf(best, cap.maxSupportedInstances)
                }
                best
            }.getOrDefault(0)
            return fromReported(reported)
        }
    }
}
