# Reguły ProGuard/R8 dla silnika wtyczek QuickJS (:core:plugin-quickjs).
# Zachowujemy klasy JNI z quickjs-kt wywoływane z natywnej biblioteki libquickjs.so.
-keep class com.dokar.quickjs.** { *; }
