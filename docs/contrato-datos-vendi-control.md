# Contrato de datos v1 — Vendí ↔ Vendí-Control

**Versión:** v1  
**Fecha:** 2027-01-02  
**Compatibilidad:** Vendí exporta schema 3 (traspaso), backup JSON v1 (con checksum) y exportaciones XLSX/CSV/PDF. Vendí-Control debe aceptar schema 1, 2 y 3 para traspaso y backup sin checksum (copias viejas).

---

## 1. Propósito y frontera

- **Vendí** = puesto de venta (caja, ventas, fiado, catálogo, pedidos, cierre diario).
- **Vendí-Control** = dueño (inventario/stock, reportes, auditoría contable).
- Vendí **no** implementa stock, inventario ni arqueo contable. Solo documenta/estabiliza lo que ya exporta o traspasa.
- Vendí no cambia su lógica por este contrato; Control consume lo que Vendí produce.

---

## 2. Traspaso JSON (schema 3)

### Cabecera
| Campo | Tipo | Notas |
|---|---|---|
| `app` | String | `"VendiTraspaso"` |
| `schema` | Int | `1`, `2` o `3` |
| `deviceId` | String | Identificador del teléfono |
| `deviceName` | String | Nombre del dispositivo |
| `exportedAt` | Long | Epoch ms |
| `rangeFrom` | String | `yyyy-MM-dd` (inicio del rango) |
| `rangeTo` | String | `yyyy-MM-dd` (fin del rango) |
| `rate` | String | Tasa USD→CUP usada, vacío si no aplica |
| `checksum` | String | SHA-256 (ver regla abajo) |

### Entidades
| Clave JSON | Entidad | Campos clave |
|---|---|---|
| `sales` | `LocalSale` | `id`, `client`, `product`, `amountUsd`, `dateKey`, `isPaid`, `paidUsd`, `paidCup`, `otherCur`, `otherAmt`, `viaUsd`, `viaCup`, `viaOther`, `vueltoCup`, `wholesale`, `lines` |
| `products` | `Product` | `id`, `category`, `name`, `priceUsd`, `priceCup`, `subcategory` |
| `pedidos` | `Pedido` | `id`, `client`, `product`, `usd`, `cup`, `wholesale`, `createdKey`, `lines`, `note` |
| `clientes` | `Cliente` | `id`, `nombre`, `nombreNorm`, `limiteUsd`, `ultimoUso` |
| `abonos` | `AbonoDeuda` | `id`, `saleId`, `cliente`, `fecha`, `monto`, `moneda`, `montoUsd`, `ts` |
| `notas` | `Nota` | `id`, `title`, `body`, `pinned`, `updated` |
| `cierres` | `CierreGuardado` | `day`, `ts`, `totalUsd`, `ventas`, `efectivo` (map), `porVia` (map) |

### Checksum
- Schema 3: `SHA-256(deviceId | exportedAt | salesJson | productsJson | pedidosJson | clientesJson | abonosJson | notasJson | cierresJson)`.
- Schema 2: sin `abonos`, `notas`, `cierres`.
- Schema 1: solo `sales`.

### Compatibilidad backward
- Control debe aceptar schema 1, 2 y 3.
- Si `products`/`pedidos`/`clientes`/`abonos`/`notas`/`cierres` faltan, tratarlos como listas vacías.
- Si `checksum` falta (copias viejas), no fallar; solo advertir.

---

## 3. Exportaciones

### XLSX ventas
**Hojas:** `Resumen`, `Detalle de Ventas`.

**Resumen (KPIs):** Período, Tasa de cambio usada, Ventas en el archivo, Generado, Total Ventas, Facturación USD, Facturación CUP, Equivalente Total USD, Ticket Promedio, Promedio por línea, Top productos.

**Detalle de Ventas (12 columnas):**
1. Fecha
2. Hora
3. Cliente
4. Producto
5. Cantidad
6. Precio Unit.
7. Moneda
8. Subtotal
9. Equiv. USD
10. Equiv. CUP
11. Venta
12. Tasa del momento

### XLSX pedidos
**Hojas:** `Resumen`, `Pedidos`.

**Resumen:** Pedidos en el archivo, Total USD, Total CUP, Mayoristas, Generado.

**Pedidos (9 columnas):**
1. ID
2. Fecha
3. Cliente
4. Producto
5. USD
6. CUP
7. Mayorista
8. Nota
9. Líneas

### CSV ventas (14 columnas)
`Fecha, Cliente, Producto, Monto USD, Moneda otra, Monto otra, Pagado USD, Pagado CUP, Vuelto CUP, Via USD, Via CUP, Via otra, Mayorista/Regular, Estado`

### CSV pedidos (9 columnas)
`ID, Fecha, Cliente, Producto, USD, CUP, Mayorista, Nota, Líneas`

### CSV catálogo
Exporta productos (cabecera según `catalogoACsv`).

### PDF ventas
Columnas: Fecha, Cliente, Producto, USD, Estado.  
**Aclaración:** PDF es de entrega rápida; no es formato principal para Control.

