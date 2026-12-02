package com.ovoenergy.natchez.extras.datadog.data

import cats.syntax.either._
import scala.util.Random
import cats.effect.Sync
import io.circe.Decoder
import io.circe.Encoder
import io.circe.HCursor
import io.circe.DecodingFailure
import io.circe.Json

sealed trait UnsignedBigInt {
  def bigInt: BigInt
  def radix: Radix
  protected def maxBitLength: Short

  def toUnsignedBigInt: BigInt =
    BigInt(1, bigInt.toByteArray)

  def toUnsignedString: String =
    toUnsignedBigInt.toString(10)

  def toUnsignedHexString: String =
    // When represented as hexadecimal string, 2 characters are needed for every byte
    toUnsignedBigInt.toString(16).reverse.padTo(maxBitLength / 8 * 2, '0').reverse
}

object UnsignedBigInt {
  def decoder[T <: UnsignedBigInt](
    makeT: (BigInt, Radix) => T,
    fromString: (String, Radix) => Either[String, T]
  ): Decoder[T] =
    new Decoder[T] {
      override def apply(c: HCursor): Decoder.Result[T] =
        c.as[BigInt]
          .map(makeT(_, Radix.Decimal))
          .orElse(c.as[String].flatMap(fromString(_, Radix.Hex).leftMap(DecodingFailure(_, c.history))))
    }

  def encoder[T <: UnsignedBigInt]: Encoder[T] =
    new Encoder[T] {
      override def apply(a: T): Json =
        a.radix match {
          case Radix.Decimal => Encoder.encodeBigInt.apply(a.toUnsignedBigInt)
          case Radix.Hex     => Json.fromString(a.toUnsignedHexString)
        }
    }
}

sealed abstract class Radix(val value: Int) {}

object Radix {
  case object Decimal extends Radix(10)
  case object Hex extends Radix(16)
}

case class TraceId(bigInt: BigInt, radix: Radix) extends UnsignedBigInt {
  protected override def maxBitLength: Short = 128
}

object TraceId {
  def random[F[_]: Sync](radix: Radix): F[TraceId] =
    Sync[F].delay {
      val bytes =
        // DataDog trace ids can be represented as 128 bit integer values,
        // but here a 64 bit integer is generated to keep backward compatibility,
        // and then tha value gets padded
        // https://docs.datadoghq.com/opentelemetry/reference/trace_ids/
        BigInt(64, Random).toByteArray
      TraceId(BigInt(1, bytes), radix)
    }

  def fromString(string: String, radix: Radix): Either[String, TraceId] = {
    Either
      .catchNonFatal(BigInt(string, radix.value))
      .bimap(_.getMessage(), apply(_, radix))
  }

  implicit val decoder: Decoder[TraceId] = UnsignedBigInt.decoder(apply, fromString)
  implicit val encoder: Encoder[TraceId] = UnsignedBigInt.encoder
}

case class SpanId(val bigInt: BigInt, radix: Radix) extends UnsignedBigInt {
  protected override def maxBitLength: Short = 128
}

object SpanId {
  def random[F[_]: Sync](radix: Radix): F[SpanId] =
    Sync[F].delay(SpanId(BigInt(64, Random), radix))

  def fromString(string: String, radix: Radix): Either[String, SpanId] = {
    Either
      .catchNonFatal(BigInt(string, radix.value))
      .bimap(_.getMessage(), apply(_, radix))
  }

  implicit val decoder: Decoder[SpanId] = UnsignedBigInt.decoder(apply, fromString)
  implicit val encoder: Encoder[SpanId] = UnsignedBigInt.encoder
}
