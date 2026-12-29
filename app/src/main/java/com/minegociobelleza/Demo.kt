package com.minegociobelleza

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Modo demostración: sandbox 100 % local y desechable.
 *
 * Cómo aisla los datos reales:
 *  - Preferencias: con el modo activo, [prefs] devuelve el archivo "vendi_demo_prefs".
 *    Al salir se borra ese archivo. El archivo real "belleza_prefs" no se abre.
 *  - Base de datos: con el modo activo, [db] devuelve una base Room en memoria,
 *    creada al entrar y cerrada al salir. El archivo real "vendi.db" no se toca.
 *  - Efectos del sistema: las alarmas y el widget se saltan en modo demo.
 *
 * [activo] es un estado observable: la interfaz se reconstruye al entrar y al salir,
 * de modo que todas las pantallas leen la fuente correcta sin código extra.
 */
object Demo {

    /** Nombre del archivo de preferencias real. Nunca se lee ni se escribe en modo demo. */
    internal const val PREFS_REALES = "belleza_prefs"

    /** Archivo temporal de preferencias del modo demo. Se borra al salir. */
    internal const val PREFS_DEMO = "vendi_demo_prefs"

    /** Tasa ficticia del modo demo: USD -> CUP */
    internal const val TASA_DEMO = "520"

    /** true = la app trabaja con los datos de prueba */
    var activo by mutableStateOf(false)
        private set

    @Volatile
    private var dbDemo: AppDatabase? = null

    /** Preferencias reales del negocio. Solo se usan fuera del modo demo */
    fun prefsReales(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_REALES, Context.MODE_PRIVATE)

    /** Origen de preferencias según el modo. Es el único punto de cambio */
    fun prefs(context: Context): SharedPreferences =
        if (activo) context.applicationContext.getSharedPreferences(PREFS_DEMO, Context.MODE_PRIVATE)
        else prefsReales(context)

    /** Base de datos según el modo: real en disco o demo en memoria */
    fun db(context: Context): AppDatabase {
        if (!activo) return AppDatabase.real(context)
        dbDemo?.let { return it }
        val nueva = AppDatabase.enMemoria(context)
        dbDemo = nueva
        return nueva
    }

    /** Entra al modo demo: base en memoria nueva y datos ficticios. Nada real se lee */
    suspend fun entrar(context: Context) {
        val app = context.applicationContext
        withContext(Dispatchers.IO) {
            descartarDemo(app)
            val base = AppDatabase.enMemoria(app)
            sembrarBase(base)
            dbDemo = base
            sembrarPrefs(app.getSharedPreferences(PREFS_DEMO, Context.MODE_PRIVATE))
        }
        // El cambio de bandera va en el hilo principal: la interfaz se reconstruye
        activo = true
    }

    /** Limpia restos de una sesión demo anterior (por ejemplo, si Android cerró la app) */
    fun limpiarAlIniciar(context: Context) {
        if (activo) return
        runCatching { context.applicationContext.deleteSharedPreferences(PREFS_DEMO) }
    }

    /** Sale del modo demo: descarta los cambios y vuelve a los datos reales al instante */
    fun salir(context: Context) {
        val app = context.applicationContext
        val base = dbDemo
        dbDemo = null
        activo = false
        runCatching { app.deleteSharedPreferences(PREFS_DEMO) }
        // La base en memoria se cierra un poco después: así ninguna pantalla que
        // todavía se está cerrando intenta leer de una base ya cerrada.
        if (base != null) {
            Handler(Looper.getMainLooper()).postDelayed({ runCatching { base.close() } }, 2000)
        }
    }

    /** Borra todo lo temporal: base en memoria cerrada y archivo de preferencias demo */
    private fun descartarDemo(app: Context) {
        val base = dbDemo
        dbDemo = null
        runCatching { base?.close() }
        runCatching { app.deleteSharedPreferences(PREFS_DEMO) }
    }

    // ---------------------------------------------------------------- datos ficticios

    private const val DIA_MS = 86_400_000L

