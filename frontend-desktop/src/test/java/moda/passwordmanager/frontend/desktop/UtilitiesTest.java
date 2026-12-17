package moda.passwordmanager.frontend.desktop;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UtilitiesTest {

    private static final String TEST_EMAIL_ADDRESS = "email@example.com";
    private static final String TEST_WRONG_EMAIL_ADDRESS = "email@example.";
    private static final String TEST_WRONG_EMAIL_ADDRESS_2 = "email@.com";
    private static final String TEST_WRONG_EMAIL_ADDRESS_3 = "@example.com";

    /**
     * Ensure that the check master password checks for the right conditions
     */
    @Test
    void checkMasterPassword(){
        assertFalse(Utilities.checkMasterPassword(new char[0]));
        assertTrue(Utilities.checkMasterPassword(new char[1]));
    }

    /**
     * Ensure that the RegEx works properly to check an email address
     */
    @Test
    void checkEmailAddress(){
        assertTrue(Utilities.checkEmailAddress(TEST_EMAIL_ADDRESS));
        assertFalse(Utilities.checkEmailAddress(TEST_WRONG_EMAIL_ADDRESS));
        assertFalse(Utilities.checkEmailAddress(TEST_WRONG_EMAIL_ADDRESS_2));
        assertFalse(Utilities.checkEmailAddress(TEST_WRONG_EMAIL_ADDRESS_3));
    }
}
