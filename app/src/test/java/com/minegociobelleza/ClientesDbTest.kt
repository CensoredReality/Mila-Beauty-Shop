package com.minegociobelleza

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** La agenda de clientes se guarda en Room y viaja en la copia de seguridad */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientesDbTest {

    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun recuerda_al_cliente_una_sola_vez() = runBlocking {
        val db = AppDatabase.enMemoria(app)
        recordarCliente(db, "Ana Pérez")
        recordarCliente(db, "  ana   pérez ")
        assertEquals(1, db.clientes().all().size)
        // Los nombres genéricos no entran en la agenda
        recordarCliente(db, "Cliente")
        recordarCliente(db, "")
        assertEquals(1, db.clientes().all().size)
        db.close()
    }

    @Test
    fun guarda_y_quita_el_limite_de_fiado() = runBlocking {
        val db = AppDatabase.enMemoria(app)
        fijarLimiteFiado(db, "Mila", "25,5")
        assertEquals("25.5", db.clientes().porNombre("mila")?.limiteUsd)
        fijarLimiteFiado(db, "Mila", "")
        assertEquals("", db.clientes().porNombre("mila")?.limiteUsd)
        db.close()
    }

    @Test
    fun la_migracion_8_9_crea_la_tabla_de_clientes() {
        val archivo = File(app.cacheDir, "migracion-8-9.db")
        archivo.delete()
        // Base con la versión anterior a la tabla de clientes
        SQLiteDatabase.openOrCreateDatabase(archivo, null).use { crudo ->
            crudo.execSQL("CREATE TABLE IF NOT EXISTS `sales` (`id` INTEGER PRIMARY KEY)")
            crudo.version = 8
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(archivo.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion == 8) MIGRATION_8_9.migrate(db)
                    }
                })
                .build()
        )
        val db = helper.writableDatabase
        db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'clientes'").use {
            assertEquals("la tabla clientes existe después de migrar", 1, it.count)
        }
        db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_clientes_nombreNorm'").use {
            assertEquals("el índice único del nombre existe", 1, it.count)
        }
        helper.close()
        archivo.delete()
    }

    @Test
    fun la_copia_de_seguridad_lleva_los_clientes() {
        val original = listOf(
            Cliente(1, "Ana", "ana", "15", 1_767_000_000_000L),
            Cliente(2, "Mila", "mila")
        )
        val vuelta = clientesFromJson(JSONArray(clientesToJson(original).toString()))
        assertEquals(original, vuelta)
        // Un nombre vacío no crea un cliente
        assertEquals(0, clientesFromJson(JSONArray().put(org.json.JSONObject().put("id", 3).put("nombre", "  "))).size)
    }
}
