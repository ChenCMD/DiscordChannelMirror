package com.github.chencmd.discordchannelmirror

import cats.effect.Async
import cats.effect.kernel.Ref
import cats.effect.std.Dispatcher
import cats.syntax.all.*
import org.typelevel.log4cats.Logger

import scala.jdk.CollectionConverters.*

import net.dv8tion.jda.api.Permission
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent
import net.dv8tion.jda.api.events.message.MessageReceivedEvent
import net.dv8tion.jda.api.hooks.ListenerAdapter

final class MirrorListener[F[_]: {Async, Logger}](
  mirrorRules: Ref[F, Map[GuildId, Set[MirrorRule]]],
  dispatcher: Dispatcher[F]
) extends ListenerAdapter {
  override def onSlashCommandInteraction(event: SlashCommandInteractionEvent): Unit =
    (event.getName === "mirror") match {
      case true  => dispatcher.unsafeRunAndForget(handleSlashCommand(event).handleErrorWith(logCommandError(event)))
      case false => ()
    }

  override def onMessageReceived(event: MessageReceivedEvent): Unit =
    dispatcher.unsafeRunAndForget(handleMessage(event).handleErrorWith { error =>
      Logger[F].error(error)("Unexpected error while mirroring message")
    })

  private def handleSlashCommand(event: SlashCommandInteractionEvent): F[Unit] =
    (event.isFromGuild, isAdministrator(event)) match {
      case (false, _)    => reply(event, "サーバー内で実行してください。")
      case (true, false) => reply(event, "このコマンドを実行するには管理者権限が必要です。")
      case (true, true)  => event.getSubcommandName match {
          case "add"    => addRule(event)
          case "remove" => removeRule(event)
          case "list"   => listRules(event)
          case "clear"  => clearRules(event)
          case _        => reply(event, "未対応のサブコマンドです。")
        }
    }

  private def addRule(event: SlashCommandInteractionEvent): F[Unit] = withRuleFromOptions(event) { rule =>
    (rule.sourceChannelId === rule.destinationChannelId) match {
      case true  => reply(event, "送信元チャンネルと送信先チャンネルには別のチャンネルを指定してください。")
      case false => for {
          wasAdded <- mirrorRules.modify { rulesByGuild =>
            val guildId      = event.getGuild.getIdLong
            val currentRules = rulesByGuild.getOrElse(guildId, Set.empty)
            (rulesByGuild.updated(guildId, currentRules + rule), !currentRules.contains(rule))
          }
          _        <- reply(event, addRuleMessage(rule, wasAdded))
        } yield ()
    }
  }

  private def removeRule(event: SlashCommandInteractionEvent): F[Unit] = withRuleFromOptions(event) { rule =>
    for {
      wasRemoved <- mirrorRules.modify { rulesByGuild =>
        val guildId          = event.getGuild.getIdLong
        val currentRules     = rulesByGuild.getOrElse(guildId, Set.empty)
        val nextRules        = currentRules - rule
        val nextRulesByGuild = nextRules.isEmpty match {
          case true  => rulesByGuild - guildId
          case false => rulesByGuild.updated(guildId, nextRules)
        }

        (nextRulesByGuild, currentRules.contains(rule))
      }
      _          <- reply(event, removeRuleMessage(rule, wasRemoved))
    } yield ()
  }

  private def listRules(event: SlashCommandInteractionEvent): F[Unit] = for {
    rulesByGuild <- mirrorRules.get
    _            <- reply(event, listRulesMessage(rulesByGuild, event.getGuild.getIdLong))
  } yield ()

  private def clearRules(event: SlashCommandInteractionEvent): F[Unit] = for {
    removedCount <- mirrorRules.modify { rulesByGuild =>
      val guildId = event.getGuild.getIdLong
      (rulesByGuild - guildId, rulesByGuild.getOrElse(guildId, Set.empty).size)
    }
    _            <- reply(event, s"ミラー設定を $removedCount 件削除しました。")
  } yield ()

  private def handleMessage(event: MessageReceivedEvent): F[Unit] =
    (!event.isFromGuild || event.getAuthor.isBot) match {
      case true  => Async[F].unit
      case false => for {
          rulesByGuild <- mirrorRules.get
          _            <- matchingRules(event, rulesByGuild).traverse_(mirrorMessage(event))
        } yield ()
    }

  private def mirrorMessage(event: MessageReceivedEvent)(rule: MirrorRule): F[Unit] =
    Option(event.getGuild.getChannelById(classOf[GuildMessageChannel], rule.destinationChannelId)) match {
      case Some(destinationChannel) => RestActions
          .submit(destinationChannel.sendMessageEmbeds(Embeds.mirroredMessages(event).asJava))
          .void
          .handleErrorWith { error =>
            Logger[F].warn(error)(
              s"Failed to mirror message: guildId=${event.getGuild.getId}, sourceChannelId=${rule.sourceChannelId}, destinationChannelId=${rule.destinationChannelId}"
            )
          }

      case None => Logger[F].warn(
          s"Destination message channel was not found: guildId=${event.getGuild.getId}, destinationChannelId=${rule.destinationChannelId}"
        )
    }

  private def withRuleFromOptions(event: SlashCommandInteractionEvent)(run: MirrorRule => F[Unit]): F[Unit] =
    (channelIdOption(event, "source"), channelIdOption(event, "destination")).mapN(MirrorRule.apply) match {
      case Some(rule) => run(rule)
      case None       => reply(event, "送信元チャンネルと送信先チャンネルを指定してください。")
    }

  private def channelIdOption(event: SlashCommandInteractionEvent, name: String): Option[ChannelId] =
    Option(event.getOption(name)).map(_.getAsChannel.getIdLong)

  private def addRuleMessage(rule: MirrorRule, wasAdded: Boolean): String = wasAdded match {
    case true  =>
      s"ミラー設定を追加しました: ${channelMention(rule.sourceChannelId)} -> ${channelMention(rule.destinationChannelId)}"
    case false =>
      s"同じミラー設定が既に存在します: ${channelMention(rule.sourceChannelId)} -> ${channelMention(rule.destinationChannelId)}"
  }

  private def removeRuleMessage(rule: MirrorRule, wasRemoved: Boolean): String = wasRemoved match {
    case true  =>
      s"ミラー設定を削除しました: ${channelMention(rule.sourceChannelId)} -> ${channelMention(rule.destinationChannelId)}"
    case false =>
      s"指定されたミラー設定は存在しません: ${channelMention(rule.sourceChannelId)} -> ${channelMention(rule.destinationChannelId)}"
  }

  private def listRulesMessage(rulesByGuild: Map[GuildId, Set[MirrorRule]], guildId: GuildId): String = {
    val guildRules = rulesByGuild.getOrElse(guildId, Set.empty).toList.sortBy { rule =>
      (rule.sourceChannelId, rule.destinationChannelId)
    }

    guildRules.isEmpty match {
      case true  => "ミラー設定はありません。"
      case false => guildRules
          .map(rule => s"- ${channelMention(rule.sourceChannelId)} -> ${channelMention(rule.destinationChannelId)}")
          .mkString("現在のミラー設定:\n", "\n", "")
    }
  }

  private def matchingRules(
    event: MessageReceivedEvent,
    rulesByGuild: Map[GuildId, Set[MirrorRule]]
  ): List[MirrorRule] = rulesByGuild
    .getOrElse(event.getGuild.getIdLong, Set.empty)
    .filter(_.sourceChannelId === event.getChannel.getIdLong)
    .toList

  private def isAdministrator(event: SlashCommandInteractionEvent): Boolean =
    Option(event.getMember).exists(_.hasPermission(Permission.ADMINISTRATOR))

  private def reply(event: SlashCommandInteractionEvent, message: String): F[Unit] =
    RestActions.submit(event.reply(message).setEphemeral(true)).void

  private def logCommandError(event: SlashCommandInteractionEvent)(error: Throwable): F[Unit] =
    Logger[F].error(error)(s"Unexpected error while handling slash command: command=${event.getFullCommandName}") *>
      reply(event, "コマンドの実行中にエラーが発生しました。").handleErrorWith { replyError =>
        Logger[F].warn(replyError)("Failed to send slash command error response")
      }

  private def channelMention(channelId: ChannelId): String = s"<#$channelId>"
}

object MirrorListener {
  def apply[F[_]: {Async, Logger}](
    mirrorRules: Ref[F, Map[GuildId, Set[MirrorRule]]],
    dispatcher: Dispatcher[F]
  ): MirrorListener[F] = new MirrorListener(mirrorRules, dispatcher)
}
