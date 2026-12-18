package com.foodnova.security;

/**
 * Authenticated caller. role is STUDENT, COUNTER, KITCHEN, ADMIN or GUEST.
 * For guests userId is null and guestId holds the guest session id.
 */
public record AuthUser(Long userId, String guestId, String role, Long canteenId, String name) {
    public boolean isGuest() { return "GUEST".equals(role); }
    public boolean is(String r) { return r.equals(role); }
}
