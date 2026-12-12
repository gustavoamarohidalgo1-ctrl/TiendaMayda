package com.facturastock.app.domain.model

import com.facturastock.app.domain.model.id.BusinessId
import com.facturastock.app.domain.model.id.LocationId
import com.facturastock.app.domain.model.id.ProductId
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryReadModelsTest {
    @Test
    fun `aggregates exact quantities average and value across warehouses`() {
        val item = inventoryItem(
            position("10", "5", 1),
            position("5", "8", 2),
        )

        assertEquals(0, item.totalQuantityOnHand.compareTo(BigDecimal("15")))
        assertEquals(
            0,
            requireNotNull(item.estimatedValuesByCurrency[CURRENCY])
                .compareTo(BigDecimal("90")),
        )
        assertEquals(
            0,
            requireNotNull(item.averageUnitCostsByCurrency[CURRENCY])
                .amount.compareTo(BigDecimal("6.000000000000000000")),
        )
        assertTrue(item.allAlerts.isEmpty())
    }

    @Test
    fun `negative warehouse keeps signed valuation and makes aggregate average undefined`() {
        val item = inventoryItem(
            position("10", "5", 1),
            position("-20", "2", 2, setOf(InventoryDataAlert.NEGATIVE_STOCK)),
        )

        assertEquals(0, item.totalQuantityOnHand.compareTo(BigDecimal("-10")))
        assertEquals(
            0,
            requireNotNull(item.estimatedValuesByCurrency[CURRENCY])
                .compareTo(BigDecimal("10")),
        )
        assertNull(item.averageUnitCostsByCurrency[CURRENCY])
        assertTrue(InventoryDataAlert.NEGATIVE_STOCK in item.allAlerts)
        assertTrue(InventoryDataAlert.UNDEFINED_AGGREGATE_AVERAGE in item.allAlerts)
    }

    @Test
    fun `single warehouse retains the same scale rounding and alerts as the grouped calculation`() {
        val zero = position("0", "0", 2)
        for (units in listOf("0.000", "-12", "0.000005", "200.0100")) {
            val position = position(units, "1.2345678901234567885", 1, setOf(InventoryDataAlert.ARCHIVED_LOCATION))
            val single = inventoryItem(position)
            val grouped = inventoryItem(position, zero)
            assertEquals(grouped.totalQuantityOnHand, single.totalQuantityOnHand)
            assertEquals(grouped.estimatedValuesByCurrency, single.estimatedValuesByCurrency)
            assertEquals(grouped.averageUnitCostsByCurrency, single.averageUnitCostsByCurrency)
            assertEquals(grouped.allAlerts, single.allAlerts)
        }
        val archived = inventoryItem().copy(alerts = setOf(InventoryDataAlert.ARCHIVED_PRODUCT))
        assertEquals(archived.alerts, archived.allAlerts)
        assertTrue(archived.averageUnitCostsByCurrency.isEmpty())
    }

    private fun inventoryItem(vararg positions: InventoryReadPosition): InventoryReadItem =
        InventoryReadItem(
            productId = ProductId.from(uuid(10)),
            businessId = BusinessId.from(uuid(11)),
            productName = "Producto",
            sku = "SKU-1",
            unitCode = "NIU",
            unitSymbol = "und",
            positions = positions.toList(),
        )

    private fun position(
        quantity: String,
        average: String,
        seed: Int,
        alerts: Set<InventoryDataAlert> = emptySet(),
    ): InventoryReadPosition = InventoryReadPosition(
        locationId = LocationId.from(uuid(seed)),
        locationName = "Almacén $seed",
        quantityOnHand = BigDecimal(quantity),
        averageUnitCost = InventoryCostAmount(BigDecimal(average), CURRENCY),
        version = seed.toLong(),
        updatedAt = Instant.ofEpochMilli(seed.toLong()),
        alerts = alerts,
    )

    private fun uuid(seed: Int): UUID =
        UUID.fromString("00000000-0000-0000-0000-%012d".format(seed))

    private companion object {
        val CURRENCY: CurrencyCode = CurrencyCode.of("PEN")
    }
}
