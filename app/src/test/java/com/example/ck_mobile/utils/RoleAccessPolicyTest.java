package com.example.ck_mobile.utils;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RoleAccessPolicyTest {

    @Test
    public void allowsMatchingCustomerRoleIgnoringCaseAndWhitespace() {
        assertTrue(RoleAccessPolicy.allows(" customer ", "CUSTOMER"));
    }

    @Test
    public void allowsMatchingOfficerRoleIgnoringCase() {
        assertTrue(RoleAccessPolicy.allows("officer", "OFFICER"));
    }

    @Test
    public void deniesCrossRoleAccess() {
        assertFalse(RoleAccessPolicy.allows("CUSTOMER", "OFFICER"));
        assertFalse(RoleAccessPolicy.allows("OFFICER", "CUSTOMER"));
    }

    @Test
    public void deniesMissingOrBlankRoles() {
        assertFalse(RoleAccessPolicy.allows(null, "CUSTOMER"));
        assertFalse(RoleAccessPolicy.allows("", "CUSTOMER"));
        assertFalse(RoleAccessPolicy.allows("CUSTOMER", null));
        assertFalse(RoleAccessPolicy.allows("CUSTOMER", "  "));
    }
}
