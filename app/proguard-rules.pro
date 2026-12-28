-keep class io.github.libxposed.** { *; }
-keep class io.github.amahteru.locationspoofer.xposed.** { *; }
-dontwarn io.github.libxposed.api.**

-keep class com.amap.** { *; }
-keep class com.autonavi.** { *; }
-dontwarn com.amap.ams.gnss.GnssSoftLocator
-dontwarn net.jafama.FastMath

-keep class com.baidu.** { *; }
-keep class mapsdkvi.com.** { *; }
-keep class vi.com.gdi.bgl.android.** { *; }
