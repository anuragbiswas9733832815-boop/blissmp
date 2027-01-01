import unittest

from audit_item_models import energy_bottle_loops


SOURCE = '''
loop 61 times:
    set {_idx} to loop-iteration
    subtract 1 from {_idx}
    set {-energyitem::none::%{_idx}%} to nautilus shell with custom model data 300 named "Bottle"
'''
JAVA = '''
for (int idx = 0; idx <= 60; idx++) {
    Vars.setTemp("energyitem::none::" + idx, ItemBuilder.of(Material.NAUTILUS_SHELL)
            .customModelData(300).build());
}
'''


class EnergyBottleAuditTest(unittest.TestCase):
    def test_matching_source_and_java_range_material_and_model(self):
        script, java = energy_bottle_loops(SOURCE, JAVA)
        self.assertEqual((0, 60, "NAUTILUS_SHELL", 300), script)
        self.assertEqual(script, java)

    def test_range_material_and_model_mismatches_are_detectable(self):
        for replacement in (JAVA.replace("<= 60", "<= 59"),
                            JAVA.replace("NAUTILUS_SHELL", "PAPER"),
                            JAVA.replace("customModelData(300)", "customModelData(301)")):
            script, java = energy_bottle_loops(SOURCE, replacement)
            self.assertNotEqual(script, java)

    def test_unrecognized_or_empty_loop_is_not_claimed_as_a_match(self):
        self.assertIsNone(energy_bottle_loops(SOURCE.replace("subtract 1", "subtract 2"), JAVA))
        self.assertIsNone(energy_bottle_loops(SOURCE, JAVA.replace("idx <= 60", "idx < 61")))
        self.assertIsNone(energy_bottle_loops(SOURCE.replace("loop 61", "loop 0"), JAVA))


if __name__ == "__main__":
    unittest.main()
