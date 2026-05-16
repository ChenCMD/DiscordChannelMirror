package com.github.chencmd.discordchannelmirror

type GuildId = Long

type ChannelId = Long

final case class MirrorRule(sourceChannelId: ChannelId, destinationChannelId: ChannelId)
