package com.ovoenergy.natchez.extras.datadog.data

import io.circe.Json
import io.circe.JsonNumber
import io.circe.syntax._
import munit.CatsEffectSuite
import cats.effect.IO

class UnsignedBigIntTest extends CatsEffectSuite {

  val traceId64Bit = TraceId.fromString("18446744073709551615", Radix.Decimal).toOption.get
  val spanId64Bit = SpanId.fromString("18446744073709551615", Radix.Decimal).toOption.get
  val traceId128Bit = TraceId.fromString("94506742acf92e594a4aa6b059424c91", Radix.Hex).toOption.get

  test("TraceId can be encoded as JSON, and keeps original radix") {
    assertEquals(
      TraceId.encoder(traceId64Bit),
      Json.fromJsonNumber(JsonNumber.fromDecimalStringUnsafe("18446744073709551615"))
    )
    assertEquals(TraceId.encoder(traceId128Bit), Json.fromString("94506742acf92e594a4aa6b059424c91"))
  }

  test("TraceId can be decoded from JSON, when represented as number (radix = 10)") {
    val jsonValue = BigInt("18446744073709551615").asJson
    assertEquals(TraceId.decoder.decodeJson(jsonValue), Right(traceId64Bit))
  }

  test("TraceId can be decoded from JSON, when represented as hexadecimal string (radix = 16)") {
    val jsonValue = "94506742acf92e594a4aa6b059424c91".asJson
    assertEquals(TraceId.decoder.decodeJson(jsonValue), Right(traceId128Bit))
  }

  test("TraceId can be decoded from JSON, even if it's out of the specified range") {
    val jsonValue = "94506742acf92e594a4aa6b059424c912df3".asJson
    assertEquals(
      TraceId.decoder.decodeJson(jsonValue),
      Right(TraceId.fromString("94506742acf92e594a4aa6b059424c912df3", Radix.Hex).toOption.get)
    )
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

  test("SpanId can be encoded as JSON, and keeps original radix") {
    assertEquals(
      SpanId.encoder(spanId64Bit),
      Json.fromJsonNumber(JsonNumber.fromDecimalStringUnsafe("18446744073709551615"))
    )
  }

  test("SpanId can be decoded from JSON, when represented as number (radix = 10)") {
    val jsonValue = BigInt("18446744073709551615").asJson
    assertEquals(SpanId.decoder.decodeJson(jsonValue), Right(spanId64Bit))
  }

  test("SpanId can be decoded from JSON, even if it's out of the specified range") {
    val jsonValue = "94506742acf92e594a4aa6b059424c912df3".asJson
    assertEquals(
      SpanId.decoder.decodeJson(jsonValue),
      Right(SpanId.fromString("94506742acf92e594a4aa6b059424c912df3", Radix.Hex).toOption.get)
    )
  }
}
