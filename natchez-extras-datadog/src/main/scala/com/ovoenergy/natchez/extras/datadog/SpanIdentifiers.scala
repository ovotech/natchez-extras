package com.ovoenergy.natchez.extras.datadog

import java.util.UUID

import cats.effect.Sync
import cats.syntax.applicative._
import cats.syntax.apply._
import cats.syntax.flatMap._
import cats.syntax.functor._
import com.ovoenergy.natchez.extras.datadog.data.{Radix, SpanId, TraceId}
import com.ovoenergy.natchez.extras.datadog.headers.TraceHeaders._
import natchez.Kernel
import org.http4s.Headers
import org.typelevel.ci._

case class SpanIdentifiers(
  traceId: TraceId,
  spanId: SpanId,
  parentId: Option[SpanId],
  traceToken: String
)

object SpanIdentifiers {

  private def randomUUID[F[_]: Sync]: F[String] =
    Sync[F].delay(UUID.randomUUID.toString)

  def create[F[_]: Sync]: F[SpanIdentifiers] =
    (
      TraceId.random[F](Radix.Decimal),
      SpanId.random[F](Radix.Decimal),
      Sync[F].pure(None),
      randomUUID
    ).mapN(SpanIdentifiers.apply)

  /**
   * Create span identifiers that identify a new child span of the one identified by the provided ids
   * This means the parent ID will be set but a new span ID will be created
   */
  def child[F[_]: Sync](identifiers: SpanIdentifiers): F[SpanIdentifiers] =
    SpanId
      .random(Radix.Decimal)
      .map(spanId => identifiers.copy(parentId = Some(identifiers.spanId), spanId = spanId))

  private def parseTraceId(headers: Headers): Option[TraceId] =
    headers.get[`X-Trace-Id`].map(_.value)

  private def parseB3TraceId(headers: Headers): Option[TraceId] =
    headers.get[`X-B3-TraceId`].map(_.value)

  private def traceIdFrom[F[_]: Sync](headers: Headers): F[TraceId] =
    parseTraceId(headers).orElse(parseB3TraceId(headers)).fold(TraceId.random(Radix.Decimal))(_.pure)

  private def parseParentId(headers: Headers): Option[SpanId] =
    headers.get[`X-Parent-Id`].map(_.value)

  private def parseB3SpanId(headers: Headers): Option[SpanId] =
    headers.get[`X-B3-SpanId`].map(_.value)

  private def parentIdFrom(headers: Headers): Option[SpanId] =
    parseParentId(headers).orElse(parseB3SpanId(headers))

  /**
   * Build span identifiers from HTTP headers provided by a client,
   * this will always succeed even if headers are missing because
   * partial data (i.e. just a trace token) is still useful to us
   */
  def fromKernel[F[_]: Sync](rawKernel: Kernel): F[SpanIdentifiers] = {
    println(rawKernel)
    val headers = Headers(rawKernel.toHeaders.map { case (k, v) => k.toString -> v }.toSeq)
    for {
      traceId <- traceIdFrom(headers)
      parentId = parentIdFrom(headers)
      spanId     <- SpanId.random(parentId.map(_.radix).getOrElse(traceId.radix))
      traceToken <-
        headers.get(ci"x-trace-token").fold(randomUUID)(v => Sync[F].pure(v.head.value))
    } yield SpanIdentifiers(
      traceId,
      spanId,
      parentId,
      traceToken
    )
  }

  def toKernel(ids: SpanIdentifiers): Kernel =
    Kernel(
      Headers(
        `X-Trace-Id`(ids.traceId),
        `X-Parent-Id`(ids.spanId),
        `X-B3-TraceId`(ids.traceId),
        `X-B3-SpanId`(ids.spanId),
        "X-Trace-Token" -> ids.traceToken
      ).headers.map(r => r.name -> r.value).toMap
    )
}
