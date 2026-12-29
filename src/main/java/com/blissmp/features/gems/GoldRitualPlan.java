package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;

/** Pure inventory planning. No item is changed until every ingredient and output slot is known. */
final class GoldRitualPlan {
    enum Kind { EMPTY, OTHER, CORE, FRAGMENT, STANDARD_GEM, GOLD, AWAKENED_GOLD }
    record Slot(Kind kind, int amount, int fragment, String gem) { }
    record Plan(int core, List<Integer> fragments, int gem, int gold, int output, String gemType) { }
    record Result(Plan plan, String error) { }
    private GoldRitualPlan() { }
    static Result create(List<Slot> slots, int held) {
        return create(slots, held, false);
    }
    static Result create(List<Slot> slots, int held, boolean droppedFragments) {
        if (held < 0 || held >= slots.size() || slots.get(held).kind() != Kind.CORE || slots.get(held).amount() < 1)
            return new Result(null, "Hold a Fragment Core in your main hand.");
        int[] fragments = {-1, -1, -1, -1, -1, -1, -1};
        int gem = -1, gold = -1;
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            if (s.amount() < 1) continue;
            if (s.kind() == Kind.FRAGMENT && s.fragment() >= 1 && s.fragment() <= 7 && fragments[s.fragment() - 1] < 0)
                fragments[s.fragment() - 1] = i;
            else if (s.kind() == Kind.STANDARD_GEM && gem < 0 && s.gem() != null && !s.gem().isBlank()) gem = i;
            else if (s.kind() == Kind.AWAKENED_GOLD) return new Result(null, "Remove Awakened Gold before starting this ritual.");
            else if (s.kind() == Kind.GOLD) {
                if (gold >= 0 || s.amount() != 1) return new Result(null, "Carry at most one unstacked ordinary Gold Gem.");
                gold = i;
            }
        }
        List<Integer> chosen = new ArrayList<>();
        if (!droppedFragments) for (int index : fragments) {
            if (index < 0) return new Result(null, "Seven different wire fragments are required.");
            chosen.add(index);
        }
        if (gem < 0) return new Result(null, "A standard gem is required for the ritual.");
        int output = gold;
        if (output < 0) {
            // The final slot is the offhand, which is not used for newly created rewards.
            for (int i = 0; i < slots.size() - 1; i++) {
                if (slots.get(i).kind() == Kind.EMPTY || ((i == held || i == gem || chosen.contains(i)) && slots.get(i).amount() == 1)) {
                    output = i; break;
                }
            }
        }
        if (output < 0) return new Result(null, "Make room in your inventory for the Gold Gem.");
        return new Result(new Plan(held, List.copyOf(chosen), gem, gold, output, slots.get(gem).gem()), null);
    }
}
