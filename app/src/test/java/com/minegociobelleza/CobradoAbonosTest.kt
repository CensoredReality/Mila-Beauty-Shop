package com.minegociobelleza

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CobradoAbonosTest {

    private fun venta(
        id: Long,
        amountUsd: String,
        isPaid: Boolean,
        paidUsd: String = "",
        paidCup: String = "",
        otherAmt: String = ""
    ) = LocalSale(
        id = id,
        client = "Ana",
        product = "Crema",
        amountUsd = amountUsd,
        dateKey = "2027-01-01",
        isPaid = isPaid,
        paidUsd = paidUsd,
        paidCup = paidCup,
        otherCur = "",
        otherAmt = otherAmt
    )

    private fun abono(
        id: Long,
        saleId: Long,
        moneda: String,
        monto: String,
        montoUsd: String
    ) = AbonoDeuda(
        id = id,
        saleId = saleId,
        cliente = "Ana",
        fecha = "2027-01-01",
        monto = monto,
        moneda = moneda,
        montoUsd = montoUsd,
        ts = id
    )

    @Test
    fun parcial_inicial_total_saldada_se_cuenta() {
        val v = venta(1, "0", true, paidUsd = "0")
        val a = abono(10, 1, "USD", "100", "100")
        assertTrue(cobrado(listOf(v), listOf(a)).contains("100.00 USD"))
        assertEquals(0, BigDecimal("100").compareTo(totalUsd(listOf(v), listOf(a))))
    }

    @Test
    fun directa_pagada_sin_abonos() {
        val v = venta(2, "100", true, paidUsd = "100")
        assertTrue(cobrado(listOf(v)).contains("100.00 USD"))
        assertEquals(0, BigDecimal("100").compareTo(totalUsd(listOf(v))))
    }

    @Test
    fun parcial_mayor_que_total_clamp_pero_abono_aparece() {
        val v = venta(3, "0", true, paidUsd = "0")
        val a = abono(11, 3, "USD", "120", "120")
        assertTrue(cobrado(listOf(v), listOf(a)).contains("120.00 USD"))
    }

    @Test
    fun cross_moneda_abono_cup() {
        val v = venta(4, "0", true, paidUsd = "0")
        val a = abono(12, 4, "CUP", "400", "1")
        assertTrue(cobrado(listOf(v), listOf(a)).contains("400.00 CUP"))
    }
}
