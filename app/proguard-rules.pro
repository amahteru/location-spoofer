-keep class io.github.libxposed.** { *; }
-keep interface io.github.libxposed.** { *; }
-keep class io.github.amahteru.locationspoofer.xposed.** { *; }
-dontwarn io.github.libxposed.api.**

-keep class com.amap.** { *; }
-keep class com.autonavi.** { *; }
-dontwarn com.amap.ams.gnss.GnssSoftLocator
-dontwarn net.jafama.FastMath

-keep class com.baidu.** { *; }
-keep class mapsdkvi.com.** { *; }
-keep class vi.com.gdi.bgl.android.** { *; }

-keepattributes *Annotation*, InnerClasses

-keep class io.github.amahteru.locationspoofer.utils.ConfigManager { *; }
-keep class io.github.amahteru.locationspoofer.utils.LSPosedManager { *; }
-keep class io.github.amahteru.locationspoofer.data.** { *; }

-keep class * extends android.app.Application { *; }
-keep class * extends android.app.Activity { *; }
-keep class * extends android.app.Service { *; }
-keep class * extends android.content.ContentProvider { *; }
