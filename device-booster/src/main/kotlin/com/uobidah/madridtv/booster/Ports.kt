package com.uobidah.madridtv.booster

/** كل اللي المعزّز محتاجه من أندرويد. التطبيق بيطبّق الواجهات دي، والمنطق هنا بيتختبر على JVM. */
interface AppSource { fun installedApps(): List<AppInfo> }

interface ProcessProbe {
    /** الحزم الشغالة، أو null لو أندرويد مش مدّينا نشوفها (الحالة العادية بدون root/ADB). */
    fun runningPackages(): Set<String>?
}

interface MemoryProbe {
    /** null لو القراءة فشلت: مفيش رقم يتخمّن. */
    fun snapshot(): MemSnapshot?
}

sealed interface KillCall {
    object Sent : KillCall
    data class Denied(val detail: String?) : KillCall
    data class Failed(val detail: String) : KillCall
}

interface Killer { fun kill(pkg: String): KillCall }

interface PlayState {
    fun foregroundPackage(): String?
    fun mediaActive(): Boolean
    fun usageAccess(): Boolean
}
