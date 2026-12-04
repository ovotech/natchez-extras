package com.ovoenergy.natchez.extras.datadog

import cats.Applicative
import cats.effect.Clock
import cats.effect.kernel.Resource.ExitCase
import cats.syntax.apply._
import com.ovoenergy.natchez.extras.datadog.DatadogTags.{forThrowable, SpanType}
import com.ovoenergy.natchez.extras.datadog.data.UnsignedBigInt
import io.circe.Encoder.encodeString
import io.circe.{Decoder, Encoder}
import natchez.TraceValue
import natchez.TraceValue.StringValue

/**
 * This is the type we need to send to the Datadog agent
 * to submit traces. Turning a span into one of these involves some trickery
 * with tags, hence this being its own file now
 */
case class SubmittableSpan(
  traceId: UnsignedBigInt.Lower64Bit,
  spanId: UnsignedBigInt.Lower64Bit,
  name: String,
  service: String,
  resource: String,
  `type`: Option[SpanType],
  start: Long,
  duration: Long,
  parentId: Option[UnsignedBigInt.Lower64Bit],
  error: Option[Int],
  meta: Map[String, String],
  metrics: Map[String, Double]
)

object SubmittableSpan {

  implicit val encodeSpanType: Encoder[SpanType] =
    encodeString.contramap(_.toString.toLowerCase)

  implicit val decodespanType: Decoder[Option[SpanType]] =
    Decoder[Option[String]].map(_.flatMap(s => inferSpanType(Map("span.type" -> s))))

  implicit val encode: Encoder[SubmittableSpan] =
    Encoder.forProduct12(
      "trace_id",
      "span_id",
      "name",
      "service",
      "resource",
      "type",
      "start",
      "duration",
      "parent_id",
      "error",
      "meta",
      "metrics"
    )(s =>
      (
        s.traceId,
        s.spanId,
        s.name,
        s.service,
        s.resource,
        s.`type`,
        s.start,
        s.duration,
        s.parentId,
        s.error,
        s.meta,
        s.metrics
      )
    )

  implicit val decode: Decoder[SubmittableSpan] =
    Decoder.forProduct12(
      "trace_id",
      "span_id",
      "name",
      "service",
      "resource",
      "type",
      "start",
      "duration",
      "parent_id",
      "error",
      "meta",
      "metrics"
    )(SubmittableSpan.apply)

  /**
   * It is very difficult to find any docs on this other than this fun Github issue by fommil
   * https://github.com/DataDog/datadog-agent/issues/3031 but setting this magic metric to 2
   * means the Datadog Agent should always keep all our traces.
   */
  private val spanMetrics: Map[String, Double] =
    Map("_sampling_priority_v1" -> 2.0d)

  /**
   * Datadog docs: "Set this [error] value to 1 to indicate if an error occurred"
   */
  private def isError(exitCase: ExitCase): Boolean =
    exitCase match {
      case ExitCase.Succeeded  => false
      case ExitCase.Errored(_) => true
      case ExitCase.Canceled   => false
    }

  /**
   * Create some Datadog tags from an exit case,
   * i.e. if the span failed include exception details
   */
  private def exitTags(exitCase: ExitCase): Map[String, String] =
    exitCase match {
      case ExitCase.Errored(e) => forThrowable(e).view.mapValues(_.value.toString).toMap
      case _                   => Map.empty
    }

  /**
   * Sadly the only API we have to set span type is through tags
   * so we just have to guess if the user tried to set it
   */
  private def inferSpanType(tags: Map[String, TraceValue]): Option[SpanType] =
    tags.collectFirst {
      case ("span.type", StringValue("cache")) => SpanType.Cache
      case ("span.type", StringValue("web"))   => SpanType.Web
      case ("span.type", StringValue("db"))    => SpanType.Db
    }

  /**
   * Turn the Natchez tags into DataDog metadata.
   * We filter out the magic span.type tag and add a trace token + error info
   */
  private def transformTags(
    tags: Map[String, TraceValue],
    exitCase: ExitCase,
    traceToken: String
  ): Map[String, String] =
    exitTags(exitCase) ++
      tags.view
        .mapValues(_.value.toString)
        .filterKeys(_ != "span.type")
        .toMap
        .updated("traceToken", traceToken)

  private def hasErrorMessageInMeta(meta: Map[String, String]): Boolean =
    meta.keys.exists(key => key == "error.message" || key == "error.msg")

  /**
   * Given an open DatadogSpan and an exit case to indicate whether the span succeeded
   * Create a submittable span we can pass through to the DataDog agent API
   */
  def fromSpan[F[_]: Applicative: Clock](
    span: DatadogSpan[F],
    exitCase: ExitCase
  ): F[SubmittableSpan] =
    (
      span.meta.get,
      span.ids.get,
      Clock[F].realTime
    ).mapN { case (meta, ids, end) =>
      val traceIdUpper64Bit = ids.traceId.toUpper64Bit
      val transformedMeta =
        transformTags(meta, exitCase, ids.traceToken) ++
          Option
            .when(traceIdUpper64Bit.value != 0)(
              "_dd.p.tid" -> traceIdUpper64Bit.value.toString(10)
            )
            .toList
            .toMap

      SubmittableSpan(
        traceId = ids.traceId.toLower64Bit,
        spanId = ids.spanId.toLower64Bit,
        name = span.names.name,
        service = span.names.service,
        resource = span.names.resource,
        start = span.start,
        duration = end.toNanos - span.start,
        parentId = ids.parentId.map(_.toLower64Bit),
        error = Option.when(isError(exitCase) || hasErrorMessageInMeta(transformedMeta))(1),
        `type` = inferSpanType(meta),
        metrics = ids.parentId.fold(spanMetrics)(_ => Map.empty),
        meta = transformedMeta
      )
    }
}