---

## 4. Backup JSON

### Estructura
```json
{
  "app": "MiNegocioBelleza",
  "data": { ... },
  "checksum": "sha256(data)"
}
```

### `data`
- Incluye prefs (excepto `sales_json` y claves protegidas) + `sales`, `products`, `pedidos`, `notas`, `clientes`.
- `abonos_json` y `cierres_historial` sí viajan (están en prefs).
- Checksum opcional en copias viejas (se abren igual).

### Claves protegidas (`CLAVES_PROTEGIDAS`) — no viajan ni se restauran
`cards_json`, `lock`, `lock_timeout`, `bloquear_capturas`, `privacy`, `welcomed`, `copia_auto_dia`, `last_backup`, `last_prompt`, `traspaso_device_id`.

### Contraseña opcional
- Si se cifra, el JSON lleva `cifrado: true` y el payload cifrado.
- Descifrado con la contraseña del usuario.

---

## 5. Modelo Room v9 y datos en prefs

### Entidades Room
| Entidad | Tabla | Campos |
|---|---|---|
| `LocalSale` | `sales` | `id` (PK), `client`, `product`, `amountUsd`, `dateKey`, `isPaid`, `paidUsd`, `paidCup`, `otherCur`, `otherAmt`, `viaUsd`, `viaCup`, `viaOther`, `vueltoCup`, `wholesale`, `lines` |
| `Product` | `products` | `id` (PK), `category`, `name`, `priceUsd`, `priceCup`, `subcategory` |
| `Pedido` | `pedidos` | `id` (PK), `client`, `product`, `usd`, `cup`, `wholesale`, `createdKey`, `lines`, `note` |
| `Nota` | `notas` | `id` (PK), `title`, `body`, `pinned`, `updated` |
| `Cliente` | `clientes` | `id` (PK), `nombre`, `nombreNorm`, `limiteUsd`, `ultimoUso` |

### Datos en prefs relevantes para Control
| Clave | Tipo | Contenido |
|---|---|---|
| `rate` | String | Tasa actual USD→CUP |
| `rate_history` | String (JSON) | Historial de tasas por día |
| `abonos_json` | String (JSON) | Historial de abonos |
| `cierres_historial` | String (JSON) | Cierres de caja (máx. 30) |
| `otra_nombre` | String | Moneda temporal opcional |
| `otra_tasa` | String | Tasa de moneda temporal |
| `category_order` | String | Orden de categorías (no viaja en v1) |
| `rounding` | Int | Paso de redondeo |
| `meta_dia_usd` | String | Meta diaria en USD |

---

## 6. Reglas de consumo para Vendí-Control

1. **Deduplicación multi-dispositivo:** usar `(deviceId, id)` cuando se agreguen traspasos; si no hay `deviceId`, usar `(dateKey, id)`.
2. **Fechas:** `yyyy-MM-dd` sin zona horaria = día operativo local del dispositivo. Usar `ts`/`exportedAt` para ordenar ingestas.
3. **Monedas/montos:** son `String`. Parseo decimal seguro; valores vacíos/ausentes = 0 o null según contexto.
4. **`otra_nombre`/`otra_tasa`:** moneda temporal opcional, no versionada. Control puede ignorarla o registrarla como "otra".
5. **`category_order`:** no viaja en contrato v1; no crítico para reportes.

---

## 7. Qué consume Control vs qué se queda en Vendí

| Dato | Consume Control | Se queda en Vendí |
|---|---|---|
| Ventas, productos, pedidos, clientes, notas | Sí | — |
| Abonos, cierres, tasa, historial de tasa | Sí | — |
| Tarjetas cifradas (`cards_json`) | No | Sí |
| Bloqueo/privacidad/capturas | No | Sí |
| Demo data | No (base en memoria) | Sí |

---

## 8. Riesgos de compatibilidad futura

1. **Migración Room v9→v10:** si se añaden campos a `LocalSale`/`Product`/etc., el traspaso schema 3 no los incluye hasta actualizar `PaqueteTraspaso` y `huellaPaquete`.
2. **Prefs dinámicas en backup:** `jsonDeCopia` serializa `prefs.all` dinámicamente; si Control asume claves fijas, un cambio en Vendí rompe el consumo.
3. **`CLAVES_PROTEGIDAS`:** es un `setOf` hardcodeado; si se añade una clave sensible nueva, debe añadirse aquí.

---

## 9. Huecos conocidos y decisiones diferidas

- `LocalSale.id` es `Long` autogenerado; no hay garantía de unicidad global entre dispositivos.
- Fechas son `String` sin zona horaria explícita.
- Montos son `String` sin tipo numérico.
- `otra_nombre`/`otra_tasa` no versionados.
- `category_order` no viaja.
- PDF ventas es de entrega rápida, no formato principal para Control.

**Decisiones diferidas:** no se prometen cambios en Vendí aún; este documento solo congela lo existente.