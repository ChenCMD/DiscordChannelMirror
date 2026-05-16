package com.github.chencmd.discordchannelmirror

import cats.effect.Async

object BotToken {
  def load[F[_]: Async]: F[String] = Async[F].fromOption(
    sys.env.get("DISCORD_BOT_TOKEN").filter(_.nonEmpty),
    new IllegalStateException("DISCORD_BOT_TOKEN environment variable is required")
  )
}
