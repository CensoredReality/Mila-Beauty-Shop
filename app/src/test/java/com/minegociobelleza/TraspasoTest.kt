package com.minegociobelleza
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class TraspasoTest {
  private fun venta(id: Long, dateKey: String = "2026-12-27", monto: String = "10") = LocalSale(
    id = id,
    client = "Cliente $id",
    product = "Producto",
    amountUsd = monto,
    dateKey = dateKey,
    isPaid = true
  )
  private fun producto(id: Long, categoria: String, nombre: String) = Product(
    id = id, category = categoria, name = nombre, priceUsd = "5", priceCup = "2000"
  )
  private fun pedido(id: Long, cliente: String = "Cliente") = Pedido(
    id = id, client = cliente, product = "Producto", usd = "10", cup = "",
    wholesale = false, createdKey = "2026-12-27", lines = ""
  )
  private fun paquete(
    sales: List<LocalSale>,
    products: List<Product> = emptyList(),
    pedidos: List<Pedido> = emptyList()
  ) = PaqueteTraspaso(
    deviceId = "dev-1",
    deviceName = "Teléfono A",
    exportedAt = 1_700_000_000_000L,
    rangeFrom = "2026-12-27",
    rangeTo = "2026-12-27",
    rate = "400",
    sales = sales,
    products = products,
    pedidos = pedidos
  )
  @Test fun alcance_filtra_por_dia_corte_y_todo() {
    val sales = listOf(
      venta(1000, "2026-12-25"),
      venta(2000, "2026-12-26"),
      venta(3000, "2026-12-27")
    )
    assertEquals(1, ventasParaAlcance(sales, AlcanceTraspaso.HOY, 0L, "2026-12-27").size)
    assertEquals(3, ventasParaAlcance(sales, AlcanceTraspaso.TODO, 0L, "2026-12-27").size)
    assertEquals(1, ventasParaAlcance(sales, AlcanceTraspaso.ULTIMO_CORTE, 2500L, "2026-12-27").size)
    // Sin corte previo, usa las ventas de hoy
    assertEquals(1, ventasParaAlcance(sales, AlcanceTraspaso.ULTIMO_CORTE, 0L, "2026-12-27").size)
  }
  @Test fun paquete_ida_y_vuelta_con_ventas() {
    val original = paquete(listOf(venta(10), venta(20, monto = "12.5")))
    val leido = leerPaqueteJson(paqueteAJson(original))
    assertEquals("Teléfono A", leido.deviceName)
    assertEquals("400", leido.rate)
    assertEquals(2, leido.sales.size)
    assertEquals("12.5", leido.sales[1].amountUsd)
  }
  @Test fun paquete_danado_se_rechaza() {
    val json = paqueteAJson(paquete(listOf(venta(10))))
    val danado = json.replace("\"12.5\"", "\"99\"").replace("\"10\"", "\"99\"")
    val fallo = runCatching { leerPaqueteJson(danado) }.isFailure
    assertTrue(fallo)
  }
  @Test fun compresion_ida_y_vuelta() {
    val texto = "{\"hola\":\"mundo\"}"
    assertEquals(texto, descomprimirTexto(comprimirTexto(texto)))
  }
  @Test fun vista_previa_separa_nuevas_duplicadas_y_resume() {
    val sales = listOf(
      venta(10, "2026-12-26", "10"),
      venta(20, "2026-12-27", "20"),
      venta(30, "2026-12-27", "30")
    )
    val v = calcularVistaPrevia(paquete(sales), setOf(10L, 30L))
    assertEquals(1, v.nuevas)
    assertEquals(2, v.duplicadas)
    assertEquals(2, v.dias.size)
    assertEquals("2026-12-27", v.dias[0].fecha)
    assertEquals(50.toBigDecimal().setScale(2), v.dias[0].totalUsd)
    assertEquals(60.toBigDecimal().setScale(2), v.totalUsd)
    assertTrue(v.pagos.any { it.etiqueta == "Efectivo" && it.cantidad == 3 })
  }
  @Test fun etiqueta_pago_distingue_tarjeta_y_transferencia() {
    assertEquals("Efectivo", etiquetaPago(venta(1)))
    assertEquals("Transferencia", etiquetaPago(venta(1).copy(viaCup = "Transferencia")))
    assertEquals("Tarjeta Principal", etiquetaPago(venta(1).copy(viaUsd = "Principal")))
  }
  @Test fun paquete_ida_y_vuelta_con_catalogo_y_pedidos() {
    val original = paquete(
      sales = listOf(venta(10)),
      products = listOf(producto(1, "Uñas", "Esmalte"), producto(2, "Cabello", "Shampoo")),
      pedidos = listOf(pedido(100, "Ana"), pedido(200, "Luis"))
    )
    val leido = leerPaqueteJson(paqueteAJson(original))
    assertEquals(2, leido.products.size)
    assertEquals("Uñas", leido.products[0].category)
    assertEquals(2, leido.pedidos.size)
    assertEquals("Luis", leido.pedidos[1].client)
  }
  @Test fun paquete_con_catalogo_alterado_se_rechaza() {
    val json = paqueteAJson(paquete(listOf(venta(10)), products = listOf(producto(1, "Uñas", "Esmalte"))))
    val danado = json.replace("Esmalte", "Otra cosa")
    assertTrue(runCatching { leerPaqueteJson(danado) }.isFailure)
  }
  @Test fun productos_faltantes_evita_duplicados_por_id_y_por_nombre() {
    val actuales = listOf(producto(1, "Uñas", "Esmalte"), producto(2, "Cabello", "Shampoo"))
    val entrantes = listOf(
      producto(1, "Uñas", "Esmalte"),
      producto(9, "Cabello", "shampoo"),
      producto(3, "Maquillaje", "Labial"),
      producto(4, "Maquillaje", "Base")
    )
    val faltan = productosFaltantes(entrantes, actuales)
    assertEquals(2, faltan.size)
    assertTrue(faltan.all { it.category == "Maquillaje" })
    assertEquals(listOf("Maquillaje"), categoriasFaltantes(faltan, actuales))
  }
  @Test fun pedidos_faltantes_por_id() {
    val actuales = listOf(pedido(100), pedido(300))
    val entrantes = listOf(pedido(100), pedido(200), pedido(300), pedido(400))
    val faltan = pedidosFaltantes(entrantes, actuales)
    assertEquals(listOf(200L, 400L), faltan.map { it.id })
  }
  @Test fun vista_previa_cuenta_catalogo_y_pedidos() {
    val p = paquete(
      sales = listOf(venta(10)),
      products = listOf(producto(1, "Uñas", "Esmalte"), producto(2, "Maquillaje", "Labial")),
      pedidos = listOf(pedido(100), pedido(200))
    )
    val v = calcularVistaPrevia(
      p, emptySet(),
      productosExistentes = listOf(producto(1, "Uñas", "Esmalte")),
      pedidosExistentes = listOf(pedido(100))
    )
    assertEquals(1, v.productosNuevos)
    assertEquals(1, v.productosExistentes)
    assertEquals(listOf("Maquillaje"), v.categoriasNuevas)
    assertEquals(1, v.pedidosNuevos)
    assertEquals(1, v.pedidosExistentes)
  }
  @Test fun seleccion_decide_que_aplicar() {
    assertTrue(incluyeVentas(SeleccionTraspaso.TODO))
    assertTrue(incluyeCatalogo(SeleccionTraspaso.TODO))
    assertTrue(incluyePedidos(SeleccionTraspaso.TODO))
    assertTrue(incluyeVentas(SeleccionTraspaso.VENTAS))
    assertFalse(incluyeCatalogo(SeleccionTraspaso.VENTAS))
    assertFalse(incluyePedidos(SeleccionTraspaso.VENTAS))
    assertTrue(incluyeCatalogo(SeleccionTraspaso.CATALOGO))
    assertFalse(incluyeVentas(SeleccionTraspaso.CATALOGO))
    assertTrue(incluyePedidos(SeleccionTraspaso.PEDIDOS))
    assertFalse(incluyeCatalogo(SeleccionTraspaso.PEDIDOS))
  }
  @Test fun huella_cambia_si_cambia_el_contenido() {
    val a = sha256Texto("uno")
    val b = sha256Texto("dos")
    assertFalse(a == b)
    assertEquals(64, a.length)
  }
  @Test fun productos_faltantes_no_repite_ids() {
    val entrantes = listOf(
      producto(7, "Uñas", "Esmalte A"),
      producto(7, "Uñas", "Esmalte B")
    )
    val faltan = productosFaltantes(entrantes, emptyList())
    assertEquals(1, faltan.size)
    assertEquals("Esmalte A", faltan[0].name)
  }
  @Test fun codigo_enlace_ignora_mayusculas_y_espacios() {
    assertEquals("K7M2QX", limpiarCodigoEnlace(" k7m2-qx "))
    assertTrue(codigoCoincide("K7M2QX", "k7m2qx"))
    assertTrue(codigoCoincide("K7M2QX", " K7M2QX "))
    assertFalse(codigoCoincide("K7M2QX", "K7M2QY"))
    assertFalse(codigoCoincide("", ""))
  }
  @Test fun reemplazar_solo_cambia_lo_que_el_paquete_trae() {
    val soloCatalogo = paquete(emptyList(), products = listOf(producto(1, "Uñas", "Esmalte")))
    assertFalse(seReemplazanVentas(SeleccionTraspaso.TODO, soloCatalogo))
    assertTrue(seReemplazaCatalogo(SeleccionTraspaso.TODO, soloCatalogo))
    assertFalse(seReemplazanPedidos(SeleccionTraspaso.TODO, soloCatalogo))
    val todo = paquete(
      sales = listOf(venta(10)),
      products = listOf(producto(1, "Uñas", "Esmalte")),
      pedidos = listOf(pedido(100))
    )
    assertTrue(seReemplazanVentas(SeleccionTraspaso.TODO, todo))
    assertTrue(seReemplazaCatalogo(SeleccionTraspaso.TODO, todo))
    assertTrue(seReemplazanPedidos(SeleccionTraspaso.TODO, todo))
    // Si la selección no incluye una parte, nunca se reemplaza
    assertFalse(seReemplazaCatalogo(SeleccionTraspaso.VENTAS, todo))
    assertFalse(seReemplazanVentas(SeleccionTraspaso.TODO, PaqueteTraspaso("d", "T", 0, "", "", "", emptyList())))
  }

  @Test fun unir_catalogo_actualiza_precio_y_conserva_el_id_existente() {
    val actuales = listOf(
      Product(1, "Uñas", "Esmalte", "5", "2000"),
      Product(2, "Cabello", "Shampoo", "8", "3200")
    )
    val entrantes = listOf(
      Product(9, "Uñas", "esmalte", "6", "2400"),
      Product(3, "Maquillaje", "Labial", "4", "1600")
    )
    val c = cambiosCatalogo(entrantes, actuales)
    assertEquals(listOf(3L), c.insertar.map { it.id })
    assertEquals(1, c.actualizar.size)
    assertEquals(1L, c.actualizar[0].id)
    assertEquals("6", c.actualizar[0].priceUsd)
    assertEquals("2400", c.actualizar[0].priceCup)
    // Un producto igual no se toca
    val iguales = cambiosCatalogo(actuales, actuales)
    assertTrue(iguales.insertar.isEmpty())
    assertTrue(iguales.actualizar.isEmpty())
  }

  @Test fun vista_previa_cuenta_productos_actualizados() {
    val p = paquete(
      sales = emptyList(),
      products = listOf(
        Product(9, "Uñas", "Esmalte", "6", "2400"),
        Product(3, "Maquillaje", "Labial", "4", "1600")
      )
    )
    val v = calcularVistaPrevia(
      p, emptySet(),
      productosExistentes = listOf(Product(1, "Uñas", "Esmalte", "5", "2000"))
    )
    assertEquals(1, v.productosNuevos)
    assertEquals(1, v.productosActualizados)
    assertEquals(1, v.productosExistentes)
    assertEquals(listOf("Maquillaje"), v.categoriasNuevas)
  }

  @Test fun confirmar_reemplazo_dice_que_parte_se_cambia() {
    val soloCatalogo = paquete(
      sales = emptyList(),
      products = listOf(producto(1, "Uñas", "Esmalte"), producto(2, "Cabello", "Shampoo"))
    )
    val texto = textoConfirmarReemplazo(soloCatalogo)
    assertTrue(texto.contains("Se cambiará solo: catálogo (2 productos)"))
    assertTrue(texto.contains("queda igual"))
    assertFalse(texto.contains("ventas ("))
    assertFalse(texto.contains("pedidos ("))
  }

  @Test fun paquete_schema_2_se_sigue_leyendo() {
    val sales = listOf(venta(10))
    val products = listOf(producto(1, "Uñas", "Esmalte"))
    val pedidos = listOf(pedido(100))
    val salesJson = salesToJson(sales)
    val productsJson = productsToJson(products)
    val pedidosJson = pedidosToJson(pedidos)
    val deviceId = "dev-1"
    val exportedAt = 1_700_000_000_000L
    val checksum = sha256Texto("$deviceId|$exportedAt|${salesJson.toString()}|$productsJson|$pedidosJson")
    val json = org.json.JSONObject().apply {
      put("app", "VendiTraspaso")
      put("schema", 2)
      put("deviceId", deviceId)
      put("deviceName", "Teléfono A")
      put("exportedAt", exportedAt)
      put("rangeFrom", "2026-12-27")
      put("rangeTo", "2026-12-27")
      put("rate", "400")
      put("sales", salesJson)
      put("products", productsJson)
      put("pedidos", pedidosJson)
      put("checksum", checksum)
    }.toString()
    val leido = leerPaqueteJson(json)
    assertEquals(1, leido.sales.size)
    assertEquals(1, leido.products.size)
    assertEquals(1, leido.pedidos.size)
    assertTrue(leido.clientes.isEmpty())
    assertTrue(leido.abonos.isEmpty())
    assertTrue(leido.notas.isEmpty())
    assertTrue(leido.cierres.isEmpty())
  }

  @Test fun vista_previa_cuenta_clientes_notas_abonos_y_cierres() {
    val p = paquete(sales = emptyList())
    val paqueteConTodo = p.copy(
      clientes = listOf(Cliente(1, "Ana", "ana", limiteUsd = "", ultimoUso = 1)),
      notas = listOf(Nota(2, "T", "B", false, 1)),
      abonos = emptyList(),
      cierres = listOf(CierreGuardado(day = "2027-01-01", ts = 1, totalUsd = "10", ventas = 1))
    )
    val v = calcularVistaPrevia(
      paqueteConTodo, emptySet(),
      clientesExistentes = emptyList(),
      notasExistentes = emptyList(),
      cierresExistentes = emptyList()
    )
    assertEquals(1, v.clientesNuevos)
    assertEquals(1, v.notasNuevas)
    assertEquals(1, v.cierresNuevos)
  }

  @Test fun texto_union_distingue_nuevas_y_actualizadas() {
    assertEquals("No había nada nuevo que unir en lo elegido.", textoUnionTraspaso(ResultadoTraspaso()))
    assertEquals(
      "Se unió: 1 venta nueva (2 actualizadas).",
      textoUnionTraspaso(ResultadoTraspaso(ventas = 1, ventasActualizadas = 2))
    )
    assertEquals(
      "Se unió: 2 ventas actualizadas.",
      textoUnionTraspaso(ResultadoTraspaso(ventasActualizadas = 2))
    )
    assertEquals(
      "Se unió: 2 productos de catálogo (1 categoría nueva), 1 pedido.",
      textoUnionTraspaso(ResultadoTraspaso(productos = 2, categorias = listOf("Skincare"), pedidos = 1))
    )
    assertEquals(
      "Se unió: 2 productos actualizados.",
      textoUnionTraspaso(ResultadoTraspaso(productosActualizados = 2))
    )
  }
}
