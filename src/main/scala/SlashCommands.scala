package com.github.chencmd.discordchannelmirror

import cats.effect.Async
import cats.syntax.all.*
import org.typelevel.log4cats.Logger

import scala.jdk.CollectionConverters.*

import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.Permission
import net.dv8tion.jda.api.entities.channel.ChannelType
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions
import net.dv8tion.jda.api.interactions.commands.OptionType
import net.dv8tion.jda.api.interactions.commands.build.Commands
import net.dv8tion.jda.api.interactions.commands.build.OptionData
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData

object SlashCommands {
  def registerGuildCommands[F[_]: {Async, Logger}](jda: JDA): F[Unit] = jda.getGuilds.asScala.toList.traverse_ {
    guild =>
      for {
        _ <- RestActions.submit(guild.updateCommands().addCommands(mirrorCommand))
        _ <- Logger[F].info(s"Registered guild commands: guildId=${guild.getId}")
      } yield ()
  }

  private def mirrorCommand: SlashCommandData = Commands
    .slash("mirror", "チャンネルミラー設定を管理します")
    .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR))
    .addSubcommands(
      SubcommandData("add", "ミラー設定を追加します")
        .addOptions(channelOption("source", "送信元チャンネル"))
        .addOptions(channelOption("destination", "送信先チャンネル")),
      SubcommandData("remove", "ミラー設定を削除します")
        .addOptions(channelOption("source", "送信元チャンネル"))
        .addOptions(channelOption("destination", "送信先チャンネル")),
      SubcommandData("list", "現在のミラー設定を表示します"),
      SubcommandData("clear", "現在のサーバーのミラー設定をすべて削除します")
    )

  private def channelOption(name: String, description: String): OptionData =
    OptionData(OptionType.CHANNEL, name, description, true)
      .setChannelTypes(
        ChannelType.TEXT,
        ChannelType.GUILD_PUBLIC_THREAD,
        ChannelType.GUILD_PRIVATE_THREAD,
        ChannelType.GUILD_NEWS_THREAD
      )
}
