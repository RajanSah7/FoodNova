package com.foodnova;

import com.foodnova.domain.Channel;
import com.foodnova.domain.Slot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DomainRulesTest {

    @Test
    void tokenFormatPerChannel() {
        assertEquals("A-047", Channel.STUDENT.token("A", 47));
        assertEquals("AW-048", Channel.WALKIN.token("A", 48));
        assertEquals("AG-049", Channel.GUEST.token("A", 49));
        assertEquals("B-001", Channel.STUDENT.token("B", 1));
    }

    private static Slot slot(int capacity, int reserve, int online, int walkin) {
        Slot s = new Slot();
        s.setCapacity(capacity);
        s.setWalkinReserve(reserve);
        s.setOnlineBooked(online);
        s.setWalkinBooked(walkin);
        return s;
    }

    @Test
    void onlineOrdersCannotEatTheWalkinReserve() {
        Slot s = slot(40, 12, 28, 0);
        assertFalse(s.hasOnlineRoom(), "online share (students + guests) is 28");
        assertTrue(s.hasWalkinRoom(), "cash customers still have the reserve");
    }

    @Test
    void walkinsMayUseUnbookedOnlineCapacity() {
        Slot s = slot(40, 12, 10, 12);
        assertTrue(s.hasWalkinRoom(), "reserve used up, but online share has room");
        assertFalse(slot(40, 12, 28, 12).hasWalkinRoom(), "slot completely full");
    }
}
