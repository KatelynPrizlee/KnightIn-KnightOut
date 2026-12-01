package com.example.knightinknightout;

import com.example.knightinknightout.models.User;
import com.example.knightinknightout.repositories.UserRepository;
import com.google.firebase.Timestamp;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class AccountLogicTest {

    @Test
    public void isUcfEmail_acceptsEligibleDomains() {
        assertTrue(UserRepository.isUcfEmail("student@ucf.edu"));
        assertTrue(UserRepository.isUcfEmail("  Knight@KNIGHTS.UCF.EDU "));
        assertFalse(UserRepository.isUcfEmail("user@gmail.com"));
        assertFalse(UserRepository.isUcfEmail("user@fakeucf.edu"));
        assertFalse(UserRepository.isUcfEmail(""));
        assertFalse(UserRepository.isUcfEmail(null));
    }

    @Test
    public void userModel_initializesSafeDefaultsAndFullName() {
        User emptyUser = new User();
        assertNotNull(emptyUser.getInterests());
        emptyUser.setInterests(null);
        assertNotNull(emptyUser.getInterests());

        User user = new User("uid-1", "Jane", "Doe", "jDoe", "", Timestamp.now());
        assertEquals("Jane Doe", user.getFullName());
        assertEquals("", user.getEmail());
        assertFalse(user.isUcfVerified());
        assertEquals(0, user.getHostedCount());
    }
}
