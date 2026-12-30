package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HereticItemModelTest {
    @Test void updatedStyleUsesTheUpdatedNumericModel() {
        assertEquals(20, HereticItemModel.numericModel("updated"));
        assertEquals(20, HereticItemModel.numericModel(" UPDATED "));
    }
    @Test void legacyAndUnknownValuesKeepTheExistingStringOnlyTemplate() {
        assertNull(HereticItemModel.numericModel("legacy"));
        assertNull(HereticItemModel.numericModel("other"));
        assertNull(HereticItemModel.numericModel(null));
    }
}
