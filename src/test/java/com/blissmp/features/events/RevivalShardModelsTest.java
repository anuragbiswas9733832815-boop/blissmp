package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

class RevivalShardModelsTest {
    @Test void sourceModelNumbersAndPositionsAreUnique() {
        var plan = RevivalShardModels.PLAN;
        assertEquals(8, plan.size());
        assertEquals(Map.of("puff", 6, "flux", 16, "astra", 14, "strength", 10,
                        "life", 4, "speed", 8, "fire", 2, "wealth", 12),
                plan.stream().collect(Collectors.toMap(RevivalShardModels.Shard::gem, RevivalShardModels.Shard::model)));
        assertEquals(8, plan.stream().map(p -> p.x() + "," + p.z()).distinct().count());
        var puff = plan.stream().filter(p -> p.gem().equals("puff")).findFirst().orElseThrow();
        assertEquals(0, puff.x()); assertEquals(6, puff.z()); assertNull(puff.team());
        var fire = plan.stream().filter(p -> p.gem().equals("fire")).findFirst().orElseThrow();
        assertEquals(4, fire.x()); assertEquals(-4, fire.z()); assertEquals("-team-gold", fire.team());
    }
}
