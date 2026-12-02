package com.ovoenergy.natchez.extras.datadog.headers

import cats.syntax.invariant._
import HeaderInstances._
import org.typelevel.ci._
import com.ovoenergy.natchez.extras.datadog.data.SpanId
import com.ovoenergy.natchez.extras.datadog.data.TraceId
import com.ovoenergy.natchez.extras.datadog.data.Radix

/**
 * Here we explicitly model each of the headers we use to propagate traces,
 * just to make it clearer exactly what we expect format-wise
 */
object TraceHeaders {

  case class `X-Trace-Id`(value: TraceId)

  object `X-Trace-Id` {
    implicit val header: SingleHeader[`X-Trace-Id`] =
      traceId(ci"X-Trace-Id", radix = Radix.Decimal).imap(`X-Trace-Id`.apply)(_.value)
  }

  case class `X-Parent-Id`(value: SpanId)

  object `X-Parent-Id` {
    implicit val header: SingleHeader[`X-Parent-Id`] =
      spanId(ci"X-Parent-Id", radix = Radix.Decimal).imap(`X-Parent-Id`.apply)(_.value)
  }

  case class `X-B3-SpanId`(value: SpanId)

  object `X-B3-SpanId` {
    implicit val header: SingleHeader[`X-B3-SpanId`] =
      spanId(ci"X-B3-SpanId", radix = Radix.Hex).imap(`X-B3-SpanId`.apply)(_.value)
  }

  case class `X-B3-TraceId`(value: TraceId)

  object `X-B3-TraceId` {
    implicit val header: SingleHeader[`X-B3-TraceId`] =
      traceId(ci"X-B3-TraceId", radix = Radix.Hex).imap(`X-B3-TraceId`.apply)(_.value)
  }
}
