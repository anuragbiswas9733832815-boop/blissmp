package com.blissmp.features.events;

import java.util.List;

/** Updated revival display model IDs and offsets from the Gems location. */
final class RevivalShardModels {
    record Shard(String gem, int x, int z, int model, String team) { }
    static final List<Shard> PLAN = List.of(
            new Shard("puff", 0, 6, 6, null),
            new Shard("flux", 6, 0, 16, "-team-light-blue"),
            new Shard("astra", 0, -6, 14, "-team-purple"),
            new Shard("strength", -4, 4, 10, "-team-red"),
            new Shard("life", 4, 4, 4, "-team-light-purple"),
            new Shard("speed", -4, -4, 8, "-team-yellow"),
            new Shard("fire", 4, -4, 2, "-team-gold"),
            new Shard("wealth", -6, 0, 12, "-team-lime"));
    private RevivalShardModels() { }
}
