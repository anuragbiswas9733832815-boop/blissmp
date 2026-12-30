package com.blissmp.features.dev;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ControlRoomLimitStatusTest {
    @Test void allUnimplementedCapMessagesClearlyStateTheyAreNotEnforced() {
        for (ControlRoomLimitStatus.Kind kind : ControlRoomLimitStatus.Kind.values()) {
            assertTrue(ControlRoomLimitStatus.openNotice(kind).contains("not enforced"));
            assertTrue(ControlRoomLimitStatus.savedNotice(kind).contains("not enforced"));
            assertTrue(ControlRoomLimitStatus.broadcast(kind, "Example", "banned").contains("not enforced"));
        }
    }
}
