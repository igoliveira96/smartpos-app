package com.igorgoulart.smartpos.data.sales

import com.igorgoulart.smartpos.data.products.DecimalSerializer
import java.math.BigDecimal
import java.text.Normalizer
import kotlinx.serialization.Serializable

@Serializable
data class PaymentMethodDto(val id: String, val code: String, val name: String, val active: Boolean) {
    val isCash: Boolean get() = normalizedCode in setOf("CASH", "DINHEIRO", "MONEY", "ESPECIE")
    val normalizedCode: String get() = Normalizer.normalize(code.uppercase(java.util.Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
}

@Serializable
data class CreateSaleRequest(
    val idempotencyKey: String,
    val items: List<CreateSaleItemRequest>,
    @Serializable(with = DecimalSerializer::class) val discount: BigDecimal = BigDecimal.ZERO
)

@Serializable
data class CreateSaleItemRequest(
    val productId: String,
    @Serializable(with = DecimalSerializer::class) val quantity: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val discount: BigDecimal = BigDecimal.ZERO
)

@Serializable
data class CompleteSaleRequest(val payments: List<SalePaymentRequest>)

@Serializable
data class SalePaymentRequest(
    val paymentMethodId: String,
    @Serializable(with = DecimalSerializer::class) val amount: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val receivedAmount: BigDecimal? = null
)

@Serializable
data class ReverseSaleRequest(val reason: String)

@Serializable
data class SaleSummaryDto(
    val id: String,
    val unitId: String,
    val createdBy: String,
    val status: String,
    @Serializable(with = DecimalSerializer::class) val subtotal: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val discount: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val total: BigDecimal,
    val createdAt: String,
    val updatedAt: String,
    val canceledBy: String? = null,
    val canceledAt: String? = null,
    val cancellationReason: String? = null
)

@Serializable
data class SaleDto(val sale: SaleSummaryDto, val items: List<SaleItemDto>, val payments: List<SalePaymentDto>)

@Serializable
data class SaleItemDto(
    val id: String,
    val productId: String,
    val unitProductId: String,
    val productName: String,
    val productSku: String,
    @Serializable(with = DecimalSerializer::class) val quantity: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val unitPrice: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val discount: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val total: BigDecimal
)

@Serializable
data class SalePaymentDto(
    val id: String,
    val paymentMethodId: String,
    @Serializable(with = DecimalSerializer::class) val amount: BigDecimal,
    @Serializable(with = DecimalSerializer::class) val receivedAmount: BigDecimal? = null,
    @Serializable(with = DecimalSerializer::class) val change: BigDecimal? = null,
    val createdAt: String
)
