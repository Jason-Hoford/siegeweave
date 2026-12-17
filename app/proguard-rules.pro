# libGDX reaches these from native code or by name.
-keepclassmembers class com.badlogic.gdx.backends.android.AndroidInput* {
    <init>(com.badlogic.gdx.Application, android.content.Context, java.lang.Object, com.badlogic.gdx.backends.android.AndroidApplicationConfiguration);
}
-keepclasseswithmembernames class com.badlogic.gdx.** {
    native <methods>;
}
-dontwarn com.badlogic.gdx.**
