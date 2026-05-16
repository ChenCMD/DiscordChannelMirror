package com.github.chencmd.discordchannelmirror

import cats.effect.Async
import cats.effect.Resource
import cats.syntax.all.*
import org.typelevel.log4cats.Logger

import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.JDABuilder
import net.dv8tion.jda.api.hooks.ListenerAdapter
import net.dv8tion.jda.api.requests.GatewayIntent

object DiscordBot {
  def resource[F[_]: {Async, Logger}](token: String, listener: ListenerAdapter): Resource[F, JDA] =
    Resource.make(acquire(token, listener))(release)

  private def acquire[F[_]: {Async, Logger}](token: String, listener: ListenerAdapter): F[JDA] = for {
    _        <- Logger[F].info("Starting Discord Channel Mirror...")
    jda      <- Async[F].delay {
      JDABuilder
        .createDefault(token)
        .enableIntents(GatewayIntent.GUILD_MESSAGES, GatewayIntent.MESSAGE_CONTENT)
        .addEventListeners(listener)
        .build()
    }
    readyJda <- Async[F].blocking(jda.awaitReady())
    _        <- SlashCommands.registerGuildCommands(readyJda)
    _        <- Logger[F].info("Discord Channel Mirror is ready")
  } yield readyJda

  private def release[F[_]: {Async, Logger}](jda: JDA): F[Unit] = for {
    _ <- Logger[F].info("Shutting down Discord Channel Mirror...")
    _ <- Async[F].delay(jda.shutdown())
  } yield ()
}
