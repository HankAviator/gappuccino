package io.github.hankaviator.phoset;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class ReviewAvailabilityTest {
    @Test public void usesOnlyDefinitiveAvailabilityForTheRequestedAccount() {
        assertEquals(1, ReviewAvailability.chipVisibility(3, "LoaderResult{accountId=3, availability=YES}"));
        assertEquals(2, ReviewAvailability.chipVisibility(3, "LoaderResult{accountId=3, availability=NO}"));
        assertEquals(0, ReviewAvailability.chipVisibility(3, "LoaderResult{accountId=3, availability=UNKNOWN}"));
        assertEquals(0, ReviewAvailability.chipVisibility(3, "LoaderResult{accountId=31, availability=YES}"));
        assertEquals(0, ReviewAvailability.chipVisibility(-1, "LoaderResult{accountId=-1, availability=YES}"));
        assertEquals(0, ReviewAvailability.chipVisibility(3, "YES"));
    }
}
