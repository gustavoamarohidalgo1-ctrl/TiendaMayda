package com.facturastock.app.feature.inventory

import com.facturastock.app.domain.model.InventoryDataAlert
import com.facturastock.app.domain.model.InventoryReadItem
import com.facturastock.app.domain.model.id.BusinessId
import com.facturastock.app.domain.model.id.ProductId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.text.Normalizer
import java.util.Collections
import java.util.Locale

/**
 * Snapshot de nombres: los cambios de stock, costo o diagnóstico no repiten la normalización.
 * Preparar otro índice nunca modifica éste; el consumidor publica el candidato sólo junto con
 * el inventario aceptado. Así una cancelación no deja términos de una emisión incompleta.
 */
internal class InventorySearchIndex private constructor(
    private val names: Map<ProductId, IndexedName>,
    val termsByProduct: Map<ProductId, List<String>>,
) {
    suspend fun prepare(
        items: List<InventoryReadItem>,
        normalizeName: (String) -> String = { it.inventorySearchKey() },
    ): InventorySearchIndex {
        val context = currentCoroutineContext()
        context.ensureActive()
        if (items.size == names.size) {
            val entries = names.entries.iterator()
            var compared = 0
            val sameNames = items.all { item ->
                if (compared++ % 64 == 0) context.ensureActive()
                val previous = entries.next()
                previous.key == item.productId && previous.value.businessId == item.businessId &&
                    previous.value.source == item.productName
            }
            if (sameNames) return this
        }
        val nextNames = LinkedHashMap<ProductId, IndexedName>(items.size)
        val nextTerms = LinkedHashMap<ProductId, List<String>>(items.size)
        items.forEachIndexed { index, item ->
            if (index % 64 == 0) context.ensureActive()
            val name =
                names[item.productId]?.takeIf {
                    it.businessId == item.businessId && it.source == item.productName
                } ?: IndexedName(item.businessId, item.productName, listOf(normalizeName(item.productName)))
            nextNames[item.productId] = name
            nextTerms[item.productId] = name.terms
        }
        context.ensureActive()
        // Reconstruir las claves conserva el orden actual y descarta productos eliminados o
        // pertenecientes al negocio anterior, sin retener el catálogo completo en cada entrada.
        return InventorySearchIndex(
            Collections.unmodifiableMap(nextNames),
            Collections.unmodifiableMap(nextTerms),
        )
    }

    private class IndexedName(
        val businessId: BusinessId,
        val source: String,
        val terms: List<String>,
    )

    companion object {
        val Empty = InventorySearchIndex(emptyMap(), emptyMap())
    }
}

internal class InventoryNameSearch private constructor(
    private val source: List<InventoryReadItem>,
    private val current: Result,
    private val recent: List<Result>,
) {
    val items: List<InventoryReadItem> get() = current.items

    // No se encadenan búsquedas: cada entrada sólo contiene la consulta y referencias a las
    // fichas de esta emisión. Una nueva lista de Room invalida todas las entradas anteriores.
    private class Result(val needle: String, val items: List<InventoryReadItem>)

    companion object {
        private const val HISTORY_LIMIT = 3

        suspend fun filter(
            source: List<InventoryReadItem>,
            query: String,
            termsByProduct: Map<ProductId, List<String>>,
            previous: InventoryNameSearch? = null,
        ): InventoryNameSearch {
            val context = currentCoroutineContext()
            context.ensureActive()
            val needle = query.inventorySearchKey().takeIf { it.length >= 2 }.orEmpty()
            val sameSource = previous?.takeIf { it.source === source }
            if (sameSource != null && sameSource.current.needle == needle) return sameSource
            val cached = sameSource?.recent?.firstOrNull { it.needle == needle }
            val history: List<Result> = if (sameSource == null) emptyList() else buildList(HISTORY_LIMIT) {
                add(sameSource.current)
                for (entry in sameSource.recent) {
                    if (size == HISTORY_LIMIT) break
                    if (entry !== cached) add(entry)
                }
            }
            if (cached != null) return InventoryNameSearch(source, cached, history)
            if (needle.isEmpty()) return InventoryNameSearch(source, Result(needle, source.visibleInventory()), history)

            // También al añadir texto por delante o en ambos extremos sólo pueden coincidir
            // productos ya visibles. Evita revisar de nuevo el estado de cada ficha.
            val reuse = sameSource?.current?.takeIf { needle.contains(it.needle) }
            val candidates = reuse?.items ?: source
            val matches = candidates.filterIndexed { index, item ->
                if (index % 64 == 0) context.ensureActive()
                if (reuse == null && InventoryDataAlert.ARCHIVED_PRODUCT in item.allAlerts) return@filterIndexed false
                val terms = termsByProduct[item.productId] ?: return@filterIndexed false
                if (terms.size == 1) terms[0].contains(needle) else terms.any { it.contains(needle) }
            }
            context.ensureActive()
            val result = if (matches.size == candidates.size) candidates else matches
            return InventoryNameSearch(source, Result(needle, result), history)
        }
    }
}

internal fun List<InventoryReadItem>.visibleInventory(): List<InventoryReadItem> =
    if (all { InventoryDataAlert.ARCHIVED_PRODUCT !in it.allAlerts }) this
    else filter { InventoryDataAlert.ARCHIVED_PRODUCT !in it.allAlerts }

private val inventorySearchMarks = Regex("\\p{M}+")

internal fun String.inventorySearchKey(): String {
    val text = trim()
    // En ASCII no existen marcas combinantes ni descomposiciones canónicas. Evita iniciar
    // el normalizador Unicode y el motor de expresiones regulares por cada nombre sencillo.
    if (text.all { it.code < 128 }) return text.lowercase(Locale.ROOT)
    return Normalizer
        .normalize(text, Normalizer.Form.NFD)
        .replace(inventorySearchMarks, "")
        .lowercase(Locale.ROOT)
}
