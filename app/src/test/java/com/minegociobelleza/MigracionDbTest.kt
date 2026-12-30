package com.minegociobelleza

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Prueba la cadena completa de migraciones: una base de la versión 1 con una venta
 * debe abrirse en la versión 9 sin perder datos y con todas las tablas listas.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigracionDbTest {

    private val app: Context get() = RuntimeEnvironment.getApplication()

    private val todasLasMigraciones = arrayOf(
        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
        MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9
    )

    @Test
    fun de_la_version_1_a_la_9_conserva_la_venta(): Unit = runBlocking {
        val archivo = File(app.cacheDir, "migracion-1-9.db")
        archivo.delete()
        SQLiteDatabase.openOrCreateDatabase(archivo, null).use { crudo ->
            crudo.execSQL(
                "CREATE TABLE IF NOT EXISTS `sales` (" +
                    "`id` INTEGER NOT NULL, `client` TEXT NOT NULL, `product` TEXT NOT NULL, " +
                    "`amountUsd` TEXT NOT NULL, `dateKey` TEXT NOT NULL, `isPaid` INTEGER NOT NULL, " +
                    "`paidUsd` TEXT NOT NULL, `paidCup` TEXT NOT NULL, `otherCur` TEXT NOT NULL, " +
                    "`otherAmt` TEXT NOT NULL, `viaUsd` TEXT NOT NULL, `viaCup` TEXT NOT NULL, " +
                    "`viaOther` TEXT NOT NULL, `vueltoCup` TEXT NOT NULL, PRIMARY KEY(`id`))"
            )
            crudo.execSQL(
                "INSERT INTO sales VALUES (1000, 'Ana', 'Crema', '10', '2026-12-29', 1, '10', '', '', '', '', '', '', '')"
            )
            crudo.version = 1
        }

        val db = Room.databaseBuilder(app, AppDatabase::class.java, archivo.absolutePath)
            .addMigrations(*todasLasMigraciones)
            .allowMainThreadQueries()
            .build()

        val ventas = db.sales().all()
        assertEquals(1, ventas.size)
        assertEquals("Ana", ventas[0].client)
        assertEquals("Crema", ventas[0].product)
        assertEquals("10", ventas[0].amountUsd)
        assertEquals("2026-12-29", ventas[0].dateKey)
        // Las columnas agregadas después tienen su valor por defecto
        assertEquals(false, ventas[0].wholesale)
        assertEquals("", ventas[0].lines)

        // Las tablas creadas por las migraciones aceptan datos
        db.products().save(Product(1, "Uñas", "Esmalte", "5", "2000"))
        assertEquals(1, db.products().all().size)
        db.pedidos().save(Pedido(2, "Luis", "Labial", "8", "", false, "2026-12-29", "", ""))
        assertEquals(1, db.pedidos().all().size)
        db.notas().save(Nota(3, "Nota", "Texto", false, 1L))
        assertEquals(1, db.notas().all().size)
        db.clientes().save(Cliente(4, "Ana", "ana", "20", 1L))
        assertEquals("20", db.clientes().porNombre("ana")?.limiteUsd)
        db.close()
        archivo.delete()
    }

    @Test
    fun cada_version_tiene_su_migracion_hasta_la_actual() {
        // Si se agrega una versión nueva a la base, esta prueba recuerda agregar su migración
        val versiones = todasLasMigraciones.map { it.endVersion }.toSet()
        val ultima = AppDatabase.get(app).openHelper.readableDatabase.version
        assertTrue("Falta una migración hasta la versión $ultima", (2..ultima).all { it in versiones })
    }
}
