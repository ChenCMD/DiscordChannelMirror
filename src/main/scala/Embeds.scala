package com.github.chencmd.discordchannelmirror

import scala.jdk.CollectionConverters.*

import net.dv8tion.jda.api.EmbedBuilder
import net.dv8tion.jda.api.entities.Message
import net.dv8tion.jda.api.entities.Message.Attachment
import net.dv8tion.jda.api.entities.MessageEmbed
import net.dv8tion.jda.api.events.message.MessageReceivedEvent

object Embeds {
  private val ReplySummaryMaxLength = 100
  private val MaxEmbeds             = 10

  def mirroredMessages(event: MessageReceivedEvent): List[MessageEmbed] = {
    val message     = event.getMessage
    val member      = Option(event.getMember)
    val displayName = member.map(_.getEffectiveName).getOrElse(event.getAuthor.getName)
    val avatarUrl   = member.map(_.getEffectiveAvatarUrl).getOrElse(event.getAuthor.getEffectiveAvatarUrl)
    val attachments = message.getAttachments.asScala.toList
    val images      = attachments.filter(_.isImage).take(MaxEmbeds)
    val description = mirrorDescription(message.getContentDisplay, attachments.diff(images))
    val firstEmbed  = EmbedBuilder()
      .setAuthor(displayName, null, avatarUrl)
      .setDescription(mirroredDescription(message, description).orNull)
      .setTimestamp(message.getTimeCreated)

    images.headOption.foreach { attachment =>
      firstEmbed.setImage(attachment.getUrl)
    }

    firstEmbed.build() :: images.drop(1).map(imageEmbed)
  }

  private def mirrorDescription(content: String, attachments: List[Attachment]): Option[String] = {
    val trimmedContent      = content.trim
    val attachmentSummaries = attachmentDescriptions(attachments)

    (trimmedContent.nonEmpty, attachmentSummaries.nonEmpty) match {
      case (true, true)   => Some((trimmedContent :: attachmentSummaries).mkString("\n"))
      case (true, false)  => Some(trimmedContent)
      case (false, true)  => Some(attachmentSummaries.mkString("\n"))
      case (false, false) => None
    }
  }

  private def mirroredDescription(message: Message, description: Option[String]): Option[String] =
    (replySummary(message), description) match {
      case (Some(summary), Some(body)) => Some(s"$summary\n\n$body")
      case (Some(summary), None)       => Some(summary)
      case (None, Some(body))          => Some(body)
      case (None, None)                => None
    }

  private def replySummary(message: Message): Option[String] =
    Option(message.getReferencedMessage).map { referencedMessage =>
      val authorName  = Option(referencedMessage.getMember)
        .map(_.getEffectiveName)
        .getOrElse(referencedMessage.getAuthor.getName)
      val attachments = referencedMessage.getAttachments.asScala.toList
      val summary     = mirrorDescription(referencedMessage.getContentDisplay, attachments)
        .map(truncate(_, ReplySummaryMaxLength))
        .getOrElse("[本文なし]")

      s"-# ┏━━ ◯ $authorName $summary"
    }

  private def attachmentDescriptions(attachments: List[Attachment]): List[String] = attachments.map { attachment =>
    s"[添付ファイル: ${escapeMarkdownLabel(attachment.getFileName)}](${attachment.getUrl})"
  }

  private def imageEmbed(attachment: Attachment): MessageEmbed = EmbedBuilder()
    .setImage(attachment.getUrl)
    .build()

  private def escapeMarkdownLabel(value: String): String = value
    .replace("\\", "\\\\")
    .replace("[", "\\[")
    .replace("]", "\\]")

  private def truncate(value: String, maxLength: Int): String = (value.length <= maxLength) match {
    case true  => value
    case false => s"${value.take(maxLength)}..."
  }
}
