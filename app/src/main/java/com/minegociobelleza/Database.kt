package com.minegociobelleza

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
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

    @Query("SELECT * FROM sales WHERE isPaid = 1 AND dateKey >= :desde")
    abstract fun pagadasDesde(desde: String): List<LocalSale>

    @Query("SELECT COUNT(*) FROM sales")
    abstract suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(list: List<LocalSale>)

    @Query("DELETE FROM sales")
    abstract suspend fun clear()

    @Query("DELETE FROM sales WHERE id IN (:ids)")
    abstract suspend fun deleteByIds(ids: List<Long>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertAll(list: List<LocalSale>)

    /** Borra y escribe en una sola transacción: si falla, no queda a medias */
    @Transaction
    open suspend fun replaceAll(list: List<LocalSale>) {
        clear()
        insertAll(list)
    }

    /**
     * Aplica solo lo que cambió: borra las ventas quitadas y escribe las nuevas o editadas.
     * Las ventas que no cambiaron no se tocan, así guardar es más rápido.
     */
    @Transaction
    open suspend fun applyChanges(previous: List<LocalSale>, updated: List<LocalSale>) {
        val current = all()
        val merged = mergeSalesChanges(previous, updated, current)
        val finalById = merged.associateBy { it.id }
        val currentById = current.associateBy { it.id }
        val borrar = current.map { it.id }.filter { it !in finalById }
        borrar.chunked(500).forEach { deleteByIds(it) }
        val escribir = merged.filter { finalById[it.id] != currentById[it.id] }
        if (escribir.isNotEmpty()) upsertAll(escribir)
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

/** Versión 8 -> 9: tabla de clientes con límite de fiado */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `clientes` (`id` INTEGER NOT NULL, `nombre` TEXT NOT NULL, `nombreNorm` TEXT NOT NULL, `limiteUsd` TEXT NOT NULL DEFAULT '', `ultimoUso` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_clientes_nombreNorm` ON `clientes` (`nombreNorm`)")
    }
}

/** Versión 7 -> 8: subcategoría de los productos y nota de los pedidos */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `products` ADD COLUMN `subcategory` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `pedidos` ADD COLUMN `note` TEXT NOT NULL DEFAULT ''")
    }
}

@Entity(tableName = "products")
data class Product(
    @PrimaryKey val id: Long,
    val category: String,
    val name: String,
    val priceUsd: String,
    val priceCup: String,
    @ColumnInfo(defaultValue = "") val subcategory: String = ""
)

@Dao
abstract class ProductDao {
    @Query("SELECT * FROM products ORDER BY category, name")
    abstract fun observeAll(): Flow<List<Product>>

    @Query("SELECT * FROM products ORDER BY category, name")
    abstract suspend fun all(): List<Product>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertProduct(p: Product)

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    abstract suspend fun porId(id: Long): Product?

    /** Un producto nuevo recibe un id con parte al azar; uno que ya existe conserva el suyo */
    open suspend fun save(p: Product) {
        val guardar = if (porId(p.id) != null) p else p.copy(id = nuevoIdUnico())
        insertProduct(guardar)
    }

    @Query("DELETE FROM products WHERE id = :id")
    abstract suspend fun delete(id: Long)

    /** Cambia el nombre de una categoría en todos sus productos */
    @Query("UPDATE products SET category = :nuevo WHERE category = :viejo")
    abstract suspend fun renameCategory(viejo: String, nuevo: String)

    /** Cambia el nombre de una subcategoría dentro de su categoría */
    @Query("UPDATE products SET subcategory = :nuevo WHERE category = :categoria AND subcategory = :viejo")
    abstract suspend fun renameSubcategory(categoria: String, viejo: String, nuevo: String)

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

/** Cliente con memoria: nombre, límite de fiado y cuándo se usó por última vez */
@Entity(tableName = "clientes", indices = [Index(value = ["nombreNorm"], unique = true)])
data class Cliente(
    @PrimaryKey val id: Long,
    val nombre: String,
    val nombreNorm: String,
    @ColumnInfo(defaultValue = "") val limiteUsd: String = "",
    val ultimoUso: Long = 0L
)

@Dao
abstract class ClienteDao {
    @Query("SELECT * FROM clientes ORDER BY ultimoUso DESC")
    abstract fun observeAll(): Flow<List<Cliente>>

    @Query("SELECT * FROM clientes ORDER BY ultimoUso DESC")
    abstract suspend fun all(): List<Cliente>

    @Query("SELECT * FROM clientes WHERE nombreNorm = :norm LIMIT 1")
    abstract suspend fun porNombre(norm: String): Cliente?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertCliente(c: Cliente)

    /** Un cliente nuevo recibe un id con parte al azar; uno que ya existe conserva el suyo */
    open suspend fun save(c: Cliente) {
        val guardar = if (all().any { it.id == c.id }) c else c.copy(id = nuevoIdUnico())
        insertCliente(guardar)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(list: List<Cliente>)

    @Query("DELETE FROM clientes")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replaceAll(list: List<Cliente>) {
        clear()
        insertAll(list)
    }
}

@Database(entities = [LocalSale::class, Product::class, Pedido::class, Nota::class, Cliente::class], version = 9, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sales(): SaleDao
    abstract fun products(): ProductDao
    abstract fun pedidos(): PedidoDao
    abstract fun notas(): NotaDao
    abstract fun clientes(): ClienteDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /** Base según el modo: en modo demo es una base en memoria, nunca el archivo real */
        fun get(context: Context): AppDatabase =
            if (Demo.activo) Demo.db(context) else real(context)

        /** Base real del negocio, en el archivo "vendi.db" */
        fun real(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext, AppDatabase::class.java, "vendi.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9).build().also { instance = it }
            }

        /** Base vacía en memoria: se usa en modo demo y se descarta al salir */
        fun enMemoria(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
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
            o.optString("viaOther"), o.optString("vueltoCup"), o.optBoolean("wholesale", false), o.optString("lines")))
    }
    return list
}

/** Ventas del sistema anterior (JSON guardado en preferencias) */
fun legacySales(raw: String): List<LocalSale> = runCatching { salesFromJson(JSONArray(raw)) }.getOrDefault(emptyList())

fun productsToJson(list: List<Product>): JSONArray {
    val arr = JSONArray()
    list.forEach { p ->
        arr.put(JSONObject().put("id", p.id).put("category", p.category).put("name", p.name)
            .put("priceUsd", p.priceUsd).put("priceCup", p.priceCup).put("subcategory", p.subcategory))
    }
    return arr
}

fun productsFromJson(arr: JSONArray): List<Product> {
    val list = mutableListOf<Product>()
    for (i in 0 until arr.length()) runCatching {
        val o = arr.getJSONObject(i)
        list.add(Product(o.getLong("id"), o.optString("category"), o.getString("name"),
            o.optString("priceUsd"), o.optString("priceCup"), o.optString("subcategory")))
    }
    return list
}

fun clientesToJson(list: List<Cliente>): JSONArray {
    val arr = JSONArray()
    list.forEach { c ->
        arr.put(JSONObject().put("id", c.id).put("nombre", c.nombre).put("nombreNorm", c.nombreNorm)
            .put("limiteUsd", c.limiteUsd).put("ultimoUso", c.ultimoUso))
    }
    return arr
}

fun clientesFromJson(arr: JSONArray): List<Cliente> {
    val list = mutableListOf<Cliente>()
    for (i in 0 until arr.length()) runCatching {
        val o = arr.getJSONObject(i)
        val nombre = o.getString("nombre")
        val norm = o.optString("nombreNorm").ifBlank { normCliente(nombre) }
        if (norm.isBlank()) return@runCatching
        list.add(Cliente(o.getLong("id"), nombre, norm, o.optString("limiteUsd"), o.optLong("ultimoUso")))
    }
    return list
}
