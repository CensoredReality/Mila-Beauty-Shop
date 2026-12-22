package com.minegociobelleza

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

@Dao
abstract class SaleDao {
    @Query("SELECT * FROM sales ORDER BY id DESC")
    abstract fun observeAll(): Flow<List<LocalSale>>

    @Query("SELECT * FROM sales ORDER BY id DESC")
    abstract suspend fun all(): List<LocalSale>

    @Query("SELECT COUNT(*) FROM sales")
    abstract suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(list: List<LocalSale>)

    @Query("DELETE FROM sales")
    abstract suspend fun clear()

    /** Borra y escribe en una sola transacción: si falla, no queda a medias */
    @Transaction
    open suspend fun replaceAll(list: List<LocalSale>) {
        clear()
        insertAll(list)
    }
}

@Database(entities = [LocalSale::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sales(): SaleDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext, AppDatabase::class.java, "vendi.db"
                ).build().also { instance = it }
            }
    }
}

/** Convierte una lista de ventas a JSON (usado por la copia de seguridad) */
fun salesToJson(sales: List<LocalSale>): JSONArray {
    val arr = JSONArray()
    sales.forEach { s ->
        arr.put(JSONObject().apply {
            put("id", s.id); put("client", s.client); put("product", s.product)
            put("amountUsd", s.amountUsd); put("dateKey", s.dateKey); put("isPaid", s.isPaid)
            put("paidUsd", s.paidUsd); put("paidCup", s.paidCup)
            put("otherCur", s.otherCur); put("otherAmt", s.otherAmt)
            put("viaUsd", s.viaUsd); put("viaCup", s.viaCup); put("viaOther", s.viaOther)
            put("vueltoCup", s.vueltoCup)
        })
    }
    return arr
}

/** Lee ventas desde JSON; un registro dañado no arrastra a los demás */
fun salesFromJson(arr: JSONArray): List<LocalSale> {
    val list = mutableListOf<LocalSale>()
    for (i in 0 until arr.length()) runCatching {
        val o = arr.getJSONObject(i)
        list.add(LocalSale(
            o.getLong("id"), o.getString("client"), o.getString("product"), o.getString("amountUsd"),
            o.getString("dateKey"), o.optBoolean("isPaid", true), o.optString("paidUsd"), o.optString("paidCup"),
            o.optString("otherCur"), o.optString("otherAmt"), o.optString("viaUsd"), o.optString("viaCup"),
            o.optString("viaOther"), o.optString("vueltoCup")))
    }
    return list
}

/** Ventas del sistema anterior (JSON guardado en preferencias) */
fun legacySales(raw: String): List<LocalSale> = runCatching { salesFromJson(JSONArray(raw)) }.getOrDefault(emptyList())
