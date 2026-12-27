package com.minegociobelleza

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

    @Transaction
    open suspend fun applyChanges(previous: List<LocalSale>, updated: List<LocalSale>) {
        val merged = mergeSalesChanges(previous, updated, all())
        clear()
        insertAll(merged)
    }

    @Transaction
    open suspend fun upsertByTransferUuid(incoming: List<LocalSale>) {
        val current = all()
        val merged = mergeTransferSales(current, incoming)
        clear()
        insertAll(merged)
    }
}

internal fun mergeSalesChanges(
    previous: List<LocalSale>,
    updated: List<LocalSale>,
    current: List<LocalSale>
): List<LocalSale> {
    val previousById = previous.associateBy { it.id }
    val updatedById = updated.associateBy { it.id }
    val merged = current
        .filter { it.id !in previousById || it.id in updatedById }
        .associateByTo(linkedMapOf()) { it.id }

    updated.forEach { sale ->
        if (previousById[sale.id] != sale) merged[sale.id] = sale
    }
    return merged.values.toList()
}

/** Versión 2 -> 3: marca las ventas mayoristas. Las anteriores quedan como regulares */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `sales` ADD COLUMN `wholesale` INTEGER NOT NULL DEFAULT 0")
    }
}

/** Versión 3 -> 4: tabla de pedidos pendientes */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `pedidos` (`id` INTEGER NOT NULL, `client` TEXT NOT NULL, `product` TEXT NOT NULL, `usd` TEXT NOT NULL, `cup` TEXT NOT NULL, `wholesale` INTEGER NOT NULL, `createdKey` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

/** Versión 4 -> 5: tabla de notas */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `notas` (`id` INTEGER NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `updated` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    }
}

/** Versión 5 -> 6: cada venta guarda el detalle de sus productos (para el ticket) */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `sales` ADD COLUMN `lines` TEXT NOT NULL DEFAULT ''")
    }
}

/** Versión 6 -> 7: cada pedido guarda el detalle de sus productos (cantidades base) */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `pedidos` ADD COLUMN `lines` TEXT NOT NULL DEFAULT ''")
    }
}

@Entity(tableName = "products")
data class Product(
    @PrimaryKey val id: Long,
    val category: String,
    val name: String,
    val priceUsd: String,
    val priceCup: String
)

@Dao
abstract class ProductDao {
    @Query("SELECT * FROM products ORDER BY category, name")
    abstract fun observeAll(): Flow<List<Product>>

    @Query("SELECT * FROM products ORDER BY category, name")
    abstract suspend fun all(): List<Product>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun save(p: Product)

    @Query("DELETE FROM products WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(list: List<Product>)

    @Query("DELETE FROM products")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replaceAll(list: List<Product>) {
        clear()
        insertAll(list)
    }
}

/** Versión 1 -> 2: añade la tabla de productos sin tocar las ventas */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `products` (`id` INTEGER NOT NULL, `category` TEXT NOT NULL, `name` TEXT NOT NULL, `priceUsd` TEXT NOT NULL, `priceCup` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

/** Versión 7 -> 8: identificador estable por venta para traspasos entre dispositivos */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `sales` ADD COLUMN `transferUuid` TEXT NOT NULL DEFAULT ''")
        val sales = mutableListOf<Pair<Long, String>>()
        db.query("SELECT `id`, `dateKey`, `client`, `product` FROM `sales`").use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val identity = "${id}|${cursor.getString(1)}|${cursor.getString(2)}|${cursor.getString(3)}"
                sales += id to java.util.UUID.nameUUIDFromBytes(identity.toByteArray(Charsets.UTF_8)).toString()
            }
        }
        sales.forEach { (id, uuid) ->
            db.execSQL(
                "UPDATE `sales` SET `transferUuid` = ? WHERE `id` = ?",
                arrayOf(uuid, id)
            )
        }
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sales_transferUuid` ON `sales` (`transferUuid`)")
    }
}

@Database(entities = [LocalSale::class, Product::class, Pedido::class, Nota::class], version = 8, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sales(): SaleDao
    abstract fun products(): ProductDao
    abstract fun pedidos(): PedidoDao
    abstract fun notas(): NotaDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext, AppDatabase::class.java, "vendi.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8).build().also { instance = it }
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
            put("vueltoCup", s.vueltoCup); put("wholesale", s.wholesale); put("lines", s.lines)
            put("transferUuid", s.transferUuid)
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
            o.optString("viaOther"), o.optString("vueltoCup"), o.optBoolean("wholesale", false), o.optString("lines"),
            o.optString("transferUuid").ifBlank {
                java.util.UUID.nameUUIDFromBytes(
                    "${o.optLong("id")}|${o.optString("dateKey")}|${o.optString("client")}|${o.optString("product")}".toByteArray(Charsets.UTF_8)
                ).toString()
            }))
    }
    return list
}

/** Ventas del sistema anterior (JSON guardado en preferencias) */
fun legacySales(raw: String): List<LocalSale> = runCatching { salesFromJson(JSONArray(raw)) }.getOrDefault(emptyList())

fun productsToJson(list: List<Product>): JSONArray {
    val arr = JSONArray()
    list.forEach { p ->
        arr.put(JSONObject().put("id", p.id).put("category", p.category).put("name", p.name)
            .put("priceUsd", p.priceUsd).put("priceCup", p.priceCup))
    }
    return arr
}

fun productsFromJson(arr: JSONArray): List<Product> {
    val list = mutableListOf<Product>()
    for (i in 0 until arr.length()) runCatching {
        val o = arr.getJSONObject(i)
        list.add(Product(o.getLong("id"), o.optString("category"), o.getString("name"),
            o.optString("priceUsd"), o.optString("priceCup")))
    }
    return list
}
