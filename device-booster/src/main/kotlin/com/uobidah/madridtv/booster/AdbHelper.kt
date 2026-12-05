package com.uobidah.madridtv.booster

/**
 * أوامر ADB للمسار المتقدم. التنفيذ بيتم من كمبيوتر/جهاز برا (adb shell)، مش من جوه التطبيق:
 * تطبيق عادي ما يقدرش يشغّل `pm disable-user` بنفسه. دي بس بتولّد الأوامر وبتتحقق من أسماء الحزم.
 */
object AdbHelper {
    private val PKG = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    fun isValidPackage(p: String) = PKG.matches(p)

    fun disableCommand(pkg: String): String? =
        if (isValidPackage(pkg)) "adb shell pm disable-user --user 0 $pkg" else null

    fun enableCommand(pkg: String): String? =
        if (isValidPackage(pkg)) "adb shell pm enable --user 0 $pkg" else null

    fun script(pkgs: List<String>, restore: Boolean = false): String =
        pkgs.mapNotNull { if (restore) enableCommand(it) else disableCommand(it) }.joinToString("\n")

    /** خطوة Device Owner (مرة واحدة). مثال admin: com.x/com.madridtv.booster.android.BoosterAdminReceiver */
    fun setDeviceOwnerCommand(adminComponent: String): String = "adb shell dpm set-device-owner $adminComponent"

    /** وصف صادق لحالة ADB على الجهاز. */
    fun adbStatusAr(c: Capabilities): String = when {
        c.adbWifiEnabled -> "الـADB اللاسلكي شغّال: وصّل من الكمبيوتر بنفس الشبكة ونفّذ الأوامر."
        c.adbEnabled -> "ADB شغّال (USB). وصّل الكمبيوتر ونفّذ الأوامر."
        else -> "ADB مقفول. فعّل خيارات المطوّر ثم تصحيح USB (أو التصحيح اللاسلكي) علشان تنفّذ الأوامر."
    }
}
