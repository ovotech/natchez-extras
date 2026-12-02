package com.ovoenergy.natchez.extras.datadog.data

import cats.syntax.either._
import scala.util.Random
import cats.effect.Sync
import io.circe.Decoder
import io.circe.Encoder

sealed trait UnsignedBigInt {
  def value: BigInt = bigInt
  def radix: Radix
  protected def bigInt: BigInt
  protected def maxBitLength: Short

  // Extracts the lower 64 bits of the BigInt value.
  def toLower64Bit: UnsignedBigInt.Lower64Bit =
    UnsignedBigInt.Lower64Bit(BigInt(1, bigInt.toByteArray.takeRight(8)))

  // Extracts the "upper" 64 bits of the BigInt value
  def toUpper64Bit: UnsignedBigInt.Upper64Bit = {
    val upper = bigInt >> 64
    UnsignedBigInt.Upper64Bit(BigInt(1, upper.toByteArray.takeRight(8)))
  }

  def toUnsignedString: String =
    bigInt.toString(10)

  def toUnsignedHexString: String =
    // When represented as hexadecimal string, 2 characters are needed for every byte
    bigInt.toString(16).reverse.padTo(maxBitLength / 8 * 2, '0').reverse
}

object UnsignedBigInt {
  // This Type is used when the trace is sent to DD's trace endpoint,
  // the trace_id field's type is int64, and can only contain the lower 64 bits of a 128 bit trace id
  // https://docs.datadoghq.com/tracing/guide/send_traces_to_agent_by_api/?tab=shell#model
  case class Lower64Bit(value: BigInt) extends AnyVal
  object Lower64Bit {
    implicit val encoder: Encoder[Lower64Bit] = Encoder.encodeBigInt.contramap(_.value)
    implicit val decoder: Decoder[Lower64Bit] = Decoder.decodeBigInt.map(Lower64Bit.apply)
  }

  // This type is used to send the upper 64 bits of a 128 bit trace id
  case class Upper64Bit(value: BigInt) extends AnyVal
  // object Upper64Bit {
  //   implicit val encoder: Encoder[Upper64Bit] = Encoder.encodeLong.contramap(_.value)
  //   implicit val decoder: Decoder[Upper64Bit] = Decoder.decodeLong.map(Upper64Bit.apply)
  // }
}

sealed abstract class Radix(val value: Int) {}

object Radix {
  case object Decimal extends Radix(10)
  case object Hex extends Radix(16)
}

case class TraceId(protected val bigInt: BigInt, radix: Radix) extends UnsignedBigInt {
  protected override def maxBitLength: Short = 128

}

object TraceId {
  def random[F[_]: Sync](radix: Radix): F[TraceId] =
    Sync[F].delay {
      // For backward compatiliby reason the random TraceIds generated here are only 64bit long
      TraceId(BigInt(64, Random), radix)
    }

  def fromBigInt(bigInt: BigInt, radix: Radix): TraceId =
    TraceId(BigInt(1, bigInt.toByteArray), radix)

  def fromString(string: String, radix: Radix): Either[String, TraceId] = {
    Either
      .cond(!string.startsWith("-"), string, "TraceId cannot be construced from signed, negative string")
      .flatMap(str =>
        Either
          .catchNonFatal(BigInt(str, radix.value))
          .bimap(_.getMessage(), fromBigInt(_, radix))
      )
  }

}

case class SpanId(protected val bigInt: BigInt, radix: Radix) extends UnsignedBigInt {
  protected override def maxBitLength: Short = 128
}

object SpanId {
  def random[F[_]: Sync](radix: Radix): F[SpanId] =
    Sync[F].delay(SpanId(BigInt(64, Random), radix))

  def fromBigInt(bigInt: BigInt, radix: Radix): SpanId =
    SpanId(BigInt(1, bigInt.toByteArray), radix)

  def fromString(string: String, radix: Radix): Either[String, SpanId] = {
    Either
      .cond(!string.startsWith("-"), string, "SpanId cannot be construced from signed, negative string")
      .flatMap(str =>
        Either
          .catchNonFatal(BigInt(str, radix.value))
          .bimap(_.getMessage(), fromBigInt(_, radix))
      )
  }
}
