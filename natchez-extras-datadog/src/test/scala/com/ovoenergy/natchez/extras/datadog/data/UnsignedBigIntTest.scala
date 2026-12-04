package com.ovoenergy.natchez.extras.datadog.data

import cats.effect.IO
import munit.CatsEffectSuite

class UnsignedBigIntTest extends CatsEffectSuite {
  val traceId64Bit = TraceId.fromString("18446744073709551615", Radix.Decimal).toOption.get
  val spanId64Bit = SpanId.fromString("18446744073709551615", Radix.Decimal).toOption.get
  val traceId128Bit = TraceId.fromString("94506742acf92e594a4aa6b059424c91", Radix.Hex).toOption.get

  test("TraceId can be constructed from negative BigInt, it's treated as an unsigned byte sequence") {
    assertEquals(
      TraceId.fromBigInt(BigInt(-100), Radix.Decimal),
      TraceId(BigInt(Array[Byte](0, -100)), Radix.Decimal)
    )
  }

  test("TraceId cannot be constructed from the string representation of a negative number") {
    assertEquals(
      TraceId.fromString("-1233", Radix.Decimal),
      Left("TraceId cannot be construced from signed, negative string")
    )
  }

  test("TraceId can be split into lower and upper 64 bit parts") {
    val lower = traceId128Bit.toLower64Bit
    val upper = traceId128Bit.toUpper64Bit

    assertEquals(lower.value, BigInt("4a4aa6b059424c91", 16))
    assertEquals(upper.value, BigInt("94506742acf92e59", 16))

    val reconstructed = BigInt(1, upper.value.toByteArray ++ lower.value.toByteArray)
    assertEquals(reconstructed, traceId128Bit.value)
  }

  test("64 bit trace id, gets left padded when represented as hex string") {
    assertEquals(traceId64Bit.toUnsignedHexString, "0000000000000000ffffffffffffffff")
  }

  test("Random traceId is 128 bit, but backwards compatible when truncated") {
    val program =
      for {
        traceId <- TraceId.random[IO](Radix.Hex)
      } yield assertEquals(
        traceId,
        TraceId.fromString(traceId.toUnsignedHexString.substring(16), Radix.Hex).toOption.get
      )
    assertIO(
      obtained = program,
      returns = ()
    )
  }

  test("SpanId can be constructed from negative BigInt, it's treated as an unsigned byte sequence") {
    assertEquals(
      SpanId.fromBigInt(BigInt(-100), Radix.Decimal),
      SpanId(BigInt(Array[Byte](0, -100)), Radix.Decimal)
    )
  }

  test("SpanId cannot be constructed from the string representation of a negative number") {
    assertEquals(
      SpanId.fromString("-1233", Radix.Decimal),
      Left("SpanId cannot be construced from signed, negative string")
    )
  }

  test("SpanId can be split into lower 64 bit part") {
    assertEquals(
      spanId64Bit.value,
      spanId64Bit.toLower64Bit.value
    )
  }
}