    private fun claveDia(offset: Int): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - offset * DIA_MS))

    private val CLIENTES_DEMO = listOf(
        "Cliente demo Ana", "Cliente demo Beatriz", "Cliente demo Carla",
        "Cliente demo Diana", "Cliente demo Elena", "Cliente demo Fabiola"
    )

    private val PRODUCTOS_DEMO = listOf(
        Triple("Maquillaje", "Labial crema", 8),
        Triple("Maquillaje", "Base líquida", 14),
        Triple("Maquillaje", "Delineador", 5),
        Triple("Cuidado", "Crema facial", 12),
        Triple("Cuidado", "Sérum vitamina C", 18),
        Triple("Cuidado", "Protector solar", 15),
        Triple("Accesorios", "Set de brochas", 22),
        Triple("Accesorios", "Esponja", 3)
    )

    /** 30 días de ventas, productos, pedidos pendientes y una tarjeta de ejemplo */
    private suspend fun sembrarBase(db: AppDatabase) {
        val productos = PRODUCTOS_DEMO.mapIndexed { i, (categoria, nombre, usd) ->
            Product(
                id = 1_000L + i,
                category = categoria,
                name = nombre,
                priceUsd = usd.toString(),
                priceCup = (usd * TASA_DEMO.toInt()).toString(),
                subcategory = ""
            )
        }
        db.products().insertAll(productos)

        val ventas = mutableListOf<LocalSale>()
        var id = 500_000L
        for (dia in 0 until 30) {
            val cantidad = 1 + (dia % 3)
            for (n in 0 until cantidad) {
                val producto = productos[(dia + n) % productos.size]
                val cliente = CLIENTES_DEMO[(dia + n) % CLIENTES_DEMO.size]
                val usd = producto.priceUsd
                val cup = (usd.toInt() * TASA_DEMO.toInt()).toString()
                val conTarjeta = (dia + n) % 4 == 0
                ventas.add(
                    LocalSale(
                        id = ++id,
                        client = cliente,
                        product = producto.name,
                        amountUsd = usd,
                        dateKey = claveDia(dia),
                        isPaid = true,
                        paidUsd = usd,
                        paidCup = cup,
                        otherCur = "",
                        otherAmt = "",
                        viaUsd = if (conTarjeta) "Tarjeta demo" else "",
                        viaCup = if (conTarjeta) "Tarjeta demo" else "",
                        viaOther = "",
                        vueltoCup = "0",
                        wholesale = false,
                        lines = ""
                    )
                )
            }
        }
        db.sales().insertAll(ventas)

        db.pedidos().insertAll(
            listOf(
                Pedido(
                    id = 900_001L, client = "Cliente demo Ana", product = "Sérum vitamina C",
                    usd = "18", cup = (18 * TASA_DEMO.toInt()).toString(), wholesale = false,
                    createdKey = claveDia(1), lines = "", note = "Pedido de prueba: entrega el viernes"
                ),
                Pedido(
                    id = 900_002L, client = "Cliente demo Carla", product = "Set de brochas",
                    usd = "22", cup = (22 * TASA_DEMO.toInt()).toString(), wholesale = false,
                    createdKey = claveDia(2), lines = "", note = "Pedido de prueba: paga al recibir"
                ),
                Pedido(
                    id = 900_003L, client = "Cliente demo Elena", product = "Base líquida",
                    usd = "14", cup = (14 * TASA_DEMO.toInt()).toString(), wholesale = true,
                    createdKey = claveDia(3), lines = "", note = "Pedido de prueba: al mayor"
                )
            )
        )
    }

    /** Preferencias ficticias: negocio, tasa, historial de tasa y una tarjeta de ejemplo */
    private fun sembrarPrefs(prefs: SharedPreferences) {
        val historial = JSONObject()
        historial.put(claveDia(4), "500")
        historial.put(claveDia(3), "505")
        historial.put(claveDia(2), "510")
        historial.put(claveDia(1), "515")
        historial.put(claveDia(0), TASA_DEMO)

        val tarjeta = JSONArray().put(
            JSONObject()
                .put("id", 700_001L)
                .put("name", "Tarjeta demo")
                .put("bank", "Banco demo")
                .put("currency", "CUP")
                .put("number", "0000000000000000")
                .put("phone", "")
                .put("fav", true)
                .put("qr", "")
                .put("themeId", "vendi_emerald_neutral")
                .put("userOverrodeStyle", false)
                .put("issuer", "")
                .put("qualifier", "")
                .put("confidence", 0.0)
        )

        prefs.edit()
            .clear()
            .putBoolean("demo", true)
            .putBoolean("room_migrated", true)
            .putString("rate", TASA_DEMO)
            .putString("rate_history", historial.toString())
            .putString("cards_json", tarjeta.toString())
            .putString("biz_name", "Belleza Demo")
            .putString("biz_address", "Calle Ejemplo 12, La Habana")
            .putString("biz_phone", "5555 0000")
            .putString("biz_hours", "09:00 - 18:00")
            .putString("biz_delivery_hours", "10:00 - 17:00")
            .putString("biz_weekend_hours", "09:00 - 13:00")
            .putString("biz_extra", "Estos datos son de prueba. No son reales.")
            .putString("biz_location", "")
            .putString("biz_logo", "")
            .putString("biz_map", "")
            .putString("reminders_json", "[]")
            .putInt("rounding", 10)
            .putBoolean("room_migrated", true)
            .apply()
    }
}
