package com.github.chencmd.discordchannelmirror

import cats.effect.IO
import cats.effect.IOApp
import cats.effect.kernel.Ref
import cats.effect.std.Dispatcher
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger

object Main extends IOApp.Simple {
  def run: IO[Unit] = Dispatcher.parallel[IO].use { dispatcher =>
    Slf4jLogger.create[IO].flatMap { logger =>
      given Logger[IO] = logger

      for {
        token       <- BotToken.load[IO]
        mirrorRules <- Ref.of[IO, Map[GuildId, Set[MirrorRule]]](Map.empty)
        _           <- DiscordBot.resource[IO](token, MirrorListener[IO](mirrorRules, dispatcher)).use(_ => IO.never)
      } yield ()
    }
  }
}
