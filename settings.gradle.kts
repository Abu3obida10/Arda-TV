pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "madridtv"
include(":app")
include(":core-contracts")
include(":data-feed")
include(":screen-home")
include(":design-kit")
include(":data-prayer-weather")
include(":screen-prayer")
include(":match-notifications")
include(":adhkar-reminder")
include(":adhkar-ui")
include(":screen-settings")
include(":screen-scorers")
include(":island")
include(":device-booster")
include(":browser-player")
include(":screen-details")
include(":iptv-subscription")
include(":screen-allmatches")
include(":screen-hisn")
include(":screen-radio")
include(":match-notifications-ui")
include(":tv-input")
include(":screen-quran")
