package io.github.amahteru.locationspoofer.utils

object CarrierNames {
    private const val CHINA_MCC = 460

    private val chinaCarriers =
        mapOf(
            0 to "中国移动",
            2 to "中国移动",
            4 to "中国移动",
            7 to "中国移动",
            8 to "中国移动",
            1 to "中国联通",
            6 to "中国联通",
            9 to "中国联通",
            3 to "中国电信",
            5 to "中国电信",
            11 to "中国电信",
            15 to "中国广电",
        )

    fun of(mcc: Int, mnc: Int): String = if (mcc == CHINA_MCC) chinaCarriers[mnc].orEmpty() else ""
}
