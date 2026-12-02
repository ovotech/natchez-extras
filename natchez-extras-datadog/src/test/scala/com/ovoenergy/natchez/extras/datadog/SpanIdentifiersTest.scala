package com.ovoenergy.natchez.extras.datadog

import cats.effect.IO
import com.ovoenergy.natchez.extras.datadog.SpanIdentifiers._
import com.ovoenergy.natchez.extras.datadog.data.{SpanId, TraceId}
import munit.CatsEffectSuite
import natchez.Kernel
import org.typelevel.ci._
import com.ovoenergy.natchez.extras.datadog.data.Radix

class SpanIdentifiersTest extends CatsEffectSuite {

  test("Span identifiers should set IDs correctly when creating child IDs") {
    for {
      parent <- SpanIdentifiers.create[IO]
      child  <- SpanIdentifiers.child[IO](parent)
    } yield {
      assertEquals(parent.parentId, None)
      assertEquals(child.traceId, parent.traceId)
      assertEquals(child.parentId, Some(parent.spanId))
      assertNotEquals(child.spanId, parent.spanId)
    }
  }

  test("Span identifiers should convert to and from a kernel losslessly") {
    for {
      original <- create[IO]
      kernel   <- fromKernel[IO](SpanIdentifiers.toKernel(original))
    } yield {
      assertEquals(kernel.traceId, original.traceId)
      assertEquals(kernel.traceToken, original.traceToken)
      assertEquals(kernel.parentId, Some(original.spanId))
    }
  }

  test("fromKernel should succeed in converting from a kernel even if info is missing") {
    assertIOBoolean(fromKernel[IO](Kernel(Map.empty)).attempt.map(_.isRight)) *>
    assertIO(fromKernel[IO](Kernel(Map(ci"X-Trace-Token" -> "foo"))).map(_.traceToken), "foo")
  }

  test("fromKernel should ignore header case when extracting info") {
    assertIO(fromKernel[IO](Kernel(Map(ci"x-TRACe-tokeN" -> "foo"))).map(_.traceToken), "foo")
  }

  test("toKernel should output hex-encoded B3 Trace IDs alongside decimal encoded Datadog IDs") {
    for {
      ids       <- SpanIdentifiers.create[IO].map(SpanIdentifiers.toKernel)
      ddTraceId <- IO.fromOption(ids.toHeaders.get(ci"X-Trace-Id"))(new Exception("Missing X-Trace-Id"))
      b3TraceId <- IO.fromOption(ids.toHeaders.get(ci"X-B3-TraceId"))(new Exception("Missing X-B3-TraceId"))
    } yield {
      val ddUBigInt = TraceId.fromString(ddTraceId, Radix.Decimal).map(_.bigInt)
      val b3UBigInt = TraceId.fromString(b3TraceId, Radix.Hex).map(_.bigInt)
      assertEquals(ddUBigInt, b3UBigInt)
    }
  }

  test("toKernel should output hex-encoded B3 Span IDs alongside decimal encoded Datadog Parent IDs") {
    for {
      ids      <- SpanIdentifiers.create[IO].map(SpanIdentifiers.toKernel)
      ddSpanId <- IO.fromOption(ids.toHeaders.get(ci"X-Parent-Id"))(new Exception("Missing X-Parent-Id"))
      b3SpanId <- IO.fromOption(ids.toHeaders.get(ci"X-B3-SpanId"))(new Exception("Missing X-B3-SpanId"))
    } yield {
      val ddUBigInt = SpanId.fromString(ddSpanId, Radix.Decimal).map(_.bigInt)
      val b3UBigInt = SpanId.fromString(b3SpanId, Radix.Hex).map(_.bigInt)
      assertEquals(ddUBigInt, b3UBigInt)
    }
  }
}
