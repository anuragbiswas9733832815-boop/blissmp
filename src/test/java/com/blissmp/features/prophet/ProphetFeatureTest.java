package com.blissmp.features.prophet;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProphetFeatureTest {
    @Test
    void basisUsesSkriptDegreesAndIsOrthonormal() {
        Vector[] b = ProphetFeature.basis(0, 0);
        assertEquals(-1.0, b[0].getX(), 0.000001);
        assertEquals(1.0, b[1].getY(), 0.000001);
        assertEquals(1.0, b[2].getZ(), 0.000001);
        Vector[] rotated = ProphetFeature.basis(47, -35);
        for (Vector v : rotated) assertEquals(1.0, v.length(), 0.000001);
        assertEquals(0.0, rotated[0].dot(rotated[1]), 0.000001);
        assertEquals(0.0, rotated[1].dot(rotated[2]), 0.000001);
        assertEquals(0.0, rotated[0].dot(rotated[2]), 0.000001);
    }

    @Test
    void wispBasisMatchesSourceAxesAtCardinalYawAndPitch() {
        Vector[] east = ProphetFeature.basis(90, 0);
        assertEquals(0.0, east[0].getX(), 1e-9);
        assertEquals(-1.0, east[0].getZ(), 1e-9);
        assertEquals(-1.0, east[2].getX(), 1e-9);
        Vector[] down = ProphetFeature.basis(0, 90);
        assertEquals(0.0, down[1].getY(), 1e-9);
        assertEquals(1.0, down[1].getZ(), 1e-9);
        assertEquals(-1.0, down[2].getY(), 1e-9);
    }

    @Test
    void dialogueUsesLiteralUnicodeRatherThanParsingUserMarkup() {
        int[] input = "Hi <red>🔮".codePoints().toArray();
        ComponentAssert.assertPlain("Hi <red>🔮", ProphetFeature.gradient(input, input.length));
        ComponentAssert.assertPlain("Hi", ProphetFeature.gradient(input, 2));
    }

    private static final class ComponentAssert {
        static void assertPlain(String expected, net.kyori.adventure.text.Component component) {
            assertEquals(expected, PlainTextComponentSerializer.plainText().serialize(component));
        }
    }
}
