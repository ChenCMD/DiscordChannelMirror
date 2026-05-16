package com.github.chencmd.discordchannelmirror

import cats.effect.Async

import net.dv8tion.jda.api.requests.RestAction

object RestActions {
  def submit[F[_]: Async, A](restAction: RestAction[A]): F[A] = Async[F].async_[A] { callback =>
    restAction.queue(
      success => callback(Right(success)),
      failure => callback(Left(failure))
    )
  }
}
