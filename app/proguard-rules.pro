# Sin librerías de serialización ni base de datos externas: no hacen falta reglas extra.
-keep class com.minegociobelleza.LocalSale { *; }
-keep class com.minegociobelleza.Product { *; }
-keep class com.minegociobelleza.Pedido { *; }
-keep class com.minegociobelleza.Nota { *; }
-keep class com.minegociobelleza.Cliente { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
