package com.igorgoulart.smartpos.data.products

import java.math.BigDecimal
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.jsonPrimitive

@OptIn(ExperimentalSerializationApi::class)
object DecimalSerializer : KSerializer<BigDecimal> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Decimal", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): BigDecimal = try {
        (decoder as JsonDecoder).decodeJsonElement().jsonPrimitive.content.toBigDecimal()
    } catch (exception: NumberFormatException) {
        throw SerializationException("Decimal inválido.", exception)
    }
    override fun serialize(encoder: Encoder, value: BigDecimal) {
        (encoder as JsonEncoder).encodeJsonElement(JsonUnquotedLiteral(value.toPlainString()))
    }
}

@Serializable
data class ProductDto(
    val id: String,
    val name: String,
    val sku: String,
    val active: Boolean,
    val barcode: String? = null,
    val description: String? = null
)

@Serializable
data class ProductRequest(val name: String, val sku: String, val barcode: String?, val description: String?, val active: Boolean)

@Serializable
data class UnitProductDto(
    val id: String,
    val unitId: String,
    val product: ProductDto,
    @Serializable(with = DecimalSerializer::class) val price: BigDecimal,
    val active: Boolean
)

@Serializable
data class AssignProductRequest(val productId: String, @Serializable(with = DecimalSerializer::class) val price: BigDecimal)

@Serializable
data class StockDto(val unitProductId: String, @Serializable(with = DecimalSerializer::class) val quantity: BigDecimal)

@Serializable
data class StockEntryRequest(val type: String, @Serializable(with = DecimalSerializer::class) val quantity: BigDecimal, val reason: String)

@Serializable
data class StockMovementDto(val reason: String, @Serializable(with = DecimalSerializer::class) val quantity: BigDecimal, val type: String)

@Serializable
data class ProductPage<T>(val items: List<T>, val page: Int, val totalPages: Int, val totalElements: Long)

data class SaleProduct(val assignment: UnitProductDto, val stock: BigDecimal?) {
    val id: String get() = assignment.product.id
    val name: String get() = assignment.product.name
    val sku: String get() = assignment.product.sku
    val priceCents: Long get() = assignment.price.movePointRight(2).longValueExact()
}
