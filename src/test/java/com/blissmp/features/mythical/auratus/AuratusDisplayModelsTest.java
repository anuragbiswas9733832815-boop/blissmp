package com.blissmp.features.mythical.auratus;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AuratusDisplayModelsTest {
    @Test void updatedShieldModelsAreRecognizedDirectly() {
        assertEquals(6, AuratusDisplayModels.modelData(6));
        assertEquals(5, AuratusDisplayModels.modelData(5));
        assertTrue(AuratusDisplayModels.isShield(AuratusDisplayModels.modelData(6)));
        assertTrue(AuratusDisplayModels.isShield(AuratusDisplayModels.modelData(5)));
    }

    @Test void oldDisplayIdsKeepTheirMappings() {
        assertEquals(4, AuratusDisplayModels.modelData(12345));
        assertEquals(6, AuratusDisplayModels.modelData(12346));
        assertEquals(5, AuratusDisplayModels.modelData(12347));
        assertEquals(3, AuratusDisplayModels.modelData(12348));
        assertEquals(2, AuratusDisplayModels.modelData(12349));
        assertEquals(0, AuratusDisplayModels.modelData(-1));
        assertFalse(AuratusDisplayModels.isShield(AuratusDisplayModels.modelData(12349)));
    }
}
